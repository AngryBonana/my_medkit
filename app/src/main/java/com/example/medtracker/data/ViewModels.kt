package com.example.medtracker.data

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Одинаковые названия (без учёта регистра и пробелов по краям) считаются одним товаром. */
fun cartKey(name: String) = name.trim().lowercase()

/**
 * Позиция корзины — самостоятельная копия данных (название, фото, количество).
 * Не зависит от списка "Моя аптечка": препарат можно удалить из аптечки, а в корзине он останется.
 */
data class CartItem(val key: String, val name: String, val photoUri: Uri?, val quantity: Int)

sealed interface CheckoutEvent {
    data class Open(val url: String, val notFound: List<String>, val lines: List<CartLine>) : CheckoutEvent
    object Failed : CheckoutEvent
}

class MedicineViewModel(private val shop: ShopService = GorzdravShopService()) : ViewModel() {
    // TODO: заменить на репозиторий (Room / бэкенд)
    private val _items = MutableStateFlow(demoData())
    val items: StateFlow<List<Medicine>> = _items.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _statusFilter = MutableStateFlow<ExpiryStatus?>(null)
    val statusFilter: StateFlow<ExpiryStatus?> = _statusFilter.asStateFlow()

    private val _shopping = MutableStateFlow(false)
    val shoppingMode: StateFlow<Boolean> = _shopping.asStateFlow()

    private val _cart = MutableStateFlow<List<CartItem>>(emptyList())
    val cart: StateFlow<List<CartItem>> = _cart.asStateFlow()

    private val _checkoutLoading = MutableStateFlow(false)
    val checkoutLoading: StateFlow<Boolean> = _checkoutLoading.asStateFlow()

    private val _checkoutEvents = Channel<CheckoutEvent>(Channel.BUFFERED)
    val checkoutEvents = _checkoutEvents.receiveAsFlow()

    fun setQuery(q: String) { _query.value = q }
    fun setStatusFilter(s: ExpiryStatus?) { _statusFilter.value = s }
    fun setShoppingMode(on: Boolean) { _shopping.value = on }

    fun add(name: String, photo: Uri?, made: LocalDate, expiry: LocalDate) {
        _items.update { it + Medicine(System.currentTimeMillis(), name.trim(), photo, made, expiry) }
    }

    /** Прикрепляет (заменяет) фото у существующей карточки; в корзине фото подставляется, если там его ещё нет. */
    fun setPhoto(id: Long, photo: Uri?) {
        val name = _items.value.firstOrNull { it.id == id }?.name ?: return
        _items.update { list -> list.map { if (it.id == id) it.copy(photoUri = photo) else it } }
        val key = cartKey(name)
        _cart.update { list -> list.map { if (it.key == key && it.photoUri == null) it.copy(photoUri = photo) else it } }
    }

    /** Удаляет только из аптечки; корзина не затрагивается. */
    fun delete(id: Long) { _items.update { list -> list.filterNot { it.id == id } } }

    // ---- Корзина ----

    /** Добавляет одну штуку; если такой товар уже есть — увеличивает количество. */
    fun addToCart(m: Medicine) {
        val key = cartKey(m.name)
        _cart.update { list ->
            if (list.any { it.key == key }) {
                list.map { if (it.key == key) it.copy(quantity = it.quantity + 1, photoUri = it.photoUri ?: m.photoUri) else it }
            } else {
                list + CartItem(key, m.name.trim(), m.photoUri, 1)
            }
        }
    }

    fun incrementCart(key: String) {
        _cart.update { list -> list.map { if (it.key == key) it.copy(quantity = it.quantity + 1) else it } }
    }

    /** Уменьшает количество, но не ниже 1 (полное удаление — через removeFromCart). */
    fun decrementCart(key: String) {
        _cart.update { list -> list.map { if (it.key == key && it.quantity > 1) it.copy(quantity = it.quantity - 1) else it } }
    }

    fun removeFromCart(key: String) { _cart.update { list -> list.filterNot { it.key == key } } }
    fun clearCart() { _cart.value = emptyList() }

    /** "Перейти в магазин": отправляет корзину бэкенду и сообщает экрану, что открыть. */
    fun checkout() {
        val lines = _cart.value.map { CartLine(it.name, it.quantity) }
        if (lines.isEmpty() || _checkoutLoading.value) return
        viewModelScope.launch {
            _checkoutLoading.value = true
            val result = shop.createCheckout(lines)
            _checkoutLoading.value = false
            val event = result.fold(
                onSuccess = { CheckoutEvent.Open(it.redirectUrl, it.notFound, lines) },
                onFailure = { CheckoutEvent.Failed },
            )
            _checkoutEvents.send(event)
        }
    }

    /** Всегда по сроку годности: просрочено -> скоро истекает -> остальные. Выбрать сортировку нельзя. */
    fun visible(items: List<Medicine>, query: String, filter: ExpiryStatus?): List<Medicine> {
        val q = query.trim().lowercase()
        return items.asSequence()
            .filter { filter == null || it.status() == filter }
            .filter { q.isEmpty() || it.name.lowercase().contains(q) }
            .sortedWith(compareBy<Medicine> { it.expiryDate }.thenBy { it.name.lowercase() })
            .toList()
    }

    private fun demoData(): List<Medicine> {
        val t = LocalDate.now()
        return listOf(
            Medicine(1, "Парацетамол", null, t.minusYears(2), t.plusYears(1)),
            Medicine(2, "Ибупрофен", null, t.minusYears(2).plusDays(20), t.plusDays(25)),
            Medicine(3, "Активированный уголь", null, t.minusYears(3), t.minusDays(10)),
        )
    }
}

class AuthViewModel : ViewModel() {
    private val _email = MutableStateFlow<String?>(null)
    val email: StateFlow<String?> = _email.asStateFlow()
    val isLoggedIn get() = _email.value != null

    // TODO: заменить на реальный запрос к бэкенду
    fun login(email: String) { _email.value = email }
    fun register(email: String) { _email.value = email }
    fun logout() { _email.value = null }
}

fun isValidEmail(s: String) = android.util.Patterns.EMAIL_ADDRESS.matcher(s).matches()
