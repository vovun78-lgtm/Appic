package com.example.appic.utils.statistics

import com.google.gson.Gson

class StatisticsConfig {
    var version: Int = 1

    var name: String? = null

    var scopeType: ScopeType = ScopeType.ALL
    var scopeIds: MutableList<Int?> = ArrayList<Int?>()

    var startDate: Long? = null
    var endDate: Long? = null

    var filters: MutableList<FilterCondition?> = ArrayList<FilterCondition?>()
    var logic: LogicOp = LogicOp.AND

    var groupBy: GroupByType = GroupByType.MACHINE
    var groupByTemplateId: Int? = null

    var metrics: MutableList<MetricDef?> = ArrayList<MetricDef?>()

    var viewType: ViewType = ViewType.TABLE

    var sortDesc: Boolean = true

    var limit: Int = 100

    fun copy(): StatisticsConfig? {
        val gson = Gson()
        return gson.fromJson<StatisticsConfig?>(gson.toJson(this), StatisticsConfig::class.java)
    }

    fun toJson(): String? {
        return Gson().toJson(this)
    }

    companion object {
        fun fromJson(json: String?): StatisticsConfig {
            if (json == null || json.isEmpty()) return StatisticsConfig()
            try {
                val c = Gson().fromJson<StatisticsConfig?>(json, StatisticsConfig::class.java)
                if (c == null) return StatisticsConfig()
                return c
            } catch (e: Exception) {
                return StatisticsConfig()
            }
        }
    }
}