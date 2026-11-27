package com.example.appic.database.models

import androidx.room.ColumnInfo
import androidx.room.Embedded

class GroupWithUnread {

    @JvmField
    @Embedded
    var group: Group? = null

    // ✅ Имя колонки совпадает с алиасом в GroupDao: AS has_unread
    @JvmField
    @field:ColumnInfo(name = "has_unread")
    var hasUnread: Boolean = false
}