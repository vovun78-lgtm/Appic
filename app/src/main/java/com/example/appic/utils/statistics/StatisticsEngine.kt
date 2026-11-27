package com.example.appic.utils.statistics

import android.content.Context
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.appic.database.DatabaseHelper
import com.example.appic.database.models.FieldTemplate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Suppress("SpellCheckingInspection")
object StatisticsEngine {
    private const val TAG = "StatisticsEngine"

    fun execute(context: Context, config: StatisticsConfig): StatisticsResult {
        val result = StatisticsResult()
        try {
            val db = DatabaseHelper.getSupportDatabase(context)
            val machineIds = resolveScopeMachines(db, config)
            if (machineIds.isEmpty()) {
                result.errorMessage = "Нет объектов в выбранной области"
                return result
            }
            val sql = StringBuilder()
            val args: MutableList<Any?> = ArrayList()
            val where = StringBuilder()
            where.append("f.machine_id IN (")
            for (i in machineIds.indices) {
                if (i > 0) where.append(",")
                where.append("?")
                args.add(machineIds[i])
            }
            where.append(")")
            if (config.startDate != null) {
                where.append(" AND f.created_at >= ?")
                args.add(config.startDate)
            }
            if (config.endDate != null) {
                where.append(" AND f.created_at <= ?")
                args.add(config.endDate)
            }
            if (config.filters.isNotEmpty()) {
                for (fc in config.filters) {
                    val sub = buildFilterClause(fc, args, context)
                    if (!sub.isNullOrEmpty()) {
                        where.append(" AND (").append(sub).append(")")
                    }
                }
            }
            val groupExpr = buildGroupExpr(config)
            result.groupByLabel = buildGroupLabel(config)
            val selectMetrics = StringBuilder()
            for (i in config.metrics.indices) {
                val m = config.metrics[i] ?: continue
                selectMetrics.append(", ").append(buildMetricExpr(m)).append(" AS m").append(i)
                result.metricLabels.add(buildMetricLabel(m, context))
            }
            if (config.metrics.isEmpty()) {
                selectMetrics.append(", COUNT(*) AS m0")
                result.metricLabels.add("Количество")
            }
            sql.append("SELECT ").append(groupExpr).append(" AS grp").append(selectMetrics)
            sql.append(" FROM fields f")
            sql.append(" LEFT JOIN machines m ON m.id = f.machine_id")
            sql.append(" LEFT JOIN groups g ON g.id = f.group_id")
            sql.append(" WHERE ").append(where)
            sql.append(" GROUP BY grp")
            sql.append(if (config.sortDesc) " ORDER BY m0 DESC" else " ORDER BY m0 ASC")
            if (config.limit > 0) sql.append(" LIMIT ").append(config.limit)
            Log.d(TAG, "SQL: $sql")
            Log.d(TAG, "ARGS: $args")
            db.query(sql.toString(), args.toTypedArray()).use { c ->
                result.columnLabels.add(result.groupByLabel)
                result.columnLabels.addAll(result.metricLabels)
                val colGrp = c.getColumnIndex("grp")
                val rows: MutableList<StatisticsRow?> = result.rows ?: mutableListOf()
                while (c.moveToNext()) {
                    val grp = if (c.isNull(colGrp)) null else c.getString(colGrp)
                    val vals: MutableList<Double?> = ArrayList()
                    for (i in config.metrics.indices) {
                        val idx = c.getColumnIndex("m$i")
                        if (idx >= 0) vals.add(if (c.isNull(idx)) 0.0 else c.getDouble(idx))
                    }
                    if (config.metrics.isEmpty()) {
                        val idx = c.getColumnIndex("m0")
                        if (idx >= 0) vals.add(if (c.isNull(idx)) 0.0 else c.getDouble(idx))
                    }
                    rows.add(StatisticsRow(grp ?: "—", vals))
                }
                result.rows = rows
            }
        } catch (e: Exception) {
            Log.e(TAG, "execute failed", e)
            result.errorMessage = "Ошибка выполнения: ${e.message}"
        }
        return result
    }

    fun countFields(context: Context, config: StatisticsConfig): Int {
        try {
            val db = DatabaseHelper.getSupportDatabase(context)
            val machineIds = resolveScopeMachines(db, config)
            if (machineIds.isEmpty()) return 0
            val where = StringBuilder()
            where.append("f.machine_id IN (")
            for (i in machineIds.indices) {
                if (i > 0) where.append(",")
                where.append("?")
            }
            where.append(")")
            val args: MutableList<Any?> = machineIds.filterNotNull().toMutableList()
            if (config.startDate != null) {
                where.append(" AND f.created_at >= ?")
                args.add(config.startDate)
            }
            if (config.endDate != null) {
                where.append(" AND f.created_at <= ?")
                args.add(config.endDate)
            }
            db.query("SELECT COUNT(*) FROM fields f WHERE $where", args.toTypedArray()).use { c ->
                if (c.moveToFirst()) return c.getInt(0)
            }
        } catch (e: Exception) {
            Log.e(TAG, "countFields failed", e)
        }
        return 0
    }

    private fun resolveScopeMachines(
        db: SupportSQLiteDatabase,
        config: StatisticsConfig
    ): MutableList<Int?> {
        val list: MutableList<Int?> = ArrayList()
        try {
            when (config.scopeType) {
                ScopeType.ALL -> db.query("SELECT id FROM machines").use { c ->
                    while (c.moveToNext()) list.add(c.getInt(0))
                }
                ScopeType.MACHINE -> {
                    for (id in config.scopeIds) if (id != null) list.add(id)
                }
                ScopeType.MACHINE_GROUP -> {
                    if (config.scopeIds.isNotEmpty()) {
                        val ids = config.scopeIds.filterNotNull().joinToString(",")
                        db.query("SELECT id FROM machines WHERE group_id IN ($ids)").use { c ->
                            while (c.moveToNext()) list.add(c.getInt(0))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "resolveScope failed", e)
        }
        return list
    }

    private fun buildGroupExpr(config: StatisticsConfig): String = when (config.groupBy) {
        GroupByType.NONE -> "'Всего'"
        GroupByType.MACHINE -> "m.name"
        GroupByType.GROUP -> "COALESCE(g.name, '(без группы)')"
        GroupByType.MONTH -> "strftime('%Y-%m', f.created_at/1000, 'unixepoch')"
        GroupByType.YEAR -> "strftime('%Y', f.created_at/1000, 'unixepoch')"
        GroupByType.FIELD -> {
            val tid = config.groupByTemplateId
            if (tid == null) "'Всего'"
            else "json_extract(f.custom_values, '$.\"$tid\"')"
        }
    }

    private fun buildGroupLabel(config: StatisticsConfig): String = when (config.groupBy) {
        GroupByType.NONE -> "Всего"
        GroupByType.MACHINE -> "Объект"
        GroupByType.GROUP -> "Группа"
        GroupByType.MONTH -> "Месяц"
        GroupByType.YEAR -> "Год"
        GroupByType.FIELD -> "Значение"
    }

    private fun buildMetricExpr(metric: MetricDef): String {
        if (metric.type == MetricType.COUNT) return "COUNT(*)"
        val fieldExpr = fieldExpr(metric.fieldKey) ?: return "COUNT(*)"
        return when (metric.type) {
            MetricType.SUM -> "SUM(CAST($fieldExpr AS REAL))"
            MetricType.AVG -> "AVG(CAST($fieldExpr AS REAL))"
            MetricType.MIN -> "MIN(CAST($fieldExpr AS REAL))"
            MetricType.MAX -> "MAX(CAST($fieldExpr AS REAL))"
            else -> "COUNT(*)"
        }
    }

    private fun buildMetricLabel(metric: MetricDef, context: Context): String {
        val base = when (metric.type) {
            MetricType.COUNT -> "Количество"
            MetricType.SUM -> "Сумма"
            MetricType.AVG -> "Среднее"
            MetricType.MIN -> "Мин."
            MetricType.MAX -> "Макс."
            else -> "Значение"
        }
        if (metric.type != MetricType.COUNT && metric.fieldKey != null) {
            val name = fieldName(metric.fieldKey, context)
            if (name != null) return "$base $name"
        }
        return base
    }

    private fun fieldName(fieldKey: String?, context: Context): String? {
        if (fieldKey == null) return null
        if (fieldKey.startsWith("template:")) {
            try {
                val templateId = fieldKey.substring("template:".length).toInt()
                for (t in loadTemplates(context)) {
                    if (t.id == templateId) return t.name
                }
            } catch (e: Exception) {
                Log.w(TAG, "fieldName: bad key=$fieldKey", e)
            }
        } else if ("createdAt" == fieldKey) return "дата"
        else if ("updatedAt" == fieldKey) return "изм."
        return null
    }

    private fun loadTemplates(context: Context): MutableList<FieldTemplate> {
        val list: MutableList<FieldTemplate> = ArrayList()
        try {
            val db = DatabaseHelper.getSupportDatabase(context)
            db.query("SELECT * FROM field_templates").use { c ->
                val idIdx = c.getColumnIndexOrThrow("id")
                val nameIdx = c.getColumnIndexOrThrow("name")
                val typeIdx = c.getColumnIndexOrThrow("type")
                val optIdx = c.getColumnIndexOrThrow("options")
                val reqIdx = c.getColumnIndexOrThrow("is_required")
                val sortIdx = c.getColumnIndexOrThrow("sort_order")
                val autoIdx = c.getColumnIndex("is_auto_fill")
                while (c.moveToNext()) {
                    list.add(
                        FieldTemplate(
                            c.getInt(idIdx), c.getString(nameIdx),
                            c.getString(typeIdx), c.getString(optIdx),
                            c.getInt(reqIdx) == 1, c.getInt(sortIdx),
                            autoIdx != -1 && c.getInt(autoIdx) == 1
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "loadTemplates failed", e)
        }
        return list
    }

    private fun fieldExpr(fieldKey: String?): String? {
        if (fieldKey == null) return null
        if (fieldKey.startsWith("template:")) {
            val id = fieldKey.substring("template:".length)
            return "json_extract(f.custom_values, '$.\"$id\"')"
        }
        if ("createdAt" == fieldKey) return "f.created_at"
        if ("updatedAt" == fieldKey) return "f.updated_at"
        return null
    }

    private fun getTemplateType(context: Context, fieldKey: String?): String? {
        if (fieldKey == null || !fieldKey.startsWith("template:")) return null
        try {
            val templateId = fieldKey.substring("template:".length).toInt()
            val db = DatabaseHelper.getSupportDatabase(context)
            db.query("SELECT type FROM field_templates WHERE id=?", arrayOf<Any>(templateId)).use { c ->
                if (c.moveToFirst()) return c.getString(0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "getTemplateType failed for $fieldKey", e)
        }
        return null
    }

    private fun buildFilterClause(
        fc: FilterCondition?,
        args: MutableList<Any?>,
        context: Context
    ): String? {
        if (fc == null || fc.fieldKey == null || fc.op == null) return null
        if ("hasMedia" == fc.fieldKey) {
            var op = "(SELECT COUNT(*) FROM media WHERE field_id = f.id) > 0"
            if (fc.boolValue == false) op = "NOT $op"
            return op
        }
        if ("isRead" == fc.fieldKey) {
            val b = fc.boolValue ?: return null
            return "f.is_read = ${if (b) "1" else "0"}"
        }
        val field = fieldExpr(fc.fieldKey) ?: return null
        return when (fc.op) {
            FilterOp.EQUALS -> when {
                fc.stringValue != null -> { args.add(fc.stringValue); "$field = ?" }
                fc.numberValue != null -> { args.add(fc.numberValue); "CAST($field AS REAL) = ?" }
                else -> null
            }
            FilterOp.NOT_EQUALS -> when {
                fc.stringValue != null -> { args.add(fc.stringValue); "($field IS NULL OR $field <> ?)" }
                fc.numberValue != null -> { args.add(fc.numberValue); "CAST($field AS REAL) <> ?" }
                else -> null
            }
            FilterOp.CONTAINS -> {
                if (fc.stringValue != null) {
                    args.add("%${fc.stringValue}%")
                    "$field LIKE ?"
                } else null
            }
            FilterOp.NOT_EMPTY -> "($field IS NOT NULL AND $field <> '')"
            FilterOp.EMPTY -> "($field IS NULL OR $field = '')"
            FilterOp.GREATER -> numericOp(fc, args, field, ">")
            FilterOp.GREATER_EQ -> numericOp(fc, args, field, ">=")
            FilterOp.LESS -> numericOp(fc, args, field, "<")
            FilterOp.LESS_EQ -> numericOp(fc, args, field, "<=")
            FilterOp.BETWEEN -> buildBetweenClause(fc, args, context, field)
            FilterOp.CHECKED -> "$field = 'true'"
            FilterOp.UNCHECKED -> "($field IS NULL OR $field <> 'true')"
            FilterOp.IN -> {
                if (fc.listValues.isNotEmpty()) {
                    val placeholders = fc.listValues.joinToString(",") { "?" }
                    args.addAll(fc.listValues)
                    "$field IN ($placeholders)"
                } else null
            }
            else -> null
        }
    }

    private fun numericOp(
        fc: FilterCondition,
        args: MutableList<Any?>,
        field: String,
        sign: String
    ): String? {
        val v = fc.numberValue ?: return null
        args.add(v)
        return "CAST($field AS REAL) $sign ?"
    }

    private fun buildBetweenClause(
        fc: FilterCondition,
        args: MutableList<Any?>,
        context: Context,
        field: String
    ): String? {
        val dateStart = fc.dateStart
        val dateEnd = fc.dateEnd
        if (dateStart == null || dateEnd == null) {
            val v = fc.numberValue ?: return null
            args.add(v)
            return "CAST($field AS REAL) = ?"
        }
        val templateType = getTemplateType(context, fc.fieldKey)
        val isStringDate = "DATE" == templateType || "DATETIME" == templateType
        if (isStringDate) {
            val pattern = if ("DATETIME" == templateType) "dd.MM.yyyy HH:mm" else "dd.MM.yyyy"
            val sdf = SimpleDateFormat(pattern, Locale.US)
            args.add(sdf.format(Date(dateStart)))
            args.add(sdf.format(Date(dateEnd)))
            return "$field BETWEEN ? AND ?"
        }
        args.add(dateStart)
        args.add(dateEnd)
        return "$field BETWEEN ? AND ?"
    }
}