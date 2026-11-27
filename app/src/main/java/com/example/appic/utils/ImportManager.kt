package com.example.appic.utils

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.appic.database.DatabaseHelper
import com.example.appic.database.models.Machine
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Consumer
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import kotlin.math.min

object ImportManager {

    private const val TAG = "ImportManager"

    private fun safeProgress(listener: ImportProgressListener?, percent: Int) {
        if (listener == null) return
        try {
            listener.onProgressUpdate(percent)
        } catch (e: Exception) {
            Log.w(TAG, "onProgressUpdate callback failed", e)
        }
    }

    private fun safeInsertMedia(db: SupportSQLiteDatabase, values: ContentValues): Long {
        val id = db.insert(DatabaseHelper.TABLE_MEDIA, SQLiteDatabase.CONFLICT_NONE, values)
        if (id == -1L) Log.e(TAG, "safeInsertMedia failed")
        return id
    }

    @Throws(IOException::class)
    private fun requireInsert(db: SupportSQLiteDatabase, table: String, values: ContentValues): Long {
        val id = db.insert(table, SQLiteDatabase.CONFLICT_NONE, values)
        if (id == -1L) {
            Log.e(TAG, "requireInsert failed for table=$table")
            throw IOException("Insert failed: $table")
        }
        return id
    }

    fun performImport(
        context: Context, sourceUri: Uri,
        listener: ImportProgressListener?, mode: Int
    ): Boolean {
        val finished = AtomicBoolean(false)
        val finishCallback = Consumer { success: Boolean? ->
            if (finished.compareAndSet(false, true) && listener != null) {
                try {
                    listener.onFinished(success == true)
                } catch (e: Exception) {
                    Log.w(TAG, "onFinished callback failed", e)
                }
            }
        }

        var importDir: File? = null
        try {
            safeProgress(listener, 0)
            importDir = File(context.cacheDir, "import_temp")
            if (importDir.exists()) ZipFileUtils.deleteFolder(importDir)
            if (!importDir.exists()) importDir.mkdirs()

            val rawIn = context.contentResolver.openInputStream(sourceUri)
            if (rawIn == null) {
                Log.e(TAG, "performImport: openInputStream returned null for $sourceUri")
                finishCallback.accept(false)
                return false
            }

            rawIn.use { input ->
                ZipInputStream(input).use { zis ->
                    var entry: ZipEntry?
                    var extracted = 0
                    while ((zis.nextEntry.also { entry = it }) != null) {
                        val targetFile = File(importDir, entry!!.name)
                        val canonicalPath = targetFile.canonicalPath
                        val importDirPath = importDir.canonicalPath
                        if (!canonicalPath.startsWith(importDirPath + File.separator)
                            && canonicalPath != importDirPath
                        ) {
                            throw SecurityException("Zip entry outside target directory")
                        }
                        if (entry.isDirectory) {
                            targetFile.mkdirs()
                        } else {
                            targetFile.parentFile?.mkdirs()
                            FileOutputStream(targetFile).use { fos ->
                                val buffer = ByteArray(4096)
                                var len: Int
                                while ((zis.read(buffer).also { len = it }) > 0) {
                                    fos.write(buffer, 0, len)
                                }
                            }
                        }
                        zis.closeEntry()
                        extracted++
                        safeProgress(listener, 5 + min(15, extracted))
                    }
                }
            }

            val dbImportFile = File(importDir, "database.db")
            if (!dbImportFile.exists()) {
                finishCallback.accept(false)
                return false
            }

            val mediaImportDir = File(importDir, "media")
            safeProgress(listener, 20)
            val success = importDataSmartMerge(context, dbImportFile, mediaImportDir, listener, mode)
            finishCallback.accept(success)
            return success
        } catch (e: Exception) {
            Log.e(TAG, "Import error", e)
            finishCallback.accept(false)
            return false
        } finally {
            if (importDir != null) ZipFileUtils.deleteFolder(importDir)
        }
    }

    @Throws(IOException::class)
    private fun importDataSmartMerge(
        context: Context, dbImportFile: File, mediaImportDir: File?,
        listener: ImportProgressListener?, mode: Int
    ): Boolean {
        val importDb = SQLiteDatabase.openDatabase(
            dbImportFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY
        )

        if (!DatabaseSnapshotHelper.tableExistsImport(importDb, DatabaseHelper.TABLE_MACHINES)
            || !DatabaseSnapshotHelper.tableExistsImport(importDb, DatabaseHelper.TABLE_FIELDS)
            || !DatabaseSnapshotHelper.tableExistsImport(importDb, DatabaseHelper.TABLE_MEDIA)
        ) {
            importDb.close()
            return false
        }

        val hasCustomValues = DatabaseSnapshotHelper.doesColumnExistImport(
            importDb, DatabaseHelper.TABLE_FIELDS, DatabaseHelper.COLUMN_CUSTOM_VALUES
        )
        val hasTemplates = DatabaseSnapshotHelper.tableExistsImport(importDb, DatabaseHelper.TABLE_FIELD_TEMPLATES)
        val hasMachineGroups = DatabaseSnapshotHelper.tableExistsImport(importDb, DatabaseHelper.TABLE_MACHINE_GROUPS)
        val hasGroups = DatabaseSnapshotHelper.tableExistsImport(importDb, DatabaseHelper.TABLE_GROUPS)
        val hasCreatedAt = DatabaseSnapshotHelper.doesColumnExistImport(
            importDb, DatabaseHelper.TABLE_FIELDS, DatabaseHelper.COLUMN_CREATED_AT
        )
        val hasUpdatedAt = DatabaseSnapshotHelper.doesColumnExistImport(
            importDb, DatabaseHelper.TABLE_FIELDS, DatabaseHelper.COLUMN_UPDATED_AT
        )
        val hasIsRead = DatabaseSnapshotHelper.doesColumnExistImport(
            importDb, DatabaseHelper.TABLE_FIELDS, DatabaseHelper.COLUMN_IS_READ
        )
        val hasFieldSortOrder = DatabaseSnapshotHelper.doesColumnExistImport(
            importDb, DatabaseHelper.TABLE_FIELDS, DatabaseHelper.COLUMN_SORT_ORDER
        )
        val hasFieldGroupIdCol = DatabaseSnapshotHelper.doesColumnExistImport(
            importDb, DatabaseHelper.TABLE_FIELDS, DatabaseHelper.COLUMN_GROUP_ID
        )
        val hasMachineGroupIdCol = DatabaseSnapshotHelper.doesColumnExistImport(
            importDb, DatabaseHelper.TABLE_MACHINES, DatabaseHelper.COLUMN_GROUP_ID
        )

        val db = DatabaseHelper.getSupportDatabase(context)
        val machineGroupIdMap: MutableMap<Int?, Int?> = HashMap()
        val machineIdMap: MutableMap<Int?, Int?> = HashMap()
        val groupIdMap: MutableMap<Int?, Int?> = HashMap()
        val fieldIdMap: MutableMap<Int?, Int?> = HashMap()
        val templateIdMap: MutableMap<Int?, Int?> = HashMap()
        val filesToDeleteAfterCommit: MutableList<String?> = ArrayList()
        val copiedMediaFiles: MutableList<File?> = ArrayList()
        var committed = false

        db.beginTransaction()
        try {
            if (mode == ExportImportHelper.IMPORT_MODE_REPLACE) {
                db.query("SELECT path FROM media").use { c ->
                    while (c.moveToNext()) {
                        val p = c.getString(0)
                        if (p != null) filesToDeleteAfterCommit.add(p)
                    }
                }
                db.execSQL("DELETE FROM " + DatabaseHelper.TABLE_MEDIA)
                db.execSQL("DELETE FROM " + DatabaseHelper.TABLE_FIELDS)
                db.execSQL("DELETE FROM " + DatabaseHelper.TABLE_GROUPS)
                db.execSQL("DELETE FROM " + DatabaseHelper.TABLE_MACHINES)
                db.execSQL("DELETE FROM " + DatabaseHelper.TABLE_MACHINE_GROUPS)
                db.execSQL("DELETE FROM " + DatabaseHelper.TABLE_FIELD_TEMPLATES)
            }

            // 0. Шаблоны
            if (hasTemplates) {
                val hasAutoFill = DatabaseSnapshotHelper.doesColumnExistImport(
                    importDb, DatabaseHelper.TABLE_FIELD_TEMPLATES, "is_auto_fill"
                )
                importDb.query(
                    DatabaseHelper.TABLE_FIELD_TEMPLATES,
                    null, null, null, null, null, null
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val oldId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_ID))
                        val name = cursor.getString(cursor.getColumnIndexOrThrow("name"))
                        val type = cursor.getString(cursor.getColumnIndexOrThrow("type"))
                        val options = cursor.getString(cursor.getColumnIndexOrThrow("options"))
                        val isRequired = cursor.getInt(cursor.getColumnIndexOrThrow("is_required")) == 1
                        val sortOrder = cursor.getInt(cursor.getColumnIndexOrThrow("sort_order"))
                        val isAutoFill = hasAutoFill &&
                                cursor.getInt(cursor.getColumnIndexOrThrow("is_auto_fill")) == 1

                        var existingId: Int? = null
                        db.query(
                            "SELECT ${DatabaseHelper.COLUMN_ID} FROM ${DatabaseHelper.TABLE_FIELD_TEMPLATES}" +
                                    " WHERE name=? AND type=? LIMIT 1",
                            arrayOf<Any?>(name, type)
                        ).use { tc -> if (tc.moveToFirst()) existingId = tc.getInt(0) }

                        val newId: Int = existingId ?: run {
                            val values = ContentValues()
                            values.put("name", name)
                            values.put("type", type)
                            values.put("options", options)
                            values.put("is_required", if (isRequired) 1 else 0)
                            values.put("is_auto_fill", if (isAutoFill) 1 else 0)
                            values.put("sort_order", sortOrder)
                            requireInsert(db, DatabaseHelper.TABLE_FIELD_TEMPLATES, values).toInt()
                        }
                        templateIdMap[oldId] = newId
                    }
                }
            }

            var totalSteps = 0
            if (hasMachineGroups) {
                importDb.query(DatabaseHelper.TABLE_MACHINE_GROUPS, null, null, null, null, null, null)
                    .use { c -> totalSteps += c.count }
            }
            importDb.query(DatabaseHelper.TABLE_MACHINES, null, null, null, null, null, null)
                .use { c -> totalSteps += c.count }
            if (hasGroups) {
                importDb.query(DatabaseHelper.TABLE_GROUPS, null, null, null, null, null, null)
                    .use { c -> totalSteps += c.count }
            }
            importDb.query(DatabaseHelper.TABLE_FIELDS, null, null, null, null, null, null)
                .use { c -> totalSteps += c.count }
            importDb.query(DatabaseHelper.TABLE_MEDIA, null, null, null, null, null, null)
                .use { c -> totalSteps += c.count }
            if (totalSteps == 0) totalSteps = 1
            var stepProgress = 0

            // 1. MachineGroups
            if (hasMachineGroups && DatabaseSnapshotHelper.doesColumnExistImport(
                    importDb, DatabaseHelper.TABLE_MACHINE_GROUPS, DatabaseHelper.COLUMN_NAME
                )
            ) {
                val hasMGSortOrder = DatabaseSnapshotHelper.doesColumnExistImport(
                    importDb, DatabaseHelper.TABLE_MACHINE_GROUPS, DatabaseHelper.COLUMN_SORT_ORDER
                )
                val mgOrderBy = if (hasMGSortOrder) DatabaseHelper.COLUMN_SORT_ORDER + " ASC" else null

                importDb.query(
                    DatabaseHelper.TABLE_MACHINE_GROUPS,
                    null, null, null, null, null, mgOrderBy
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val oldId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_ID))
                        val name = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_NAME))

                        var existingId: Int? = null
                        if (mode == ExportImportHelper.IMPORT_MODE_MERGE) {
                            db.query(
                                "SELECT id FROM ${DatabaseHelper.TABLE_MACHINE_GROUPS} WHERE name=? LIMIT 1",
                                arrayOf<Any?>(name)
                            ).use { ec -> if (ec.moveToFirst()) existingId = ec.getInt(0) }
                        }

                        val newId: Int = existingId ?: run {
                            var maxOrder: Int? = null
                            db.query("SELECT MAX(sort_order) FROM ${DatabaseHelper.TABLE_MACHINE_GROUPS}")
                                .use { mc -> if (mc.moveToFirst() && !mc.isNull(0)) maxOrder = mc.getInt(0) }
                            val values = ContentValues()
                            values.put(DatabaseHelper.COLUMN_NAME, name)
                            values.put(DatabaseHelper.COLUMN_SORT_ORDER, (maxOrder ?: -1) + 1)
                            requireInsert(db, DatabaseHelper.TABLE_MACHINE_GROUPS, values).toInt()
                        }

                        machineGroupIdMap[oldId] = newId
                        stepProgress++
                        safeProgress(listener, min(20 + (stepProgress * 60 / totalSteps), 80))
                    }
                }
            }

            // 2. Machines
            importDb.query(DatabaseHelper.TABLE_MACHINES, null, null, null, null, null, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val oldId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_ID))
                    val name = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_NAME))
                    val oldGroupId = if (hasMachineGroupIdCol)
                        cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_GROUP_ID)) else 0

                    val newGroupId = if (oldGroupId != 0) (machineGroupIdMap[oldGroupId] ?: 0) else 0

                    val existing =
                        if (mode == ExportImportHelper.IMPORT_MODE_MERGE) findMachineByName(db, name) else null

                    val newId: Int = if (existing != null) {
                        val values = ContentValues()
                        values.put(DatabaseHelper.COLUMN_GROUP_ID, newGroupId)
                        db.update(
                            DatabaseHelper.TABLE_MACHINES, SQLiteDatabase.CONFLICT_NONE, values,
                            "id=?", arrayOf<Any?>(existing.id)
                        )
                        existing.id
                    } else {
                        var maxOrder: Int? = null
                        val whereMaxOrder = if (newGroupId == 0)
                            "(group_id = 0 OR group_id IS NULL)" else "group_id = $newGroupId"
                        db.query("SELECT MAX(sort_order) FROM ${DatabaseHelper.TABLE_MACHINES} WHERE $whereMaxOrder")
                            .use { mc -> if (mc.moveToFirst() && !mc.isNull(0)) maxOrder = mc.getInt(0) }
                        val values = ContentValues()
                        values.put(DatabaseHelper.COLUMN_NAME, name)
                        values.put(DatabaseHelper.COLUMN_SORT_ORDER, (maxOrder ?: -1) + 1)
                        values.put(DatabaseHelper.COLUMN_GROUP_ID, newGroupId)
                        requireInsert(db, DatabaseHelper.TABLE_MACHINES, values).toInt()
                    }

                    machineIdMap[oldId] = newId
                    stepProgress++
                    safeProgress(listener, min(20 + (stepProgress * 60 / totalSteps), 80))
                }
            }

            // 3. Groups
            if (hasGroups
                && DatabaseSnapshotHelper.doesColumnExistImport(
                    importDb, DatabaseHelper.TABLE_GROUPS, DatabaseHelper.COLUMN_NAME
                )
                && DatabaseSnapshotHelper.doesColumnExistImport(
                    importDb, DatabaseHelper.TABLE_GROUPS, DatabaseHelper.COLUMN_MACHINE_ID
                )
            ) {
                val hasGroupSortOrder = DatabaseSnapshotHelper.doesColumnExistImport(
                    importDb, DatabaseHelper.TABLE_GROUPS, DatabaseHelper.COLUMN_SORT_ORDER
                )
                val groupOrderBy = if (hasGroupSortOrder)
                    DatabaseHelper.COLUMN_MACHINE_ID + " ASC, " + DatabaseHelper.COLUMN_SORT_ORDER + " ASC"
                else DatabaseHelper.COLUMN_MACHINE_ID + " ASC"

                importDb.query(
                    DatabaseHelper.TABLE_GROUPS,
                    null, null, null, null, null, groupOrderBy
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val oldId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_ID))
                        val oldMachineId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_MACHINE_ID))
                        val name = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_NAME))

                        val newMachineId = machineIdMap[oldMachineId]
                        if (newMachineId == null) {
                            stepProgress++
                            continue
                        }

                        var existingId: Int? = null
                        if (mode == ExportImportHelper.IMPORT_MODE_MERGE) {
                            db.query(
                                "SELECT id FROM ${DatabaseHelper.TABLE_GROUPS} WHERE machine_id=? AND name=? LIMIT 1",
                                arrayOf<Any?>(newMachineId, name)
                            ).use { ec -> if (ec.moveToFirst()) existingId = ec.getInt(0) }
                        }

                        val newId: Int = existingId ?: run {
                            var maxOrder: Int? = null
                            db.query(
                                "SELECT MAX(sort_order) FROM ${DatabaseHelper.TABLE_GROUPS} WHERE machine_id=?",
                                arrayOf<Any?>(newMachineId)
                            ).use { mc -> if (mc.moveToFirst() && !mc.isNull(0)) maxOrder = mc.getInt(0) }
                            val values = ContentValues()
                            values.put(DatabaseHelper.COLUMN_MACHINE_ID, newMachineId)
                            values.put(DatabaseHelper.COLUMN_NAME, name)
                            values.put(DatabaseHelper.COLUMN_SORT_ORDER, (maxOrder ?: -1) + 1)
                            requireInsert(db, DatabaseHelper.TABLE_GROUPS, values).toInt()
                        }

                        groupIdMap[oldId] = newId
                        stepProgress++
                        safeProgress(listener, min(20 + (stepProgress * 60 / totalSteps), 80))
                    }
                }
            }

            // 4. Fields
            val fieldOrderBy: String? = when {
                hasFieldGroupIdCol && hasFieldSortOrder ->
                    DatabaseHelper.COLUMN_GROUP_ID + " ASC, " + DatabaseHelper.COLUMN_SORT_ORDER + " ASC"
                hasFieldSortOrder -> DatabaseHelper.COLUMN_SORT_ORDER + " ASC"
                else -> null
            }
            val canMatchByCreatedAt = hasCreatedAt && hasUpdatedAt

            importDb.query(
                DatabaseHelper.TABLE_FIELDS,
                null, null, null, null, null, fieldOrderBy
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val oldId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_ID))
                    val oldMachineId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_MACHINE_ID))
                    val title = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_TITLE))
                    val text = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_TEXT))
                    var customVals = if (hasCustomValues)
                        cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_CUSTOM_VALUES)) else null
                    val oldGroupId = if (hasFieldGroupIdCol)
                        cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_GROUP_ID)) else 0
                    val createdAt = if (hasCreatedAt)
                        cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_CREATED_AT))
                    else System.currentTimeMillis()
                    val updatedAt = if (hasUpdatedAt)
                        cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_UPDATED_AT))
                    else createdAt
                    val isRead = hasIsRead &&
                            cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_IS_READ)) != 0

                    val newMachineId = machineIdMap[oldMachineId]
                    if (newMachineId == null) {
                        stepProgress++
                        continue
                    }
                    val newGroupId = if (oldGroupId != 0) (groupIdMap[oldGroupId] ?: 0) else 0

                    if (hasTemplates && hasCustomValues
                        && !customVals.isNullOrEmpty() && customVals != "{}"
                    ) {
                        customVals = remapCustomValues(customVals, templateIdMap)
                    }

                    val existingFieldId: Int? =
                        if (canMatchByCreatedAt && createdAt > 0)
                            findFieldIdByMachineAndCreatedAt(db, newMachineId, createdAt)
                        else null

                    if (existingFieldId != null) {
                        val existingUpdatedAt = getFieldUpdatedAt(db, existingFieldId)
                        if (updatedAt > existingUpdatedAt) {
                            val values = ContentValues()
                            values.put(DatabaseHelper.COLUMN_TITLE, title)
                            values.put(DatabaseHelper.COLUMN_TEXT, text)
                            values.put(DatabaseHelper.COLUMN_CUSTOM_VALUES, customVals)
                            values.put(DatabaseHelper.COLUMN_UPDATED_AT, updatedAt)
                            values.put(DatabaseHelper.COLUMN_GROUP_ID, newGroupId)
                            values.put(DatabaseHelper.COLUMN_IS_READ, 0)
                            db.update(
                                DatabaseHelper.TABLE_FIELDS, SQLiteDatabase.CONFLICT_NONE,
                                values, "id = ?", arrayOf<Any?>(existingFieldId)
                            )
                            deleteMediaForFieldWithinDb(db, existingFieldId, filesToDeleteAfterCommit)
                            fieldIdMap[oldId] = existingFieldId
                        }
                        stepProgress++
                        safeProgress(listener, min(20 + (stepProgress * 60 / totalSteps), 80))
                        continue
                    }

                    var maxOrder: Int? = null
                    val whereMaxOrder: String
                    val args: Array<Any?>
                    if (newGroupId == 0) {
                        whereMaxOrder = "machine_id = ? AND (group_id = 0 OR group_id IS NULL)"
                        args = arrayOf<Any?>(newMachineId)
                    } else {
                        whereMaxOrder = "machine_id = ? AND group_id = ?"
                        args = arrayOf<Any?>(newMachineId, newGroupId)
                    }
                    db.query(
                        "SELECT MAX(sort_order) FROM ${DatabaseHelper.TABLE_FIELDS} WHERE $whereMaxOrder", args
                    ).use { mc -> if (mc.moveToFirst() && !mc.isNull(0)) maxOrder = mc.getInt(0) }

                    val values = ContentValues()
                    values.put(DatabaseHelper.COLUMN_MACHINE_ID, newMachineId)
                    values.put(DatabaseHelper.COLUMN_TITLE, title)
                    values.put(DatabaseHelper.COLUMN_TEXT, text)
                    values.put(DatabaseHelper.COLUMN_CUSTOM_VALUES, customVals)
                    values.put(DatabaseHelper.COLUMN_CREATED_AT, createdAt)
                    values.put(DatabaseHelper.COLUMN_UPDATED_AT, updatedAt)
                    values.put(DatabaseHelper.COLUMN_SORT_ORDER, (maxOrder ?: -1) + 1)
                    values.put(DatabaseHelper.COLUMN_GROUP_ID, newGroupId)
                    values.put(DatabaseHelper.COLUMN_IS_READ, if (isRead) 1 else 0)
                    val newId = requireInsert(db, DatabaseHelper.TABLE_FIELDS, values)
                    fieldIdMap[oldId] = newId.toInt()

                    stepProgress++
                    safeProgress(listener, min(20 + (stepProgress * 60 / totalSteps), 80))
                }
            }

            // 5. Media
            var destDir = context.getExternalFilesDir("media")
            if (destDir == null) destDir = File(context.filesDir, "media")
            if (!destDir.exists()) destDir.mkdirs()

            importDb.query(DatabaseHelper.TABLE_MEDIA, null, null, null, null, null, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val oldFieldId = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_FIELD_ID))
                    val type = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_TYPE))
                    val oldPath = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_PATH))

                    val newFieldId = fieldIdMap[oldFieldId]
                    if (newFieldId == null) {
                        stepProgress++
                        continue
                    }
                    val sourceFile = ZipFileUtils.findFileByName(mediaImportDir, File(oldPath).name)
                    if (sourceFile == null || !sourceFile.exists()) {
                        stepProgress++
                        continue
                    }

                    val uniqueFileName = ZipFileUtils.generateUniqueFileName(destDir, sourceFile.name)
                    val destFile = File(destDir, uniqueFileName)
                    ZipFileUtils.copyFile(sourceFile, destFile)
                    copiedMediaFiles.add(destFile)

                    val values = ContentValues()
                    values.put(DatabaseHelper.COLUMN_FIELD_ID, newFieldId)
                    values.put(DatabaseHelper.COLUMN_TYPE, type)
                    values.put(DatabaseHelper.COLUMN_PATH, destFile.absolutePath)
                    safeInsertMedia(db, values)

                    stepProgress++
                    safeProgress(listener, min(20 + (stepProgress * 60 / totalSteps), 80))
                }
            }

            db.setTransactionSuccessful()
            committed = true
        } catch (e: Exception) {
            Log.e(TAG, "importDataSmartMerge failed", e)
            return false
        } finally {
            db.endTransaction()
            importDb.close()
            if (!committed) {
                for (f in copiedMediaFiles) {
                    if (f != null && f.exists() && !f.delete()) {
                        Log.w(TAG, "Failed to delete copied media: ${f.absolutePath}")
                    }
                }
            }
        }

        if (committed) {
            for (p in filesToDeleteAfterCommit) FileUtils.deleteFile(p)
        }
        safeProgress(listener, 100)
        return committed
    }

    private fun findFieldIdByMachineAndCreatedAt(
        db: SupportSQLiteDatabase, machineId: Int, createdAt: Long
    ): Int? {
        try {
            db.query(
                "SELECT id FROM ${DatabaseHelper.TABLE_FIELDS} WHERE machine_id = ? AND created_at = ? LIMIT 1",
                arrayOf<Any?>(machineId, createdAt)
            ).use { c -> if (c.moveToFirst()) return c.getInt(0) }
        } catch (e: Exception) {
            Log.w(TAG, "findFieldIdByMachineAndCreatedAt failed", e)
        }
        return null
    }

    private fun getFieldUpdatedAt(db: SupportSQLiteDatabase, fieldId: Int): Long {
        try {
            db.query(
                "SELECT updated_at FROM ${DatabaseHelper.TABLE_FIELDS} WHERE id = ? LIMIT 1",
                arrayOf<Any?>(fieldId)
            ).use { c -> if (c.moveToFirst() && !c.isNull(0)) return c.getLong(0) }
        } catch (e: Exception) {
            Log.w(TAG, "getFieldUpdatedAt failed", e)
        }
        return 0L
    }

    private fun deleteMediaForFieldWithinDb(
        db: SupportSQLiteDatabase, fieldId: Int,
        filesToDeleteAfterCommit: MutableList<String?>
    ) {
        try {
            db.query(
                "SELECT path FROM ${DatabaseHelper.TABLE_MEDIA} WHERE field_id = ?",
                arrayOf<Any?>(fieldId)
            ).use { c ->
                while (c.moveToNext()) {
                    val p = c.getString(0)
                    if (!p.isNullOrEmpty()) filesToDeleteAfterCommit.add(p)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "deleteMediaForFieldWithinDb: collect paths failed", e)
        }
        db.execSQL(
            "DELETE FROM ${DatabaseHelper.TABLE_MEDIA} WHERE field_id = ?",
            arrayOf<Any?>(fieldId)
        )
    }

    private fun remapCustomValues(json: String?, templateIdMap: MutableMap<Int?, Int?>): String? {
        if (json.isNullOrEmpty()) return json
        try {
            val mapType = object : TypeToken<MutableMap<String?, String?>?>() {}.type
            val values = Gson().fromJson<MutableMap<String?, String?>?>(json, mapType)
            if (values.isNullOrEmpty()) return json

            val remapped: MutableMap<String?, String?> = HashMap(values.size)
            for ((key, value) in values) {
                val oldId = key?.toIntOrNull()
                if (oldId == null) {
                    remapped[key] = value
                    continue
                }
                val newId = templateIdMap[oldId]
                if (newId != null) remapped[newId.toString()] = value
            }
            return Gson().toJson(remapped)
        } catch (e: Exception) {
            Log.w(TAG, "remapCustomValues failed, keep original", e)
            return json
        }
    }

    private fun findMachineByName(db: SupportSQLiteDatabase, name: String?): Machine? {
        db.query(
            "SELECT id, name, sort_order, group_id FROM machines WHERE name=?",
            arrayOf<Any?>(name)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return Machine(
                    cursor.getInt(0), cursor.getString(1),
                    cursor.getInt(2), cursor.getInt(3)
                )
            }
        }
        return null
    }

    interface ImportProgressListener {
        fun onProgressUpdate(percent: Int)
        fun onFinished(success: Boolean)
    }
}