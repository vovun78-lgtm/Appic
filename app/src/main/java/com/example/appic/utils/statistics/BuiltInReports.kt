package com.example.appic.utils.statistics

import android.content.Context
import android.util.Log
import com.example.appic.database.DatabaseHelper
import com.example.appic.database.models.FieldTemplate
import java.util.Calendar

object BuiltInReports {
    private const val TAG = "BuiltInReports"

    fun build(context: Context?): MutableList<BuiltIn?> {
        val list: MutableList<BuiltIn?> = ArrayList<BuiltIn?>()
        list.add(
            BuiltIn(
                "by_month", "Записи по месяцам",
                "Динамика записей по месяцам",
                byMonthConfig()
            )
        )
        list.add(
            BuiltIn(
                "top_machines", "Топ объектов по записям",
                "Объекты с наибольшим количеством записей",
                topMachinesConfig()
            )
        )
        list.add(
            BuiltIn(
                "by_group", "Записи по группам",
                "Распределение записей по группам",
                byGroupConfig()
            )
        )
        val templates = loadTemplates(context)
        for (t in templates) {
            // ✅ ИСПРАВЛЕНИЕ: t.type вместо t.getType(), t.id вместо t.getId(), t.name вместо t.getName()
            if ("DROPDOWN" == t.type) {
                list.add(
                    BuiltIn(
                        "field_" + t.id,
                        "Распределение по «" + t.name + "»",
                        "Количество записей по значениям поля",
                        byFieldConfig(t.id)
                    )
                )
            }
            if ("RATING" == t.type) {
                list.add(
                    BuiltIn(
                        "avg_rating_" + t.id,
                        "Средний «" + t.name + "» по объектам",
                        "Средняя оценка по каждому объекту",
                        avgByMachineConfig(t.id)
                    )
                )
            }
            if ("PROGRESS" == t.type) {
                list.add(
                    BuiltIn(
                        "avg_progress_" + t.id,
                        "Средний «" + t.name + "» по объектам",
                        "Средний прогресс по каждому объекту",
                        avgByMachineConfig(t.id)
                    )
                )
            }
            if ("NUMBER" == t.type) {
                list.add(
                    BuiltIn(
                        "sum_field_" + t.id,
                        "Сумма «" + t.name + "» по объектам",
                        "Суммарное значение по каждому объекту",
                        sumByMachineConfig(t.id)
                    )
                )
            }
        }
        return list
    }

    private fun byMonthConfig(): StatisticsConfig {
        val c = StatisticsConfig()
        c.name = "Записи по месяцам"
        c.groupBy = GroupByType.MONTH
        c.metrics.add(MetricDef(MetricType.COUNT))
        c.viewType = ViewType.LINE
        c.sortDesc = false
        c.limit = 60
        return c
    }

    private fun topMachinesConfig(): StatisticsConfig {
        val c = StatisticsConfig()
        c.name = "Топ объектов"
        c.groupBy = GroupByType.MACHINE
        c.metrics.add(MetricDef(MetricType.COUNT))
        c.viewType = ViewType.BAR
        c.sortDesc = true
        c.limit = 10
        return c
    }

    private fun byGroupConfig(): StatisticsConfig {
        val c = StatisticsConfig()
        c.name = "Записи по группам"
        c.groupBy = GroupByType.GROUP
        c.metrics.add(MetricDef(MetricType.COUNT))
        c.viewType = ViewType.PIE
        c.sortDesc = true
        c.limit = 20
        return c
    }

    private fun byFieldConfig(templateId: Int): StatisticsConfig {
        val c = StatisticsConfig()
        c.groupBy = GroupByType.FIELD
        c.groupByTemplateId = templateId
        c.metrics.add(MetricDef(MetricType.COUNT))
        c.viewType = ViewType.PIE
        c.sortDesc = true
        c.limit = 20
        return c
    }

    private fun avgByMachineConfig(templateId: Int): StatisticsConfig {
        val c = StatisticsConfig()
        c.groupBy = GroupByType.MACHINE
        c.metrics.add(MetricDef(MetricType.COUNT))
        c.metrics.add(MetricDef(MetricType.AVG, "template:" + templateId))
        c.viewType = ViewType.TABLE
        c.sortDesc = true
        c.limit = 50
        return c
    }

    private fun sumByMachineConfig(templateId: Int): StatisticsConfig {
        val c = StatisticsConfig()
        c.groupBy = GroupByType.MACHINE
        c.metrics.add(MetricDef(MetricType.COUNT))
        c.metrics.add(MetricDef(MetricType.SUM, "template:" + templateId))
        c.viewType = ViewType.TABLE
        c.sortDesc = true
        c.limit = 50
        return c
    }

    private fun loadTemplates(context: Context?): MutableList<FieldTemplate> {
        val list: MutableList<FieldTemplate> = ArrayList<FieldTemplate>()
        // ✅ ИСПРАВЛЕНИЕ: context!! — DatabaseHelper.getSupportDatabase требует non-null Context
        if (context == null) return list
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
                            c.getInt(idIdx),
                            c.getString(nameIdx),
                            c.getString(typeIdx),
                            c.getString(optIdx),
                            c.getInt(reqIdx) == 1,
                            c.getInt(sortIdx),
                            autoIdx != -1 && c.getInt(autoIdx) == 1
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "loadTemplates failed", e)
        }
        return list
    }

    /** Дефолтный период "За всё время" (без ограничений).  */
    fun periodAllTime(): Array<Long?> {
        return arrayOf<Long?>(null, null)
    }

    // ✅ ИСПРАВЛЕНИЕ: arrayOf<Long?> вместо arrayOf<Long> — тип возвращаемого значения Array<Long?>
    fun periodThisMonth(): Array<Long?> {
        val c = Calendar.getInstance()
        c.set(Calendar.DAY_OF_MONTH, 1)
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        val start = c.getTimeInMillis()
        c.add(Calendar.MONTH, 1)
        val end = c.getTimeInMillis() - 1
        return arrayOf<Long?>(start, end)
    }

    fun periodLastMonth(): Array<Long?> {
        val c = Calendar.getInstance()
        c.add(Calendar.MONTH, -1)
        c.set(Calendar.DAY_OF_MONTH, 1)
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        val start = c.getTimeInMillis()
        c.add(Calendar.MONTH, 1)
        val end = c.getTimeInMillis() - 1
        return arrayOf<Long?>(start, end)
    }

    fun periodThisYear(): Array<Long?> {
        val c = Calendar.getInstance()
        c.set(Calendar.DAY_OF_YEAR, 1)
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        val start = c.getTimeInMillis()
        c.add(Calendar.YEAR, 1)
        val end = c.getTimeInMillis() - 1
        return arrayOf<Long?>(start, end)
    }

    fun periodLast30Days(): Array<Long?> {
        val end = System.currentTimeMillis()
        val start = end - 30L * 24 * 60 * 60 * 1000
        return arrayOf<Long?>(start, end)
    }

    class BuiltIn(
        var id: String?,
        var title: String?,
        var description: String?,
        var config: StatisticsConfig?
    )
}