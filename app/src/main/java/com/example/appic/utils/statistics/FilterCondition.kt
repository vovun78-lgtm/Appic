package com.example.appic.utils.statistics

class FilterCondition {
    /** Ключ поля: "createdAt", "updatedAt", "isRead", "hasMedia", "template:42"  */
    var fieldKey: String? = null

    var op: FilterOp? = null

    var stringValue: String? = null
    var numberValue: Double? = null
    var dateStart: Long? = null
    var dateEnd: Long? = null
    var boolValue: Boolean? = null
    var listValues: MutableList<String?> = ArrayList<String?>()

    constructor()

    constructor(fieldKey: String?, op: FilterOp?) {
        this.fieldKey = fieldKey
        this.op = op
    }
}