package com.example.appic.utils.statistics

class StatisticsResult {
    var metricLabels: MutableList<String?> = ArrayList<String?>()
    var columnLabels: MutableList<String?> = ArrayList<String?>()
    var rows: MutableList<StatisticsRow?>? = ArrayList<StatisticsRow?>()
    var groupByLabel: String = ""
    var errorMessage: String? = null

    val isEmpty: Boolean
        get() = rows == null || rows!!.isEmpty()
}