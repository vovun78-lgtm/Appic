package com.example.appic.database.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "machines",
    indices = [Index(name = "idx_machines_group", value = ["group_id", "sort_order"])]
)
class Machine(
    @JvmField @field:ColumnInfo(name = "id") @field:PrimaryKey(autoGenerate = true) var id: Int,
    @JvmField @field:ColumnInfo(name = "name") var name: String?,
    @JvmField @field:ColumnInfo(name = "sort_order", defaultValue = "0") var order: Int,
    @JvmField @field:ColumnInfo(name = "group_id", defaultValue = "0") var groupId: Int
) {
    @Ignore
    private var hasUnread = false

    @Ignore
    constructor(id: Int, name: String?, order: Int) : this(id, name, order, 0)

    fun hasUnread(): Boolean = hasUnread
    fun setHasUnread(hasUnread: Boolean) { this.hasUnread = hasUnread }
}