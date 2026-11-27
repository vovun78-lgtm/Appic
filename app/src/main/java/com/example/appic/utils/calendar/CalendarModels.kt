package com.example.appic.utils.calendar

/** Поле, по которому можно смотреть даты в календаре. */
class DateFieldOption(val key: String, val title: String)

/** Одна запись, привязанная к дню. */
class CalendarEntry(
    val fieldId: Int,
    val machineId: Int,
    val groupId: Int,
    val title: String,
    val place: String,
    val dayKey: Int,
    val timeText: String?
)

/** Ячейка сетки месяца. */
class CalendarDay(
    val dayNumber: Int,
    val dayKey: Int,
    val count: Int,
    val inMonth: Boolean,
    val isToday: Boolean
)

object CalendarKeys {
    const val CREATED = "created"
    const val TITLE = "sys_title"
    const val CONTENT = "sys_content"

    fun dayKey(year: Int, month: Int, day: Int): Int = year * 10000 + month * 100 + day
}