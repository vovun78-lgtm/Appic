package com.example.appic.utils

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.text.TextUtils
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.appic.database.AppDatabase
import com.example.appic.database.DatabaseHelper
import java.io.File
import java.io.IOException

object DatabaseSnapshotHelper {
    private const val TAG = "DatabaseSnapshotHelper"

    @Throws(IOException::class)
    fun createCleanDatabaseCopy(context: Context, destFile: File) {
        if (destFile.exists()) destFile.delete()
        val db = DatabaseHelper.getSupportDatabase(context)
        var copied = false
        try {
            val path = destFile.absolutePath.replace("'", "''")
            db.execSQL("VACUUM INTO '$path'")
            copied = true
        } catch (e: Exception) {
            Log.d(TAG, "VACUUM INTO не поддерживается, используем checkpoint+copy", e)
        }
        if (!copied) {
            try {
                db.query("PRAGMA wal_checkpoint(TRUNCATE)").use { c ->
                    if (c != null) c.moveToFirst()
                }
            } catch (e: Exception) {
                Log.w(TAG, "WAL checkpoint failed", e)
            }
            val srcDb = context.getDatabasePath(DatabaseHelper.DATABASE_NAME)
            ZipFileUtils.copyFile(srcDb, destFile)
        }
        if (!destFile.exists() || destFile.length() == 0L) {
            throw IOException("Failed to create database snapshot")
        }
    }

    fun createFilteredDatabase(context: Context?, destDbFile: File, startDate: Long?, endDate: Long?): Boolean {
        val originalDb = DatabaseHelper.getSupportDatabase(context!!)
        var filteredDb: SQLiteDatabase? = null
        try {
            if (destDbFile.exists()) destDbFile.delete()
            filteredDb = SQLiteDatabase.openDatabase(destDbFile.absolutePath, null, SQLiteDatabase.CREATE_IF_NECESSARY)
            createAllTables(filteredDb)
            if (!AppDatabase.columnExists(originalDb, DatabaseHelper.TABLE_FIELDS, DatabaseHelper.COLUMN_CREATED_AT)) return false
            val filteredFieldIds: MutableList<Int?> = ArrayList()
            originalDb.query("SELECT ${DatabaseHelper.COLUMN_ID} FROM ${DatabaseHelper.TABLE_FIELDS} WHERE ${DatabaseHelper.COLUMN_CREATED_AT} BETWEEN ? AND ?", arrayOf<Any?>(startDate, endDate)).use { c ->
                while (c.moveToNext()) filteredFieldIds.add(c.getInt(0))
            }
            if (filteredFieldIds.isEmpty()) return true
            val idsStr = TextUtils.join(",", filteredFieldIds)
            val machineIds: MutableList<Int?> = ArrayList()
            originalDb.query("SELECT DISTINCT ${DatabaseHelper.COLUMN_MACHINE_ID} FROM ${DatabaseHelper.TABLE_FIELDS} WHERE ${DatabaseHelper.COLUMN_ID} IN ($idsStr)").use { c ->
                while (c.moveToNext()) machineIds.add(c.getInt(0))
            }
            val machineGroupIds: MutableSet<Int?> = HashSet()
            if (machineIds.isNotEmpty()) {
                val machineIdsStr = TextUtils.join(",", machineIds)
                originalDb.query("SELECT DISTINCT ${DatabaseHelper.COLUMN_GROUP_ID} FROM ${DatabaseHelper.TABLE_MACHINES} WHERE ${DatabaseHelper.COLUMN_ID} IN ($machineIdsStr)").use { c ->
                    while (c.moveToNext()) {
                        val gid = c.getInt(0)
                        if (gid != 0) machineGroupIds.add(gid)
                    }
                }
            }
            for (gid in machineGroupIds) {
                originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MACHINE_GROUPS} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(gid!!)).use { c ->
                    if (c.moveToFirst()) copyRowToTable(filteredDb, c, DatabaseHelper.TABLE_MACHINE_GROUPS)
                }
            }
            for (machineId in machineIds) {
                originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MACHINES} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(machineId!!)).use { c ->
                    if (c.moveToFirst()) copyRowToTable(filteredDb, c, DatabaseHelper.TABLE_MACHINES)
                }
            }
            if (machineIds.isNotEmpty()) {
                val machineIdsStr = TextUtils.join(",", machineIds)
                originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_GROUPS} WHERE ${DatabaseHelper.COLUMN_MACHINE_ID} IN ($machineIdsStr)").use { c ->
                    while (c.moveToNext()) copyRowToTable(filteredDb, c, DatabaseHelper.TABLE_GROUPS)
                }
            }
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_FIELDS} WHERE ${DatabaseHelper.COLUMN_ID} IN ($idsStr)").use { c ->
                while (c.moveToNext()) copyRowToTable(filteredDb, c, DatabaseHelper.TABLE_FIELDS)
            }
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MEDIA} WHERE ${DatabaseHelper.COLUMN_FIELD_ID} IN ($idsStr)").use { c ->
                while (c.moveToNext()) copyRowToTable(filteredDb, c, DatabaseHelper.TABLE_MEDIA)
            }
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_FIELD_TEMPLATES}").use { c ->
                while (c.moveToNext()) copyRowToTable(filteredDb, c, DatabaseHelper.TABLE_FIELD_TEMPLATES)
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error creating filtered database", e)
            return false
        } finally {
            filteredDb?.close()
        }
    }

    fun createFilteredDatabaseByMachine(context: Context?, destDbFile: File, machineId: Int) {
        val originalDb = DatabaseHelper.getSupportDatabase(context!!)
        var filteredDb: SQLiteDatabase? = null
        try {
            if (destDbFile.exists()) destDbFile.delete()
            filteredDb = SQLiteDatabase.openDatabase(destDbFile.absolutePath, null, SQLiteDatabase.CREATE_IF_NECESSARY)
            createAllTables(filteredDb)
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MACHINES} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(machineId)).use { mc ->
                if (mc.moveToFirst()) {
                    val gid = mc.getInt(mc.getColumnIndexOrThrow(DatabaseHelper.COLUMN_GROUP_ID))
                    if (gid != 0) {
                        originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MACHINE_GROUPS} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(gid)).use { mgc ->
                            if (mgc.moveToFirst()) copyRowToTable(filteredDb, mgc, DatabaseHelper.TABLE_MACHINE_GROUPS)
                        }
                    }
                    copyRowToTable(filteredDb, mc, DatabaseHelper.TABLE_MACHINES)
                }
            }
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_GROUPS} WHERE ${DatabaseHelper.COLUMN_MACHINE_ID}=?", arrayOf<Any>(machineId)).use { gc ->
                while (gc.moveToNext()) copyRowToTable(filteredDb, gc, DatabaseHelper.TABLE_GROUPS)
            }
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_FIELDS} WHERE ${DatabaseHelper.COLUMN_MACHINE_ID}=?", arrayOf<Any>(machineId)).use { fc ->
                while (fc.moveToNext()) copyRowToTable(filteredDb, fc, DatabaseHelper.TABLE_FIELDS)
            }
            filteredDb.rawQuery("SELECT ${DatabaseHelper.COLUMN_ID} FROM ${DatabaseHelper.TABLE_FIELDS}", null).use { mediaCursor ->
                copyMediaForFields(filteredDb, originalDb, mediaCursor)
            }
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_FIELD_TEMPLATES}").use { c ->
                while (c.moveToNext()) copyRowToTable(filteredDb, c, DatabaseHelper.TABLE_FIELD_TEMPLATES)
            }
        } finally {
            filteredDb?.close()
        }
    }

    fun createFilteredDatabaseByGroup(context: Context?, destDbFile: File, groupId: Int) {
        val originalDb = DatabaseHelper.getSupportDatabase(context!!)
        var filteredDb: SQLiteDatabase? = null
        try {
            if (destDbFile.exists()) destDbFile.delete()
            filteredDb = SQLiteDatabase.openDatabase(destDbFile.absolutePath, null, SQLiteDatabase.CREATE_IF_NECESSARY)
            createAllTables(filteredDb)
            var machineId = -1
            originalDb.query("SELECT ${DatabaseHelper.COLUMN_MACHINE_ID} FROM ${DatabaseHelper.TABLE_GROUPS} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(groupId)).use { gc ->
                if (gc.moveToFirst()) machineId = gc.getInt(0)
            }
            if (machineId == -1) return
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MACHINES} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(machineId)).use { mc ->
                if (mc.moveToFirst()) {
                    val gid = mc.getInt(mc.getColumnIndexOrThrow(DatabaseHelper.COLUMN_GROUP_ID))
                    if (gid != 0) {
                        originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MACHINE_GROUPS} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(gid)).use { mgc ->
                            if (mgc.moveToFirst()) copyRowToTable(filteredDb, mgc, DatabaseHelper.TABLE_MACHINE_GROUPS)
                        }
                    }
                    copyRowToTable(filteredDb, mc, DatabaseHelper.TABLE_MACHINES)
                }
            }
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_GROUPS} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(groupId)).use { gc ->
                if (gc.moveToFirst()) copyRowToTable(filteredDb, gc, DatabaseHelper.TABLE_GROUPS)
            }
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_FIELDS} WHERE ${DatabaseHelper.COLUMN_GROUP_ID}=?", arrayOf<Any>(groupId)).use { fc ->
                while (fc.moveToNext()) copyRowToTable(filteredDb, fc, DatabaseHelper.TABLE_FIELDS)
            }
            filteredDb.rawQuery("SELECT ${DatabaseHelper.COLUMN_ID} FROM ${DatabaseHelper.TABLE_FIELDS}", null).use { mediaCursor ->
                copyMediaForFields(filteredDb, originalDb, mediaCursor)
            }
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_FIELD_TEMPLATES}").use { c ->
                while (c.moveToNext()) copyRowToTable(filteredDb, c, DatabaseHelper.TABLE_FIELD_TEMPLATES)
            }
        } finally {
            filteredDb?.close()
        }
    }

    fun createFilteredDatabaseByField(context: Context?, destDbFile: File, fieldId: Int) {
        val originalDb = DatabaseHelper.getSupportDatabase(context!!)
        var filteredDb: SQLiteDatabase? = null
        try {
            if (destDbFile.exists()) destDbFile.delete()
            filteredDb = SQLiteDatabase.openDatabase(destDbFile.absolutePath, null, SQLiteDatabase.CREATE_IF_NECESSARY)
            createAllTables(filteredDb)
            var machineId = -1
            var groupId = 0
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_FIELDS} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(fieldId)).use { fc ->
                if (fc.moveToFirst()) {
                    machineId = fc.getInt(fc.getColumnIndexOrThrow(DatabaseHelper.COLUMN_MACHINE_ID))
                    groupId = fc.getInt(fc.getColumnIndexOrThrow(DatabaseHelper.COLUMN_GROUP_ID))
                    copyRowToTable(filteredDb, fc, DatabaseHelper.TABLE_FIELDS)
                }
            }
            if (machineId == -1) return
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MACHINES} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(machineId)).use { mc ->
                if (mc.moveToFirst()) {
                    val gid = mc.getInt(mc.getColumnIndexOrThrow(DatabaseHelper.COLUMN_GROUP_ID))
                    if (gid != 0) {
                        originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MACHINE_GROUPS} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(gid)).use { mgc ->
                            if (mgc.moveToFirst()) copyRowToTable(filteredDb, mgc, DatabaseHelper.TABLE_MACHINE_GROUPS)
                        }
                    }
                    copyRowToTable(filteredDb, mc, DatabaseHelper.TABLE_MACHINES)
                }
            }
            if (groupId != 0) {
                originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_GROUPS} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(groupId)).use { gc ->
                    if (gc.moveToFirst()) copyRowToTable(filteredDb, gc, DatabaseHelper.TABLE_GROUPS)
                }
            }
            filteredDb.rawQuery("SELECT ${DatabaseHelper.COLUMN_ID} FROM ${DatabaseHelper.TABLE_FIELDS}", null).use { mediaCursor ->
                copyMediaForFields(filteredDb, originalDb, mediaCursor)
            }
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_FIELD_TEMPLATES}").use { c ->
                while (c.moveToNext()) copyRowToTable(filteredDb, c, DatabaseHelper.TABLE_FIELD_TEMPLATES)
            }
        } finally {
            filteredDb?.close()
        }
    }

    fun createFilteredDatabaseByMachineGroup(context: Context?, destDbFile: File, machineGroupId: Int) {
        val originalDb = DatabaseHelper.getSupportDatabase(context!!)
        var filteredDb: SQLiteDatabase? = null
        try {
            if (destDbFile.exists()) destDbFile.delete()
            filteredDb = SQLiteDatabase.openDatabase(destDbFile.absolutePath, null, SQLiteDatabase.CREATE_IF_NECESSARY)
            createAllTables(filteredDb)
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MACHINE_GROUPS} WHERE ${DatabaseHelper.COLUMN_ID}=?", arrayOf<Any>(machineGroupId)).use { mgc ->
                if (mgc.moveToFirst()) copyRowToTable(filteredDb, mgc, DatabaseHelper.TABLE_MACHINE_GROUPS)
            }
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MACHINES} WHERE ${DatabaseHelper.COLUMN_GROUP_ID}=?", arrayOf<Any>(machineGroupId)).use { mc ->
                while (mc.moveToNext()) copyRowToTable(filteredDb, mc, DatabaseHelper.TABLE_MACHINES)
            }
            copyAllForMachinesInTable(filteredDb, originalDb, DatabaseHelper.TABLE_MACHINES, DatabaseHelper.COLUMN_GROUP_ID, machineGroupId)
            originalDb.query("SELECT * FROM ${DatabaseHelper.TABLE_FIELD_TEMPLATES}").use { c ->
                while (c.moveToNext()) copyRowToTable(filteredDb, c, DatabaseHelper.TABLE_FIELD_TEMPLATES)
            }
        } finally {
            filteredDb?.close()
        }
    }

    fun getUsedMediaPaths(context: Context?, startDate: Long?, endDate: Long?): MutableList<String?> {
        val paths: MutableList<String?> = ArrayList()
        val db = DatabaseHelper.getSupportDatabase(context!!)
        if (!AppDatabase.columnExists(db, DatabaseHelper.TABLE_FIELDS, DatabaseHelper.COLUMN_CREATED_AT)) return paths
        val where = "${DatabaseHelper.COLUMN_CREATED_AT} BETWEEN ? AND ?"
        val args = arrayOf<Any?>(startDate, endDate)
        val fieldIds: MutableList<Int?> = ArrayList()
        db.query("SELECT ${DatabaseHelper.COLUMN_ID} FROM ${DatabaseHelper.TABLE_FIELDS} WHERE $where", args).use { c ->
            while (c.moveToNext()) fieldIds.add(c.getInt(0))
        }
        if (fieldIds.isEmpty()) return paths
        val ids = TextUtils.join(",", fieldIds)
        db.query("SELECT ${DatabaseHelper.COLUMN_PATH} FROM ${DatabaseHelper.TABLE_MEDIA} WHERE ${DatabaseHelper.COLUMN_FIELD_ID} IN ($ids)").use { c ->
            while (c.moveToNext()) {
                val path = c.getString(0)
                if (path != null && path.isNotEmpty()) paths.add(path)
            }
        }
        return paths
    }

    fun getMediaPathsForMachine(context: Context?, machineId: Int): MutableList<String?> {
        val paths: MutableList<String?> = ArrayList()
        val db = DatabaseHelper.getSupportDatabase(context!!)
        val query = "SELECT ${DatabaseHelper.COLUMN_PATH} FROM ${DatabaseHelper.TABLE_MEDIA} WHERE ${DatabaseHelper.COLUMN_FIELD_ID} IN (SELECT ${DatabaseHelper.COLUMN_ID} FROM ${DatabaseHelper.TABLE_FIELDS} WHERE ${DatabaseHelper.COLUMN_MACHINE_ID} = ?)"
        db.query(query, arrayOf<Any>(machineId)).use { c ->
            while (c.moveToNext()) paths.add(c.getString(0))
        }
        return paths
    }

    fun getMediaPathsForGroup(context: Context?, groupId: Int): MutableList<String?> {
        val paths: MutableList<String?> = ArrayList()
        val db = DatabaseHelper.getSupportDatabase(context!!)
        val query = "SELECT ${DatabaseHelper.COLUMN_PATH} FROM ${DatabaseHelper.TABLE_MEDIA} WHERE ${DatabaseHelper.COLUMN_FIELD_ID} IN (SELECT ${DatabaseHelper.COLUMN_ID} FROM ${DatabaseHelper.TABLE_FIELDS} WHERE ${DatabaseHelper.COLUMN_GROUP_ID} = ?)"
        db.query(query, arrayOf<Any>(groupId)).use { c ->
            while (c.moveToNext()) paths.add(c.getString(0))
        }
        return paths
    }

    fun getMediaPathsForField(context: Context?, fieldId: Int): MutableList<String?> {
        val paths: MutableList<String?> = ArrayList()
        val db = DatabaseHelper.getSupportDatabase(context!!)
        db.query("SELECT ${DatabaseHelper.COLUMN_PATH} FROM ${DatabaseHelper.TABLE_MEDIA} WHERE ${DatabaseHelper.COLUMN_FIELD_ID}=?", arrayOf<Any>(fieldId)).use { c ->
            while (c.moveToNext()) paths.add(c.getString(0))
        }
        return paths
    }

    fun getMediaPathsForMachineGroup(context: Context?, machineGroupId: Int): MutableList<String?> {
        val paths: MutableList<String?> = ArrayList()
        val db = DatabaseHelper.getSupportDatabase(context!!)
        val query = "SELECT ${DatabaseHelper.COLUMN_PATH} FROM ${DatabaseHelper.TABLE_MEDIA} WHERE ${DatabaseHelper.COLUMN_FIELD_ID} IN (SELECT ${DatabaseHelper.COLUMN_ID} FROM ${DatabaseHelper.TABLE_FIELDS} WHERE ${DatabaseHelper.COLUMN_MACHINE_ID} IN (SELECT ${DatabaseHelper.COLUMN_ID} FROM ${DatabaseHelper.TABLE_MACHINES} WHERE ${DatabaseHelper.COLUMN_GROUP_ID} = ?))"
        db.query(query, arrayOf<Any>(machineGroupId)).use { c ->
            while (c.moveToNext()) paths.add(c.getString(0))
        }
        return paths
    }

    fun createAllTables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE ${DatabaseHelper.TABLE_MACHINE_GROUPS} (${DatabaseHelper.COLUMN_ID} INTEGER PRIMARY KEY, ${DatabaseHelper.COLUMN_NAME} TEXT, ${DatabaseHelper.COLUMN_SORT_ORDER} INTEGER)")
        db.execSQL("CREATE TABLE ${DatabaseHelper.TABLE_MACHINES} (${DatabaseHelper.COLUMN_ID} INTEGER PRIMARY KEY, ${DatabaseHelper.COLUMN_NAME} TEXT, ${DatabaseHelper.COLUMN_SORT_ORDER} INTEGER, ${DatabaseHelper.COLUMN_GROUP_ID} INTEGER)")
        db.execSQL("CREATE TABLE ${DatabaseHelper.TABLE_GROUPS} (${DatabaseHelper.COLUMN_ID} INTEGER PRIMARY KEY, ${DatabaseHelper.COLUMN_MACHINE_ID} INTEGER, ${DatabaseHelper.COLUMN_NAME} TEXT, ${DatabaseHelper.COLUMN_SORT_ORDER} INTEGER)")
        db.execSQL("CREATE TABLE ${DatabaseHelper.TABLE_FIELDS} (${DatabaseHelper.COLUMN_ID} INTEGER PRIMARY KEY, ${DatabaseHelper.COLUMN_MACHINE_ID} INTEGER, ${DatabaseHelper.COLUMN_TITLE} TEXT, ${DatabaseHelper.COLUMN_TEXT} TEXT, ${DatabaseHelper.COLUMN_CREATED_AT} INTEGER, ${DatabaseHelper.COLUMN_UPDATED_AT} INTEGER, ${DatabaseHelper.COLUMN_SORT_ORDER} INTEGER, ${DatabaseHelper.COLUMN_GROUP_ID} INTEGER, ${DatabaseHelper.COLUMN_IS_READ} INTEGER, ${DatabaseHelper.COLUMN_CUSTOM_VALUES} TEXT)")
        db.execSQL("CREATE TABLE ${DatabaseHelper.TABLE_MEDIA} (${DatabaseHelper.COLUMN_ID} INTEGER PRIMARY KEY, ${DatabaseHelper.COLUMN_FIELD_ID} INTEGER, ${DatabaseHelper.COLUMN_TYPE} TEXT, ${DatabaseHelper.COLUMN_PATH} TEXT)")
        db.execSQL("CREATE TABLE ${DatabaseHelper.TABLE_FIELD_TEMPLATES} (${DatabaseHelper.COLUMN_ID} INTEGER PRIMARY KEY, ${DatabaseHelper.COLUMN_NAME} TEXT, ${DatabaseHelper.COLUMN_TYPE} TEXT, options TEXT, is_required INTEGER, is_auto_fill INTEGER NOT NULL DEFAULT 0, ${DatabaseHelper.COLUMN_SORT_ORDER} INTEGER)")
    }

    fun copyRowToTable(destDb: SQLiteDatabase, cursor: Cursor, tableName: String?) {
        val values = ContentValues()
        for (i in 0 until cursor.columnCount) {
            val colName = cursor.getColumnName(i)
            when (cursor.getType(i)) {
                Cursor.FIELD_TYPE_INTEGER -> values.put(colName, cursor.getLong(i))
                Cursor.FIELD_TYPE_STRING -> values.put(colName, cursor.getString(i))
                Cursor.FIELD_TYPE_FLOAT -> values.put(colName, cursor.getFloat(i))
                Cursor.FIELD_TYPE_BLOB -> values.put(colName, cursor.getBlob(i))
                else -> values.put(colName, cursor.getString(i))
            }
        }
        val id = destDb.insert(tableName, null, values)
        if (id == -1L) Log.w(TAG, "copyRowToTable: insert failed for table=$tableName")
    }

    fun copyMediaForFields(destDb: SQLiteDatabase, sourceDb: SupportSQLiteDatabase, fieldIdsCursor: Cursor?) {
        if (fieldIdsCursor == null) return
        val fieldIds: MutableList<Int?> = ArrayList()
        while (fieldIdsCursor.moveToNext()) fieldIds.add(fieldIdsCursor.getInt(0))
        if (fieldIds.isEmpty()) return
        val ids = TextUtils.join(",", fieldIds)
        try {
            sourceDb.query("SELECT * FROM ${DatabaseHelper.TABLE_MEDIA} WHERE ${DatabaseHelper.COLUMN_FIELD_ID} IN ($ids)").use { mc ->
                while (mc.moveToNext()) copyRowToTable(destDb, mc, DatabaseHelper.TABLE_MEDIA)
            }
        } catch (e: Exception) {
            Log.e(TAG, "copyMediaForFields failed", e)
        }
    }

    fun copyAllForMachinesInTable(destDb: SQLiteDatabase, sourceDb: SupportSQLiteDatabase, machinesTable: String?, filterColumn: String?, filterValue: Int) {
        val machineIds: MutableList<Int?> = ArrayList()
        sourceDb.query("SELECT ${DatabaseHelper.COLUMN_ID} FROM $machinesTable WHERE $filterColumn = ?", arrayOf<Any>(filterValue)).use { c ->
            while (c.moveToNext()) machineIds.add(c.getInt(0))
        }
        if (machineIds.isEmpty()) return
        val ids = TextUtils.join(",", machineIds)
        sourceDb.query("SELECT * FROM ${DatabaseHelper.TABLE_GROUPS} WHERE ${DatabaseHelper.COLUMN_MACHINE_ID} IN ($ids)").use { c ->
            while (c.moveToNext()) copyRowToTable(destDb, c, DatabaseHelper.TABLE_GROUPS)
        }
        sourceDb.query("SELECT * FROM ${DatabaseHelper.TABLE_FIELDS} WHERE ${DatabaseHelper.COLUMN_MACHINE_ID} IN ($ids)").use { c ->
            while (c.moveToNext()) copyRowToTable(destDb, c, DatabaseHelper.TABLE_FIELDS)
        }
        destDb.rawQuery("SELECT ${DatabaseHelper.COLUMN_ID} FROM ${DatabaseHelper.TABLE_FIELDS}", null).use { mediaCursor ->
            copyMediaForFields(destDb, sourceDb, mediaCursor)
        }
    }

    fun tableExistsImport(db: SQLiteDatabase, tableName: String?): Boolean {
        try {
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf<String?>(tableName)).use { cursor ->
                return cursor.count > 0
            }
        } catch (e: Exception) {
            return false
        }
    }

    fun doesColumnExistImport(db: SQLiteDatabase, tableName: String?, columnName: String): Boolean {
        try {
            db.rawQuery("PRAGMA table_info($tableName)", null).use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                if (nameIdx < 0) return false
                while (cursor.moveToNext()) {
                    if (columnName == cursor.getString(nameIdx)) return true
                }
            }
        } catch (e: Exception) {
            return false
        }
        return false
    }
}