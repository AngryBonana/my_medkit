package com.example.medtracker.data

import kotlinx.coroutines.delay

/** Одна позиция корзины, которую фронтенд отправляет бэкенду. */
data class CartLine(val name: String, val quantity: Int)

/**
 * Ответ бэкенда.
 * @param redirectUrl ссылка на Яндекс Еду (аптеки), где уже собрана корзина
 * @param notFound названия, которые бэкенд не смог сопоставить с товарами (необязательно)
 */
data class CheckoutResult(val redirectUrl: String, val notFound: List<String> = emptyList())

/**
 * Точка подключения бэкенда. Контракт — в docs/BACKEND_CONTRACT.md.
 * Когда бэкенд будет готов: написать реализацию (например, на Retrofit)
 * и подставить её в MedicineViewModel вместо FakeShopService.
 */
interface ShopService {
    suspend fun createCheckout(lines: List<CartLine>): Result<CheckoutResult>
}

/** Заглушка до появления бэкенда: просто открывает главную страницу Яндекс Еды. */
class FakeShopService : ShopService {
    override suspend fun createCheckout(lines: List<CartLine>): Result<CheckoutResult> {
        delay(800) // имитация сетевого запроса
        return Result.success(CheckoutResult("https://eda.yandex.ru/"))
    }
}
