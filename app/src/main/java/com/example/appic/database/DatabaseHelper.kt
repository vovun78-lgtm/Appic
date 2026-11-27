package com.example.appic.database

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.appic.adapters.SearchResultsAdapter
import com.example.appic.database.models.FieldTemplate
import com.example.appic.utils.TermsHelper
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object DatabaseHelper {
    const val DATABASE_NAME: String = "appic.db"
    const val TABLE_MACHINES: String = "machines"
    const val TABLE_MACHINE_GROUPS: String = "machine_groups"
    const val TABLE_FIELDS: String = "fields"
    const val TABLE_MEDIA: String = "media"
    const val TABLE_GROUPS: String = "groups"
    const val TABLE_FIELD_TEMPLATES: String = "field_templates"
    const val COLUMN_ID: String = "id"
    const val COLUMN_NAME: String = "name"
    const val COLUMN_MACHINE_ID: String = "machine_id"
    const val COLUMN_TITLE: String = "title"
    const val COLUMN_TEXT: String = "text"
    const val COLUMN_CUSTOM_VALUES: String = "custom_values"
    const val COLUMN_FIELD_ID: String = "field_id"
    const val COLUMN_TYPE: String = "type"
    const val COLUMN_PATH: String = "path"
    const val COLUMN_SORT_ORDER: String = "sort_order"
    const val COLUMN_CREATED_AT: String = "created_at"
    const val COLUMN_UPDATED_AT: String = "updated_at"
    const val COLUMN_GROUP_ID: String = "group_id"
    const val COLUMN_IS_READ: String = "is_read"

    fun getSupportDatabase(context: Context): SupportSQLiteDatabase {
        return AppDatabase.getInstance(context).openHelper.writableDatabase
    }

    fun globalSearch(
        context: Context,
        query: String?
    ): MutableList<SearchResultsAdapter.SearchResult> {
        val results: MutableList<SearchResultsAdapter.SearchResult> = ArrayList()
        if (query == null) return results
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return results
        val lowerQuery = trimmed.lowercase()
        val db = getSupportDatabase(context)
        val templateMap: MutableMap<String, FieldTemplate> = HashMap()
        db.query("SELECT * FROM $TABLE_FIELD_TEMPLATES").use { c ->
            val idIdx = c.getColumnIndexOrThrow(COLUMN_ID)
            val nameIdx = c.getColumnIndexOrThrow(COLUMN_NAME)
            val typeIdx = c.getColumnIndexOrThrow(COLUMN_TYPE)
            val optIdx = c.getColumnIndexOrThrow("options")
            val reqIdx = c.getColumnIndexOrThrow("is_required")
            val sortIdx = c.getColumnIndexOrThrow(COLUMN_SORT_ORDER)
            val autoFillIdx = c.getColumnIndex("is_auto_fill")
            while (c.moveToNext()) {
                val t = FieldTemplate(
                    c.getInt(idIdx),
                    c.getString(nameIdx),
                    c.getString(typeIdx),
                    c.getString(optIdx),
                    c.getInt(reqIdx) == 1,
                    c.getInt(sortIdx),
                    autoFillIdx != -1 && c.getInt(autoFillIdx) == 1
                )
                templateMap[t.id.toString()] = t
            }
        }
        val machineSql = "SELECT $COLUMN_ID, $COLUMN_NAME FROM $TABLE_MACHINES ORDER BY $COLUMN_SORT_ORDER ASC"
        db.query(machineSql).use { c ->
            val idIdx = c.getColumnIndexOrThrow(COLUMN_ID)
            val nameIdx = c.getColumnIndexOrThrow(COLUMN_NAME)
            while (c.moveToNext()) {
                val id = c.getInt(idIdx)
                val name = c.getString(nameIdx)
                if (!name.isNullOrEmpty() && name.lowercase().contains(lowerQuery)) {
                    results.add(
                        SearchResultsAdapter.SearchResult(
                            SearchResultsAdapter.TYPE_MACHINE,
                            id, 0, 0, name, TermsHelper.getMachineSingle(context)
                        )
                    )
                }
            }
        }
        val groupSql = "SELECT g.$COLUMN_ID, g.$COLUMN_MACHINE_ID, g.$COLUMN_NAME, m.$COLUMN_NAME FROM $TABLE_GROUPS g LEFT JOIN $TABLE_MACHINES m ON m.$COLUMN_ID = g.$COLUMN_MACHINE_ID ORDER BY g.$COLUMN_SORT_ORDER ASC"
        db.query(groupSql).use { c ->
            while (c.moveToNext()) {
                val groupId = c.getInt(0)
                val machineId = c.getInt(1)
                val groupName = c.getString(2)
                val machineName = if (c.isNull(3)) "" else c.getString(3)
                if (!groupName.isNullOrEmpty() && groupName.lowercase().contains(lowerQuery)) {
                    val subtitle = if (machineName.isEmpty()) "Группа" else "Группа · $machineName"
                    results.add(
                        SearchResultsAdapter.SearchResult(
                            SearchResultsAdapter.TYPE_GROUP, machineId, groupId, 0, groupName, subtitle
                        )
                    )
                }
            }
        }
        val fieldSql = "SELECT f.$COLUMN_ID, f.$COLUMN_MACHINE_ID, f.$COLUMN_GROUP_ID, f.$COLUMN_TITLE, f.$COLUMN_TEXT, f.$COLUMN_CUSTOM_VALUES, m.$COLUMN_NAME, g.$COLUMN_NAME FROM $TABLE_FIELDS f LEFT JOIN $TABLE_MACHINES m ON m.$COLUMN_ID = f.$COLUMN_MACHINE_ID LEFT JOIN $TABLE_GROUPS g ON g.$COLUMN_ID = f.$COLUMN_GROUP_ID ORDER BY f.$COLUMN_SORT_ORDER ASC"
        val gson = Gson()
        val mapType = object : TypeToken<MutableMap<String?, String?>?>() {}.type
        db.query(fieldSql).use { c ->
            while (c.moveToNext()) {
                val fieldId = c.getInt(0)
                val machineId = c.getInt(1)
                val groupId = c.getInt(2)
                val title = c.getString(3)
                val text = c.getString(4)
                val customValues = c.getString(5)
                val machineName = if (c.isNull(6)) "" else c.getString(6)
                val groupName = if (c.isNull(7)) "" else c.getString(7)
                val titleMatch = !title.isNullOrEmpty() && title.lowercase().contains(lowerQuery)
                val textMatch = !text.isNullOrEmpty() && text.lowercase().contains(lowerQuery)
                var customMatchPreview: String? = null
                if (!customValues.isNullOrEmpty() && customValues.trim().isNotEmpty() && customValues != "{}") {
                    try {
                        val values = gson.fromJson<MutableMap<String?, String?>?>(customValues, mapType)
                        if (values != null) {
                            for (entry in values.entries) {
                                val templateIdStr = entry.key ?: continue
                                val `val` = entry.value
                                if (`val`.isNullOrEmpty() || `val`.trim().isEmpty() || `val` == "false") continue
                                val template = templateMap[templateIdStr] ?: continue
                                val fieldName = template.name ?: continue
                                val nameMatch = fieldName.lowercase().contains(lowerQuery)
                                val valueMatch = `val`.lowercase().contains(lowerQuery)
                                if (nameMatch || valueMatch) {
                                    customMatchPreview = "$fieldName: $`val`"
                                    break
                                }
                            }
                        }
                    } catch (ignored: Exception) {
                    }
                }
                if (!titleMatch && !textMatch && customMatchPreview == null) continue
                val subtitle = StringBuilder()
                if (machineName.isNotEmpty()) subtitle.append(machineName)
                if (groupName.isNotEmpty()) {
                    if (subtitle.isNotEmpty()) subtitle.append(" · ")
                    subtitle.append(groupName)
                }
                if (!text.isNullOrEmpty() && subtitle.length < 40) {
                    if (subtitle.isNotEmpty()) subtitle.append(" · ")
                    val preview = if (text.length > 60) text.substring(0, 60) + "…" else text
                    subtitle.append(preview)
                }
                if (customMatchPreview != null) {
                    if (subtitle.isNotEmpty()) subtitle.append(" · ")
                    subtitle.append(customMatchPreview)
                }
                val safeTitle = title ?: ""
                results.add(
                    SearchResultsAdapter.SearchResult(
                        SearchResultsAdapter.TYPE_FIELD, machineId, groupId, fieldId, safeTitle, subtitle.toString()
                    )
                )
            }
        }
        return results
    }
}