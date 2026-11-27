package com.example.appic.utils.statistics

class StatisticsRow {
    var label: String? = null
    var metrics: MutableList<Double?>? = ArrayList<Double?>()

    constructor()

    constructor(label: String?, metrics: MutableList<Double?>?) {
        this.label = label
        this.metrics = metrics
    }
}