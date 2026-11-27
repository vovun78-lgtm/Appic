package com.example.appic.database.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "groups",
    foreignKeys = [ForeignKey(
        entity = Machine::class,
        parentColumns = ["id"],
        childColumns = ["machine_id"],
        onDelete = ForeignKey.NO_ACTION,
        onUpdate = ForeignKey.NO_ACTION
    )],
    indices = [Index(name = "idx_groups_machine", value = ["machine_id", "sort_order"])]
)
class Group(
    @JvmField @field:ColumnInfo(name = "id") @field:PrimaryKey(autoGenerate = true) var id: Int,
    @JvmField @field:ColumnInfo(name = "machine_id") var machineId: Int,
    @JvmField @field:ColumnInfo(name = "name") var name: String?,
    @JvmField @field:ColumnInfo(name = "sort_order", defaultValue = "0") var order: Int
) {
    @Ignore
    private var hasUnread = false

    fun hasUnread(): Boolean = hasUnread
    fun setHasUnread(hasUnread: Boolean) { this.hasUnread = hasUnread }
}