package com.example.appic.utils.calendar

import android.content.Context
import android.util.Log
import com.example.appic.database.DatabaseClient
import com.example.appic.database.models.Field
import com.example.appic.database.models.FieldTemplate
import com.example.appic.utils.TermsHelper
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

object CalendarRepository {

    private const val TAG = "CalendarRepo"

    private val DATE_PATTERN: Pattern =
        Pattern.compile("(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})")
    private val TIME_PATTERN: Pattern =
        Pattern.compile("(\\d{1,2}:\\d{2})")

    /** Список полей, по которым можно строить календарь. Всегда минимум один. */
    fun dateFieldOptions(context: Context): MutableList<DateFieldOption> {
        val out = mutableListOf<DateFieldOption>()
        try {
            if (isDateType(TermsHelper.getTitleType(context))) {
                out.add(DateFieldOption(CalendarKeys.TITLE, "Заголовок"))
            }
            if (isDateType(TermsHelper.getContentType(context))) {
                out.add(DateFieldOption(CalendarKeys.CONTENT, "Содержимое"))
            }

            val templates = DatabaseClient.getInstance(context)
                ?.fieldTemplateDao()?.all?.filterNotNull() ?: emptyList()

            for (t in templates) {
                if (isDateType(t.type)) {
                    val name = t.name?.trim().orEmpty().ifEmpty { "Поле ${t.id}" }
                    out.add(DateFieldOption(t.id.toString(), name))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "dateFieldOptions failed", e)
        }
        out.add(DateFieldOption(CalendarKeys.CREATED, "Дата создания"))
        return out
    }

    private fun isDateType(type: String?): Boolean =
        type == "DATE" || type == "DATETIME"

    /** Все записи, у которых выбранное поле содержит дату. */
    fun entries(context: Context, optionKey: String): MutableList<CalendarEntry> {
        val out = mutableListOf<CalendarEntry>()
        try {
            val db = DatabaseClient.getInstance(context)

            val fields: List<Field> =
                db?.fieldDao()?.getAllFields()?.filterNotNull() ?: emptyList()

            // Кэш названий — getById вызывается один раз на объект/группу
            val machineNames = HashMap<Int, String>()
            val groupNames = HashMap<Int, String>()

            for (f in fields) {
                val raw: String? = when (optionKey) {
                    CalendarKeys.CREATED -> null
                    CalendarKeys.TITLE -> f.title
                    CalendarKeys.CONTENT -> f.text
                    else -> customValue(f.customValues, optionKey)
                }

                val parsed: IntArray? = if (optionKey == CalendarKeys.CREATED) {
                    fromTimestamp(f.createdAt)
                } else {
                    parseDate(raw)
                }
                if (parsed == null) continue

                val key = CalendarKeys.dayKey(parsed[0], parsed[1], parsed[2])
                val time = if (optionKey == CalendarKeys.CREATED) {
                    timeFromTimestamp(f.createdAt)
                } else {
                    parseTime(raw)
                }

                val machine = machineNames.getOrPut(f.machineId) {
                    try {
                        db?.machineDao()?.getById(f.machineId)?.name?.trim().orEmpty()
                    } catch (e: Exception) { "" }
                }
                val group = if (f.groupId != 0) {
                    groupNames.getOrPut(f.groupId) {
                        try {
                            db?.groupDao()?.getById(f.groupId)?.name?.trim().orEmpty()
                        } catch (e: Exception) { "" }
                    }
                } else ""

                val place = when {
                    machine.isNotEmpty() && group.isNotEmpty() -> "$machine · $group"
                    machine.isNotEmpty() -> machine
                    group.isNotEmpty() -> group
                    else -> "Без объекта"
                }

                val title = f.title?.trim().orEmpty().ifEmpty { "Без заголовка" }
                out.add(CalendarEntry(f.id, f.machineId, f.groupId, title, place, key, time))
            }
        } catch (e: Exception) {
            Log.e(TAG, "entries failed", e)
        }
        return out
    }

    private fun customValue(json: String?, templateId: String): String? {
        if (json.isNullOrBlank() || json.trim() == "{}") return null
        return try {
            val type = object : TypeToken<Map<String, String>>() {}.type
            val map: Map<String, String>? = Gson().fromJson(json, type)
            map?.get(templateId)
        } catch (e: Exception) {
            null
        }
    }

    /** Возвращает [год, месяц, день] или null. */
    private fun parseDate(text: String?): IntArray? {
        if (text.isNullOrBlank()) return null
        val m = DATE_PATTERN.matcher(text)
        if (!m.find()) return null
        return try {
            val d = m.group(1)?.toInt() ?: return null
            val mo = m.group(2)?.toInt() ?: return null
            val y = m.group(3)?.toInt() ?: return null
            if (d < 1 || d > 31 || mo < 1 || mo > 12 || y < 1900 || y > 2200) null
            else intArrayOf(y, mo, d)
        } catch (e: Exception) {
            null
        }
    }

    private fun parseTime(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val m = TIME_PATTERN.matcher(text)
        return if (m.find()) m.group(1) else null
    }

    private fun fromTimestamp(ts: Long): IntArray? {
        if (ts <= 0) return null
        return try {
            val s = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))
            val p = s.split("-")
            intArrayOf(p[0].toInt(), p[1].toInt(), p[2].toInt())
        } catch (e: Exception) {
            null
        }
    }

    private fun timeFromTimestamp(ts: Long): String? {
        if (ts <= 0) return null
        return try {
            SimpleDateFormat("HH:mm", Locale.US).format(Date(ts))
        } catch (e: Exception) {
            null
        }
    }
}