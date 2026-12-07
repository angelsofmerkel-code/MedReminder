package com.example.medreminder

import java.util.Calendar

/**
 * Дни недели для ежедневных напоминаний. Маска: бит 0 = понедельник ... бит 6 = воскресенье.
 */
object Weekdays {
    const val ALL = 127
    val SHORT = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

    /** Номер дня недели (0 = пн ... 6 = вс) для календаря. */
    fun indexOf(cal: Calendar): Int = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7

    fun isOn(mask: Int, cal: Calendar): Boolean {
        val m = if (mask == 0) ALL else mask
        return (m and (1 shl indexOf(cal))) != 0
    }

    fun label(mask: Int): String = when (mask) {
        ALL, 0 -> "Каждый день"
        31 -> "По будням (Пн–Пт)"
        96 -> "По выходным (Сб, Вс)"
        else -> SHORT.filterIndexed { i, _ -> (mask and (1 shl i)) != 0 }.joinToString(", ")
    }
}
