package com.example.appic.utils.statistics

class MetricDef {
    var type: MetricType? = MetricType.COUNT

    /** Для COUNT — null. Для остальных — "template:42" или "createdAt"  */
    var fieldKey: String? = null

    constructor()

    constructor(type: MetricType?) {
        this.type = type
    }

    constructor(type: MetricType?, fieldKey: String?) {
        this.type = type
        this.fieldKey = fieldKey
    }
}