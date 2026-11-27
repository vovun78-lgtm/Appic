package com.example.appic.database.models

import androidx.room.ColumnInfo
import androidx.room.Embedded

class MachineWithUnread {
    @JvmField
    @Embedded
    var machine: Machine? = null

    @JvmField
    @ColumnInfo(name = "has_unread")
    var hasUnread: Boolean = false
}