package com.example.appic.utils.filter

class FieldCondition {
    var values: MutableList<String> = mutableListOf()
    var bool: String? = null
    var from: String? = null
    var to: String? = null
    var text: String? = null
    var dateFrom: Long = 0
    var dateTo: Long = 0

    fun isEmpty(): Boolean =
        values.isEmpty() && bool.isNullOrEmpty() && from.isNullOrBlank() &&
                to.isNullOrBlank() && text.isNullOrBlank() && dateFrom == 0L && dateTo == 0L

    fun copyOf(): FieldCondition {
        val c = FieldCondition()
        c.values = values.toMutableList()
        c.bool = bool
        c.from = from
        c.to = to
        c.text = text
        c.dateFrom = dateFrom
        c.dateTo = dateTo
        return c
    }
}

class RecordFilter {
    var sortMode: String = SORT_MANUAL
    var sortDesc: Boolean = false
    var sortFieldKey: String? = null

    var period: String = PERIOD_ALL
    var dateFrom: Long = 0
    var dateTo: Long = 0
    var dateSource: String = DATE_CREATED

    var readState: String = READ_ALL
    var media: String = MEDIA_ALL
    var query: String = ""

    var conditions: MutableMap<String, FieldCondition> = mutableMapOf()

    fun copyOf(): RecordFilter {
        val f = RecordFilter()
        f.sortMode = sortMode
        f.sortDesc = sortDesc
        f.sortFieldKey = sortFieldKey
        f.period = period
        f.dateFrom = dateFrom
        f.dateTo = dateTo
        f.dateSource = dateSource
        f.readState = readState
        f.media = media
        f.query = query
        conditions.forEach { (k, v) -> f.conditions[k] = v.copyOf() }
        return f
    }

    companion object {
        const val SORT_MANUAL = "MANUAL"
        const val SORT_CREATED = "CREATED"
        const val SORT_UPDATED = "UPDATED"
        const val SORT_TITLE = "TITLE"
        const val SORT_FIELD = "FIELD"

        const val PERIOD_ALL = "ALL"
        const val PERIOD_THIS_MONTH = "THIS_MONTH"
        const val PERIOD_LAST_MONTH = "LAST_MONTH"
        const val PERIOD_LAST_30 = "LAST_30"
        const val PERIOD_THIS_YEAR = "THIS_YEAR"
        const val PERIOD_CUSTOM = "CUSTOM"

        const val DATE_CREATED = "CREATED"
        const val DATE_UPDATED = "UPDATED"

        const val READ_ALL = "ALL"
        const val READ_UNREAD = "UNREAD"
        const val READ_READ = "READ"

        const val MEDIA_ALL = "ALL"
        const val MEDIA_PHOTO = "PHOTO"
        const val MEDIA_VIDEO = "VIDEO"
        const val MEDIA_DOC = "DOC"
        const val MEDIA_NONE = "NONE"

        fun sortTitle(mode: String): String = when (mode) {
            SORT_CREATED -> "Дата создания"
            SORT_UPDATED -> "Дата изменения"
            SORT_TITLE -> "Заголовок"
            SORT_FIELD -> "Значение поля"
            else -> "Ручной порядок"
        }

        fun periodTitle(p: String): String = when (p) {
            PERIOD_THIS_MONTH -> "Этот месяц"
            PERIOD_LAST_MONTH -> "Прошлый месяц"
            PERIOD_LAST_30 -> "Последние 30 дней"
            PERIOD_THIS_YEAR -> "Этот год"
            PERIOD_CUSTOM -> "Свой диапазон"
            else -> "За всё время"
        }

        fun readTitle(r: String): String = when (r) {
            READ_UNREAD -> "Только непрочитанные"
            READ_READ -> "Только прочитанные"
            else -> "Все"
        }

        fun mediaTitle(m: String): String = when (m) {
            MEDIA_PHOTO -> "Есть фото"
            MEDIA_VIDEO -> "Есть видео"
            MEDIA_DOC -> "Есть документы"
            MEDIA_NONE -> "Без файлов"
            else -> "Все"
        }
    }
}