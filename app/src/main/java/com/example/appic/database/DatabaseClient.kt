package com.example.appic.database

import android.content.Context
import com.example.appic.database.dao.FieldDao
import com.example.appic.database.dao.FieldTemplateDao
import com.example.appic.database.dao.GroupDao
import com.example.appic.database.dao.MachineDao
import com.example.appic.database.dao.MachineGroupDao
import com.example.appic.database.dao.MediaDao
import com.example.appic.database.dao.ReportDefinitionDao
import kotlin.concurrent.Volatile

class DatabaseClient private constructor(context: Context) {
    private val db: AppDatabase = AppDatabase.getInstance(context)

    fun fieldDao(): FieldDao? = db.fieldDao()
    fun groupDao(): GroupDao? = db.groupDao()
    fun machineDao(): MachineDao? = db.machineDao()
    fun machineGroupDao(): MachineGroupDao? = db.machineGroupDao()
    fun mediaDao(): MediaDao? = db.mediaDao()
    fun fieldTemplateDao(): FieldTemplateDao? = db.fieldTemplateDao()
    fun reportDefinitionDao(): ReportDefinitionDao? = db.reportDefinitionDao()
    fun database(): AppDatabase = db

    companion object {
        @Volatile
        private var instance: DatabaseClient? = null

        fun getInstance(context: Context): DatabaseClient {
            if (instance == null) {
                synchronized(DatabaseClient::class.java) {
                    if (instance == null) {
                        instance = DatabaseClient(context.applicationContext)
                    }
                }
            }
            return instance!!
        }
    }
}