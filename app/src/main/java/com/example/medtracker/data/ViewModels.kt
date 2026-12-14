package com.example.medtracker.data

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.medtracker.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

@OptIn(ExperimentalCoroutinesApi::class)
class MedicineViewModel(app: Application) : AndroidViewModel(app) {
    private val services = MedkitServices.get(app)
    private val resources = app.resources
    private val shop: ShopService = GorzdravShopService()
    private val owner get() = services.sessions.session.value?.owner ?: GUEST_OWNER
    private val owners = services.sessions.session.map { it?.owner ?: GUEST_OWNER }.distinctUntilChanged()
    private val errors = Channel<String>(Channel.BUFFERED)
    val messages = errors.receiveAsFlow()

    val items: StateFlow<List<Medicine>> = owners.flatMapLatest { activeOwner ->
        flow {
            emit(emptyList())
            emitAll(services.medicines.changes.map {
                withContext(Dispatchers.IO) { services.medicines.list(activeOwner) }
            })
        }.catch { errors.send(resources.getString(R.string.medicine_read_error)) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _saving = MutableStateFlow(false)
    val saving = _saving.asStateFlow()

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

    init {
        viewModelScope.launch { owners.drop(1).collect { clearCart() } }
    }

    fun setQuery(q: String) { _query.value = q }
    fun setStatusFilter(s: ExpiryStatus?) { _statusFilter.value = s }
    fun setShoppingMode(on: Boolean) { _shopping.value = on }

    fun add(name: String, photo: Uri?, made: LocalDate, expiry: LocalDate, onSaved: () -> Unit) {
        if (_saving.value) return
        val activeOwner = owner
        _saving.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { services.edit(activeOwner) { add(activeOwner, name, photo, made, expiry) } }
                if (owner == activeOwner) onSaved()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                errors.send(resources.getString(R.string.medicine_save_error))
            } finally {
                _saving.value = false
            }
        }
    }

    /** Прикрепляет (заменяет) фото у существующей карточки; в корзине фото подставляется, если там его ещё нет. */
    fun setPhoto(id: String, photo: Uri?) {
        val activeOwner = owner
        val hadItem = items.value.any { it.id == id }
        if (!hadItem) return
        viewModelScope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    services.edit(activeOwner) { setPhoto(activeOwner, id, photo) }
                } ?: return@launch
                if (owner != activeOwner) return@launch
                val key = cartKey(updated.name)
                _cart.update { list ->
                    list.map { if (it.key == key && it.photoUri == null) it.copy(photoUri = photo) else it }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                errors.send(resources.getString(R.string.medicine_photo_save_error))
            }
        }
    }

    /** Удаляет только из аптечки; корзина не затрагивается. */
    fun delete(id: String) {
        val activeOwner = owner
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { services.edit(activeOwner) { delete(activeOwner, id) } }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                errors.send(resources.getString(R.string.medicine_delete_error))
            }
        }
    }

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

    /** Получает адрес магазина и сообщает экрану, что открыть. */
    fun checkout() {
        val activeOwner = owner
        val lines = _cart.value.map { CartLine(it.name, it.quantity) }
        if (lines.isEmpty() || _checkoutLoading.value) return
        viewModelScope.launch {
            _checkoutLoading.value = true
            val result = shop.createCheckout(lines)
            _checkoutLoading.value = false
            if (owner != activeOwner) return@launch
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

}

data class AccountState(val email: String? = null, val needsSignIn: Boolean = false)

class AuthViewModel(app: Application) : AndroidViewModel(app) {
    private val services = MedkitServices.get(app)
    private val resources = app.resources
    private val session = services.sessions.session
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    val account = session.map { it.toAccountState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, session.value.toAccountState())

    fun submit(email: String, password: String, register: Boolean, onSuccess: () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        _error.value = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val authenticated = services.api.authenticate(email, password, register)
                    services.startAccount(authenticated)
                }
                onSuccess()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: BackendStatus) {
                _error.value = resources.getString(when (error.status) {
                    400 -> R.string.account_invalid_input
                    401 -> R.string.account_invalid_credentials
                    409 -> R.string.account_email_exists
                    else -> R.string.account_server_unavailable
                })
            } catch (_: BackendUnavailable) {
                _error.value = resources.getString(R.string.account_server_not_configured)
            } catch (_: java.io.IOException) {
                _error.value = resources.getString(R.string.account_connection_error)
            } catch (_: Exception) {
                _error.value = resources.getString(R.string.account_session_error)
            } finally {
                _busy.value = false
            }
        }
    }

    fun dismissError() {
        _error.value = null
    }

    fun logout(onFailure: () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { services.logout() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onFailure()
            } finally {
                _busy.value = false
            }
        }
    }

    private fun AccountSession?.toAccountState() = AccountState(this?.email, this != null && token == null)
}

fun isValidEmail(s: String) = android.util.Patterns.EMAIL_ADDRESS.matcher(s).matches()
