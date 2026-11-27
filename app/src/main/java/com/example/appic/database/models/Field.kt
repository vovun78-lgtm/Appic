package com.example.appic.database.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "fields",
    foreignKeys = [ForeignKey(
        entity = Machine::class,
        parentColumns = ["id"],
        childColumns = ["machine_id"],
        onDelete = ForeignKey.NO_ACTION,
        onUpdate = ForeignKey.NO_ACTION
    )],
    indices = [
        Index(name = "idx_fields_machine", value = ["machine_id", "sort_order"]),
        Index(name = "idx_fields_group", value = ["group_id", "sort_order"]),
        Index(name = "idx_fields_machine_title", value = ["machine_id", "title"]),
        Index(name = "idx_fields_machine_unread", value = ["machine_id", "is_read"]),
        Index(name = "idx_fields_group_unread", value = ["group_id", "is_read"])
    ]
)
class Field(
    @JvmField @field:ColumnInfo(name = "id") @field:PrimaryKey(autoGenerate = true) var id: Int,
    @JvmField @field:ColumnInfo(name = "machine_id") var machineId: Int,
    @JvmField @field:ColumnInfo(name = "title") var title: String?,
    @JvmField @field:ColumnInfo(name = "text") var text: String?,
    @JvmField @field:ColumnInfo(name = "created_at") var createdAt: Long,
    @JvmField @field:ColumnInfo(name = "updated_at", defaultValue = "0") var updatedAt: Long,
    @JvmField @field:ColumnInfo(name = "sort_order", defaultValue = "0") var order: Int,
    @JvmField @field:ColumnInfo(name = "group_id", defaultValue = "0") var groupId: Int,
    @JvmField @field:ColumnInfo(name = "is_read", defaultValue = "0") var isRead: Boolean,
    @JvmField @field:ColumnInfo(name = "custom_values") var customValues: String?
)