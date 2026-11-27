package com.example.appic.utils.filter

import com.example.appic.database.models.Field
import com.example.appic.database.models.Machine

class ObjectFilter {
    var sortMode: String = SORT_MANUAL
    var sortDesc: Boolean = false

    var nameQuery: String = ""
    var groupIds: MutableList<Int> = mutableListOf()
    var includeUngrouped: Boolean = true

    var hasRecords: String = RECORDS_ALL
    var hasUnread: String = UNREAD_ALL
    var media: String = MEDIA_ALL

    fun copyOf(): ObjectFilter {
        val f = ObjectFilter()
        f.sortMode = sortMode
        f.sortDesc = sortDesc
        f.nameQuery = nameQuery
        f.groupIds = groupIds.toMutableList()
        f.includeUngrouped = includeUngrouped
        f.hasRecords = hasRecords
        f.hasUnread = hasUnread
        f.media = media
        return f
    }

    companion object {
        const val SORT_MANUAL = "MANUAL"
        const val SORT_NAME = "NAME"
        const val SORT_RECORDS_COUNT = "RECORDS_COUNT"
        const val SORT_LAST_RECORD = "LAST_RECORD"

        const val RECORDS_ALL = "ALL"
        const val RECORDS_WITH = "WITH"
        const val RECORDS_EMPTY = "EMPTY"

        const val UNREAD_ALL = "ALL"
        const val UNREAD_YES = "YES"

        const val MEDIA_ALL = "ALL"
        const val MEDIA_PHOTO = "PHOTO"
        const val MEDIA_VIDEO = "VIDEO"
        const val MEDIA_DOC = "DOC"
        const val MEDIA_NONE = "NONE"

        fun sortTitle(mode: String): String = when (mode) {
            SORT_NAME -> "Название"
            SORT_RECORDS_COUNT -> "Количество записей"
            SORT_LAST_RECORD -> "Дата последней записи"
            else -> "Ручной порядок"
        }

        fun recordsTitle(r: String): String = when (r) {
            RECORDS_WITH -> "Только с записями"
            RECORDS_EMPTY -> "Только пустые"
            else -> "Все"
        }

        fun unreadTitle(u: String): String = when (u) {
            UNREAD_YES -> "Есть непрочитанные"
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

class MachineStats(
    var recordsCount: Int = 0,
    var hasUnread: Boolean = false,
    var kinds: MutableSet<String> = mutableSetOf(),
    var lastRecordAt: Long = 0
)

object ObjectFilterEngine {

    fun hasFilters(f: ObjectFilter): Boolean {
        if (f.nameQuery.isNotBlank()) return true
        if (f.groupIds.isNotEmpty() || !f.includeUngrouped) return true
        if (f.hasRecords != ObjectFilter.RECORDS_ALL) return true
        if (f.hasUnread != ObjectFilter.UNREAD_ALL) return true
        if (f.media != ObjectFilter.MEDIA_ALL) return true
        return false
    }

    fun countFilters(f: ObjectFilter): Int {
        var n = 0
        if (f.nameQuery.isNotBlank()) n++
        if (f.groupIds.isNotEmpty() || !f.includeUngrouped) n++
        if (f.hasRecords != ObjectFilter.RECORDS_ALL) n++
        if (f.hasUnread != ObjectFilter.UNREAD_ALL) n++
        if (f.media != ObjectFilter.MEDIA_ALL) n++
        return n
    }

    fun isManualOrder(f: ObjectFilter): Boolean = f.sortMode == ObjectFilter.SORT_MANUAL
    fun isFlatMode(f: ObjectFilter): Boolean = hasFilters(f) || !isManualOrder(f)

    /** Нужна ли статистика по записям (счётчик, непрочитанные, дата). */
    fun needRecordStats(f: ObjectFilter): Boolean =
        f.hasRecords != ObjectFilter.RECORDS_ALL ||
                f.hasUnread != ObjectFilter.UNREAD_ALL ||
                f.sortMode == ObjectFilter.SORT_RECORDS_COUNT ||
                f.sortMode == ObjectFilter.SORT_LAST_RECORD

    /** Нужны ли типы файлов. */
    fun needMediaStats(f: ObjectFilter): Boolean = f.media != ObjectFilter.MEDIA_ALL

    /**
     * Собирает статистику по объектам.
     * mediaKindsByField — типы файлов каждой записи; null, если не загружали.
     */
    fun buildStats(
        fields: List<Field>,
        machineIds: Set<Int>,
        mediaKindsByField: Map<Int, Set<String>>?
    ): Map<Int, MachineStats> {
        val out = HashMap<Int, MachineStats>()
        for (id in machineIds) out[id] = MachineStats()

        for (f in fields) {
            val st = out[f.machineId] ?: continue
            st.recordsCount += 1
            if (!f.isRead) st.hasUnread = true
            val ts = if (f.updatedAt > 0) f.updatedAt else f.createdAt
            if (ts > st.lastRecordAt) st.lastRecordAt = ts
            mediaKindsByField?.get(f.id)?.let { st.kinds.addAll(it) }
        }
        return out
    }

    fun apply(
        machines: List<Machine>,
        f: ObjectFilter,
        stats: Map<Int, MachineStats>
    ): MutableList<Machine> {
        val out = mutableListOf<Machine>()
        val groupSet = f.groupIds.toSet()
        // Ничего не отмечено и «без группы» включено → ограничения по группам нет
        val noGroupRestriction = f.groupIds.isEmpty() && f.includeUngrouped

        for (m in machines) {
            if (f.nameQuery.isNotBlank()) {
                val hay = m.name.orEmpty().lowercase()
                if (!hay.contains(f.nameQuery.trim().lowercase())) continue
            }

            if (!noGroupRestriction) {
                val isUngrouped = m.groupId == 0
                val allowed = if (isUngrouped) f.includeUngrouped else groupSet.contains(m.groupId)
                if (!allowed) continue
            }

            val st = stats[m.id] ?: MachineStats()

            when (f.hasRecords) {
                ObjectFilter.RECORDS_WITH -> if (st.recordsCount == 0) continue
                ObjectFilter.RECORDS_EMPTY -> if (st.recordsCount > 0) continue
            }

            if (f.hasUnread == ObjectFilter.UNREAD_YES && !st.hasUnread) continue

            if (f.media != ObjectFilter.MEDIA_ALL) {
                val ok = when (f.media) {
                    ObjectFilter.MEDIA_PHOTO -> st.kinds.contains("image")
                    ObjectFilter.MEDIA_VIDEO -> st.kinds.contains("video")
                    ObjectFilter.MEDIA_DOC -> st.kinds.contains("document")
                    ObjectFilter.MEDIA_NONE -> st.kinds.isEmpty()
                    else -> true
                }
                if (!ok) continue
            }

            out.add(m)
        }

        sort(out, f, stats)
        return out
    }

    private fun sort(list: MutableList<Machine>, f: ObjectFilter, stats: Map<Int, MachineStats>) {
        if (f.sortMode == ObjectFilter.SORT_MANUAL) return
        val dir = if (f.sortDesc) -1 else 1
        val cmp = Comparator<Machine> { a, b ->
            when (f.sortMode) {
                ObjectFilter.SORT_NAME ->
                    a.name.orEmpty().lowercase().compareTo(b.name.orEmpty().lowercase()) * dir
                ObjectFilter.SORT_RECORDS_COUNT -> {
                    val ca = stats[a.id]?.recordsCount ?: 0
                    val cb = stats[b.id]?.recordsCount ?: 0
                    ca.compareTo(cb) * dir
                }
                ObjectFilter.SORT_LAST_RECORD -> {
                    val la = stats[a.id]?.lastRecordAt ?: 0L
                    val lb = stats[b.id]?.lastRecordAt ?: 0L
                    la.compareTo(lb) * dir
                }
                else -> 0
            }
        }
        list.sortWith(cmp)
    }
}