package com.example.appic.database.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "machine_groups")
class MachineGroup(
    @JvmField @field:ColumnInfo(name = "id") @field:PrimaryKey(autoGenerate = true) var id: Int,
    @JvmField @field:ColumnInfo(
        name = "name"
    ) var name: String?,
    @JvmField @field:ColumnInfo(name = "sort_order", defaultValue = "0") var order: Int
) 