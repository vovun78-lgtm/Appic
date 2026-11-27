package com.example.appic.database.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "media",
    foreignKeys = [ForeignKey(
        entity = Field::class,
        parentColumns = ["id"],
        childColumns = ["field_id"],
        onDelete = ForeignKey.NO_ACTION,
        onUpdate = ForeignKey.NO_ACTION
    )],
    indices = [
        Index(name = "idx_media_field", value = ["field_id"]),
        Index(name = "idx_media_path", value = ["path"])
    ]
)
class Media(
    @JvmField @field:ColumnInfo(name = "id") @field:PrimaryKey(autoGenerate = true) var id: Int,
    @JvmField @field:ColumnInfo(name = "field_id") var fieldId: Int,
    @JvmField @field:ColumnInfo(name = "type") var type: String?,
    @JvmField @field:ColumnInfo(name = "path") var path: String?
)