package com.example.medtracker.data

/** Одна позиция корзины. */
data class CartLine(val name: String, val quantity: Int)

/**
 * Куда отправить пользователя.
 * @param redirectUrl ссылка на магазин в Яндекс Еде
 * @param notFound названия, которые не удалось сопоставить с товарами (на будущее, для бэкенда)
 */
data class CheckoutResult(val redirectUrl: String, val notFound: List<String> = emptyList())

/**
 * Магазин "Горздрав" в Яндекс Еде.
 * ВАЖНО: адрес не проверен — откройте магазин «Горздрав» на eda.yandex.ru в браузере и подставьте
 * сюда точную ссылку из адресной строки, если эта не открывается.
 */
const val GORZDRAV_URL = "https://eda.yandex.ru/retail/gorzdrav_new"

/**
 * Точка подключения бэкенда (см. docs/BACKEND_CONTRACT.md). Когда появится автоматический
 * перенос товаров в корзину магазина, нужно написать другую реализацию этого интерфейса.
 */
interface ShopService {
    suspend fun createCheckout(lines: List<CartLine>): Result<CheckoutResult>
}

/**
 * Текущее поведение: товары не переносятся, просто открывается магазин «Горздрав»;
 * сам список приложение показывает уведомлением (см. ShoppingNotifier).
 */
class GorzdravShopService : ShopService {
    override suspend fun createCheckout(lines: List<CartLine>): Result<CheckoutResult> =
        Result.success(CheckoutResult(GORZDRAV_URL))
}
