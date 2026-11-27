package com.example.appic.database

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.appic.BuildConfig
import com.example.appic.database.dao.FieldDao
import com.example.appic.database.dao.FieldTemplateDao
import com.example.appic.database.dao.GroupDao
import com.example.appic.database.dao.MachineDao
import com.example.appic.database.dao.MachineGroupDao
import com.example.appic.database.dao.MediaDao
import com.example.appic.database.dao.ReportDefinitionDao
import com.example.appic.database.models.Field
import com.example.appic.database.models.FieldTemplate
import com.example.appic.database.models.Group
import com.example.appic.database.models.Machine
import com.example.appic.database.models.MachineGroup
import com.example.appic.database.models.Media
import com.example.appic.database.models.ReportDefinition
import kotlin.concurrent.Volatile

@Database(
    entities = [Field::class, Group::class, Machine::class, MachineGroup::class, Media::class, FieldTemplate::class, ReportDefinition::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun fieldDao(): FieldDao?
    abstract fun groupDao(): GroupDao?
    abstract fun machineDao(): MachineDao?
    abstract fun machineGroupDao(): MachineGroupDao?
    abstract fun mediaDao(): MediaDao?
    abstract fun fieldTemplateDao(): FieldTemplateDao?
    abstract fun reportDefinitionDao(): ReportDefinitionDao?

    companion object {
        private const val TAG = "AppDatabase"
        const val DATABASE_NAME: String = "appic.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun columnExists(
            db: SupportSQLiteDatabase,
            tableName: String?,
            columnName: String
        ): Boolean {
            try {
                db.query("PRAGMA table_info($tableName)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    if (nameIdx < 0) return false
                    while (cursor.moveToNext()) {
                        if (columnName == cursor.getString(nameIdx)) return true
                    }
                }
            } catch (ignored: Exception) {
            }
            return false
        }

        private val FK_CALLBACK: Callback = object : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                try {
                    db.execSQL("PRAGMA foreign_keys=ON")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to enforce PRAGMA foreign_keys=ON", e)
                }
            }
        }

        fun getInstance(context: Context): AppDatabase {
            if (instance == null) {
                synchronized(AppDatabase::class.java) {
                    if (instance == null) {
                        val builder = Room.databaseBuilder(
                            context.applicationContext,
                            AppDatabase::class.java,
                            DATABASE_NAME
                        )
                            .addCallback(FK_CALLBACK)
                        if (BuildConfig.DEBUG) {
                            builder.fallbackToDestructiveMigration()
                        }
                        instance = builder.build()
                    }
                }
            }
            return instance!!
        }
    }
}