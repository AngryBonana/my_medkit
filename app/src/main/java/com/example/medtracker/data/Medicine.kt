package com.example.medtracker.data

import android.net.Uri
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

enum class ExpiryStatus { EXPIRED, SOON, GOOD }

data class Medicine(
    val id: String,
    val name: String,
    val photoUri: Uri?,
    val manufactureDate: LocalDate,
    val expiryDate: LocalDate,
) {
    /**
     * Начало этапа "срок годности подходит к концу":
     * 10% от (годен до - дата производства), но не меньше 2 месяцев.
     * Берём более раннюю дату, т.е. более длинный период.
     */
    fun warningStart(): LocalDate {
        val totalDays = ChronoUnit.DAYS.between(manufactureDate, expiryDate)
        val byPercent = expiryDate.minusDays((totalDays * 0.1).toLong())
        val byMinimum = expiryDate.minusMonths(2)
        return if (byPercent.isBefore(byMinimum)) byPercent else byMinimum
    }

    fun status(today: LocalDate = LocalDate.now()): ExpiryStatus = when {
        today.isAfter(expiryDate) -> ExpiryStatus.EXPIRED
        !today.isBefore(warningStart()) -> ExpiryStatus.SOON
        else -> ExpiryStatus.GOOD
    }

    fun remainingText(today: LocalDate = LocalDate.now()): String = when {
        today.isAfter(expiryDate) -> "Просрочено на " + formatPeriod(Period.between(expiryDate, today))
        today == expiryDate -> "Истекает сегодня"
        else -> "Осталось: " + formatPeriod(Period.between(today, expiryDate))
    }
}

/**
 * Годы -> "годы + месяцы" (без дней); месяцы -> "месяцы + дни"; иначе только дни.
 */
fun formatPeriod(p: Period): String = when {
    p.years > 0 -> if (p.months > 0) "${p.years} г. ${p.months} мес." else "${p.years} г."
    p.months > 0 -> if (p.days > 0) "${p.months} мес. ${p.days} дн." else "${p.months} мес."
    else -> "${p.days} дн."
}
