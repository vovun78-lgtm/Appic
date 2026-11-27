package com.example.appic.database.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "field_templates")
class FieldTemplate(
    @JvmField @field:ColumnInfo(name = "id") @field:PrimaryKey(autoGenerate = true) var id: Int,
    @JvmField @field:ColumnInfo(name = "name") var name: String?,
    @JvmField @field:ColumnInfo(name = "type") var type: String?,
    @JvmField @field:ColumnInfo(name = "options") var options: String?,
    @JvmField @field:ColumnInfo(name = "is_required") var isRequired: Boolean,
    @JvmField @field:ColumnInfo(name = "sort_order") var sortOrder: Int,
    @JvmField @field:ColumnInfo(name = "is_auto_fill", defaultValue = "0") var isAutoFill: Boolean
)