package com.example.appic.database.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "report_definitions")
class ReportDefinition(
    @JvmField @field:ColumnInfo(name = "id") @field:PrimaryKey(autoGenerate = true) var id: Int,
    @JvmField @field:ColumnInfo(
        name = "name"
    ) var name: String?,
    @JvmField @field:ColumnInfo(name = "config_json") var configJson: String?,
    @JvmField @field:ColumnInfo(name = "created_at") var createdAt: Long,
    @JvmField @field:ColumnInfo(name = "updated_at") var updatedAt: Long
) 