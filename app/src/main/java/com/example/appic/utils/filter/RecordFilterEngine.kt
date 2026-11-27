package com.example.appic.utils.filter

import com.example.appic.database.models.Field
import com.example.appic.database.models.FieldTemplate
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Calendar
import java.util.regex.Pattern

object RecordFilterEngine {

    private val DATE_PATTERN: Pattern = Pattern.compile("(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})")

    /** Есть ли ограничения (не считая сортировки). */
    fun hasFilters(f: RecordFilter): Boolean {
        if (f.period != RecordFilter.PERIOD_ALL) return true
        if (f.readState != RecordFilter.READ_ALL) return true
        if (f.media != RecordFilter.MEDIA_ALL) return true
        if (f.query.isNotBlank()) return true
        return f.conditions.values.any { !it.isEmpty() }
    }

    fun countFilters(f: RecordFilter): Int {
        var n = 0
        if (f.period != RecordFilter.PERIOD_ALL) n++
        if (f.readState != RecordFilter.READ_ALL) n++
        if (f.media != RecordFilter.MEDIA_ALL) n++
        if (f.query.isNotBlank()) n++
        n += f.conditions.values.count { !it.isEmpty() }
        return n
    }

    fun isManualOrder(f: RecordFilter): Boolean = f.sortMode == RecordFilter.SORT_MANUAL

    /** Нужен плоский список без папок. */
    fun isFlatMode(f: RecordFilter): Boolean = hasFilters(f) || !isManualOrder(f)

    fun apply(
        source: List<Field>,
        f: RecordFilter,
        templates: List<FieldTemplate>,
        mediaKinds: Map<Int, Set<String>>
    ): MutableList<Field> {
        val range = periodRange(f)
        val out = mutableListOf<Field>()
        for (field in source) {
            if (matches(field, f, templates, range, mediaKinds)) out.add(field)
        }
        sort(out, f, templates)
        return out
    }

    private fun matches(
        field: Field,
        f: RecordFilter,
        templates: List<FieldTemplate>,
        range: LongArray,
        mediaKinds: Map<Int, Set<String>>
    ): Boolean {
        if (range[0] > 0 || range[1] > 0) {
            val ts = if (f.dateSource == RecordFilter.DATE_UPDATED) updatedAt(field) else field.createdAt
            if (ts <= 0) return false
            if (range[0] > 0 && ts < range[0]) return false
            if (range[1] > 0 && ts > range[1]) return false
        }

        when (f.readState) {
            RecordFilter.READ_UNREAD -> if (field.isRead) return false
            RecordFilter.READ_READ -> if (!field.isRead) return false
        }

        if (f.media != RecordFilter.MEDIA_ALL) {
            val kinds = mediaKinds[field.id] ?: emptySet()
            val ok = when (f.media) {
                RecordFilter.MEDIA_PHOTO -> kinds.contains("image")
                RecordFilter.MEDIA_VIDEO -> kinds.contains("video")
                RecordFilter.MEDIA_DOC -> kinds.contains("document")
                RecordFilter.MEDIA_NONE -> kinds.isEmpty()
                else -> true
            }
            if (!ok) return false
        }

        if (f.query.isNotBlank()) {
            val q = f.query.trim().lowercase()
            val hay = (field.title.orEmpty() + " " + field.text.orEmpty()).lowercase()
            if (!hay.contains(q)) return false
        }

        if (f.conditions.isEmpty()) return true
        val values = parseValues(field.customValues)
        for ((key, cond) in f.conditions) {
            if (cond.isEmpty()) continue
            val t = templates.firstOrNull { it.id.toString() == key } ?: continue
            val raw = values[key]?.trim().orEmpty()
            if (!matchCondition(raw, t.type, cond)) return false
        }
        return true
    }

    private fun matchCondition(raw: String, type: String?, c: FieldCondition): Boolean {
        return when (type) {
            "CHECKBOX" -> {
                if (c.bool.isNullOrEmpty()) true
                else (raw == "true") == (c.bool == "true")
            }
            "DROPDOWN" -> c.values.isEmpty() || c.values.contains(raw)
            "MULTISELECT" -> {
                if (c.values.isEmpty()) return true
                val parts = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                parts.any { c.values.contains(it) }
            }
            "NUMBER", "RATING", "PROGRESS" -> {
                if (c.from.isNullOrBlank() && c.to.isNullOrBlank()) return true
                val v = num(raw) ?: return false
                val lo = num(c.from)
                val hi = num(c.to)
                if (lo != null && v < lo) return false
                if (hi != null && v > hi) return false
                true
            }
            "DATE", "DATETIME" -> {
                if (c.dateFrom == 0L && c.dateTo == 0L) return true
                val ts = dateMillis(raw) ?: return false
                if (c.dateFrom > 0 && ts < c.dateFrom) return false
                if (c.dateTo > 0 && ts > c.dateTo) return false
                true
            }
            else -> {
                if (c.text.isNullOrBlank()) true
                else raw.lowercase().contains(c.text!!.trim().lowercase())
            }
        }
    }

    private fun sort(list: MutableList<Field>, f: RecordFilter, templates: List<FieldTemplate>) {
        if (f.sortMode == RecordFilter.SORT_MANUAL) return
        val dir = if (f.sortDesc) -1 else 1
        val tpl = templates.firstOrNull { it.id.toString() == f.sortFieldKey }

        val comparator = Comparator<Field> { a, b ->
            when (f.sortMode) {
                RecordFilter.SORT_CREATED -> a.createdAt.compareTo(b.createdAt) * dir
                RecordFilter.SORT_UPDATED -> updatedAt(a).compareTo(updatedAt(b)) * dir
                RecordFilter.SORT_TITLE -> compareText(a.title, b.title) * dir
                RecordFilter.SORT_FIELD -> compareByField(a, b, tpl, f.sortFieldKey) * dir
                else -> 0
            }
        }
        list.sortWith(comparator)
    }

    private fun compareByField(a: Field, b: Field, t: FieldTemplate?, key: String?): Int {
        if (t == null || key == null) return 0
        val va = parseValues(a.customValues)[key]?.trim().orEmpty()
        val vb = parseValues(b.customValues)[key]?.trim().orEmpty()
        // пустые всегда в конце
        if (va.isEmpty() && vb.isEmpty()) return 0
        if (va.isEmpty()) return 1
        if (vb.isEmpty()) return -1
        return when (t.type) {
            "NUMBER", "RATING", "PROGRESS" -> {
                val na = num(va); val nb = num(vb)
                if (na == null || nb == null) compareText(va, vb) else na.compareTo(nb)
            }
            "DATE", "DATETIME" -> {
                val da = dateMillis(va); val db = dateMillis(vb)
                if (da == null || db == null) compareText(va, vb) else da.compareTo(db)
            }
            "CHECKBOX" -> (va == "true").compareTo(vb == "true")
            else -> compareText(va, vb)
        }
    }

    private fun compareText(a: String?, b: String?): Int =
        a.orEmpty().lowercase().compareTo(b.orEmpty().lowercase())

    private fun updatedAt(f: Field): Long = if (f.updatedAt > 0) f.updatedAt else f.createdAt

    private fun num(s: String?): Double? =
        s?.trim()?.replace(',', '.')?.toDoubleOrNull()

    fun dateMillis(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        val m = DATE_PATTERN.matcher(text)
        if (!m.find()) return null
        return try {
            val d = m.group(1)?.toInt() ?: return null
            val mo = m.group(2)?.toInt() ?: return null
            val y = m.group(3)?.toInt() ?: return null
            val c = Calendar.getInstance()
            c.clear()
            c.set(y, mo - 1, d, 0, 0, 0)
            c.timeInMillis
        } catch (e: Exception) { null }
    }

    fun startOfDay(ts: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun endOfDay(ts: Long): Long = startOfDay(ts) + 24L * 60 * 60 * 1000 - 1

    private fun periodRange(f: RecordFilter): LongArray {
        val now = Calendar.getInstance()
        return when (f.period) {
            RecordFilter.PERIOD_THIS_MONTH -> {
                now.set(Calendar.DAY_OF_MONTH, 1)
                val from = startOfDay(now.timeInMillis)
                now.add(Calendar.MONTH, 1)
                longArrayOf(from, startOfDay(now.timeInMillis) - 1)
            }
            RecordFilter.PERIOD_LAST_MONTH -> {
                now.set(Calendar.DAY_OF_MONTH, 1)
                val to = startOfDay(now.timeInMillis) - 1
                now.add(Calendar.MONTH, -1)
                longArrayOf(startOfDay(now.timeInMillis), to)
            }
            RecordFilter.PERIOD_LAST_30 -> {
                val to = endOfDay(System.currentTimeMillis())
                longArrayOf(startOfDay(to - 29L * 24 * 60 * 60 * 1000), to)
            }
            RecordFilter.PERIOD_THIS_YEAR -> {
                now.set(Calendar.DAY_OF_YEAR, 1)
                val from = startOfDay(now.timeInMillis)
                now.add(Calendar.YEAR, 1)
                longArrayOf(from, startOfDay(now.timeInMillis) - 1)
            }
            RecordFilter.PERIOD_CUSTOM -> longArrayOf(f.dateFrom, f.dateTo)
            else -> longArrayOf(0L, 0L)
        }
    }

    fun parseValues(json: String?): Map<String, String> {
        if (json.isNullOrBlank() || json.trim() == "{}") return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, String>>() {}.type
            Gson().fromJson<Map<String, String>>(json, type) ?: emptyMap()
        } catch (e: Exception) { emptyMap() }
    }
}