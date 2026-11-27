package com.example.appic.utils

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.example.appic.database.DatabaseHelper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipOutputStream

object ExportManager {
    private const val TAG = "ExportManager"
    private val TEMP_SHARE_FILES: MutableMap<String?, File?> = ConcurrentHashMap<String?, File?>()

    fun performExport(context: Context, destUri: Uri): Boolean {
        var exportDir: File? = null
        try {
            exportDir = File(context.cacheDir, "export_temp")
            if (!exportDir.exists()) exportDir.mkdirs()
            val dbCopy = File(exportDir, "database.db")
            DatabaseSnapshotHelper.createCleanDatabaseCopy(context, dbCopy)
            val usedMediaPaths: MutableList<String> = ArrayList()
            try {
                val db = DatabaseHelper.getSupportDatabase(context)
                db.query("SELECT path FROM media").use { c ->
                    while (c.moveToNext()) {
                        val p = c.getString(0)
                        if (p != null && p.isNotEmpty()) usedMediaPaths.add(p)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "performExport: failed to collect media paths", e)
            }
            val mediaCopyDir = File(exportDir, "media")
            if (!mediaCopyDir.exists()) mediaCopyDir.mkdirs()
            for (srcPath in usedMediaPaths) {
                val srcFile = File(srcPath)
                if (srcFile.exists()) {
                    val relativePath = ZipFileUtils.getRelativePathFromMediaDir(context, srcFile)
                    val destFile = File(mediaCopyDir, relativePath)
                    destFile.parentFile?.mkdirs()
                    ZipFileUtils.copyFile(srcFile, destFile)
                }
            }
            context.contentResolver.openOutputStream(destUri).use { out ->
                ZipOutputStream(out).use { zos ->
                    ZipFileUtils.zipFolder(exportDir, "", zos)
                }
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Export error", e)
            return false
        } finally {
            if (exportDir != null) ZipFileUtils.deleteFolder(exportDir)
        }
    }

    /** Полный снимок БД + медиа в виде файла (для облака). */
    @Throws(IOException::class)
    fun createFullBackupFile(context: Context): File {
        val workDir = File(context.cacheDir, "cloud_export_${System.currentTimeMillis()}")
        if (!workDir.exists()) workDir.mkdirs()
        try {
            val dbCopy = File(workDir, "database.db")
            DatabaseSnapshotHelper.createCleanDatabaseCopy(context, dbCopy)

            val paths: MutableList<String> = ArrayList()
            try {
                val db = DatabaseHelper.getSupportDatabase(context)
                db.query("SELECT path FROM media").use { c ->
                    while (c.moveToNext()) {
                        val p = c.getString(0)
                        if (!p.isNullOrEmpty()) paths.add(p)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "createFullBackupFile: не удалось собрать пути медиа", e)
            }

            val mediaCopyDir = File(workDir, "media")
            if (!mediaCopyDir.exists()) mediaCopyDir.mkdirs()
            for (srcPath in paths) {
                val srcFile = File(srcPath)
                if (srcFile.exists()) {
                    val rel = ZipFileUtils.getRelativePathFromMediaDir(context, srcFile)
                    val dst = File(mediaCopyDir, rel)
                    dst.parentFile?.mkdirs()
                    ZipFileUtils.copyFile(srcFile, dst)
                }
            }

            val zip = File(context.cacheDir, "cloud_backup_${System.currentTimeMillis()}.zip")
            if (zip.exists()) zip.delete()
            FileOutputStream(zip).use { fos ->
                ZipOutputStream(fos).use { zos ->
                    ZipFileUtils.zipFolder(workDir, "", zos)
                }
            }
            return zip
        } finally {
            ZipFileUtils.deleteFolder(workDir)
        }
    }



    fun performExportFiltered(context: Context, destUri: Uri, startDate: Long?, endDate: Long?): Boolean {
        var exportDir: File? = null
        try {
            exportDir = File(context.cacheDir, "export_temp_filtered")
            if (!exportDir.exists()) exportDir.mkdirs()
            val tempDbFile = File(exportDir, "database.db")
            val ok = DatabaseSnapshotHelper.createFilteredDatabase(context, tempDbFile, startDate, endDate)
            if (!ok || !tempDbFile.exists() || tempDbFile.length() == 0L) {
                Log.e(TAG, "Filtered database not created")
                return false
            }
            val usedMediaPaths = DatabaseSnapshotHelper.getUsedMediaPaths(context, startDate, endDate)
            val mediaCopyDir = File(exportDir, "media")
            if (!mediaCopyDir.exists()) mediaCopyDir.mkdirs()
            for (srcPath in usedMediaPaths) {
                val srcFile = File(srcPath)
                if (srcFile.exists()) {
                    val relativePath = ZipFileUtils.getRelativePathFromMediaDir(context, srcFile)
                    val destFile = File(mediaCopyDir, relativePath)
                    destFile.parentFile?.mkdirs()
                    ZipFileUtils.copyFile(srcFile, destFile)
                }
            }
            context.contentResolver.openOutputStream(destUri).use { out ->
                ZipOutputStream(out).use { zos ->
                    ZipFileUtils.zipFolder(exportDir, "", zos)
                }
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Filtered export error", e)
            return false
        } finally {
            if (exportDir != null) ZipFileUtils.deleteFolder(exportDir)
        }
    }

    fun performExportMachineToUri(context: Context, destUri: Uri, machineId: Int): Boolean {
        var exportDir: File? = null
        try {
            exportDir = File(context.cacheDir, "export_temp_machine_${System.currentTimeMillis()}")
            if (!exportDir.exists()) exportDir.mkdirs()
            val tempDbFile = File(exportDir, "database.db")
            DatabaseSnapshotHelper.createFilteredDatabaseByMachine(context, tempDbFile, machineId)
            val mediaPaths = DatabaseSnapshotHelper.getMediaPathsForMachine(context, machineId)
            val mediaCopyDir = File(exportDir, "media")
            if (!mediaCopyDir.exists()) mediaCopyDir.mkdirs()
            for (srcPath in mediaPaths) {
                val srcFile = File(srcPath)
                if (srcFile.exists()) {
                    val relativePath = ZipFileUtils.getRelativePathFromMediaDir(context, srcFile)
                    val destFile = File(mediaCopyDir, relativePath)
                    destFile.parentFile?.mkdirs()
                    ZipFileUtils.copyFile(srcFile, destFile)
                }
            }
            context.contentResolver.openOutputStream(destUri).use { out ->
                ZipOutputStream(out).use { zos ->
                    ZipFileUtils.zipFolder(exportDir, "", zos)
                }
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Export machine error", e)
            return false
        } finally {
            if (exportDir != null) ZipFileUtils.deleteFolder(exportDir)
        }
    }

    fun performExportMachineGroupToUri(context: Context, destUri: Uri, machineGroupId: Int): Boolean {
        var exportDir: File? = null
        try {
            exportDir = File(context.cacheDir, "export_temp_machine_group_${System.currentTimeMillis()}")
            if (!exportDir.exists()) exportDir.mkdirs()
            val tempDbFile = File(exportDir, "database.db")
            DatabaseSnapshotHelper.createFilteredDatabaseByMachineGroup(context, tempDbFile, machineGroupId)
            val mediaPaths = DatabaseSnapshotHelper.getMediaPathsForMachineGroup(context, machineGroupId)
            val mediaCopyDir = File(exportDir, "media")
            if (!mediaCopyDir.exists()) mediaCopyDir.mkdirs()
            for (srcPath in mediaPaths) {
                val srcFile = File(srcPath)
                if (srcFile.exists()) {
                    val relativePath = ZipFileUtils.getRelativePathFromMediaDir(context, srcFile)
                    val destFile = File(mediaCopyDir, relativePath)
                    destFile.parentFile?.mkdirs()
                    ZipFileUtils.copyFile(srcFile, destFile)
                }
            }
            context.contentResolver.openOutputStream(destUri).use { out ->
                ZipOutputStream(out).use { zos ->
                    ZipFileUtils.zipFolder(exportDir, "", zos)
                }
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Export machine group error", e)
            return false
        } finally {
            if (exportDir != null) ZipFileUtils.deleteFolder(exportDir)
        }
    }

    fun performExportGroupToUri(context: Context, destUri: Uri, groupId: Int): Boolean {
        var exportDir: File? = null
        try {
            exportDir = File(context.cacheDir, "export_temp_group_${System.currentTimeMillis()}")
            if (!exportDir.exists()) exportDir.mkdirs()
            val tempDbFile = File(exportDir, "database.db")
            DatabaseSnapshotHelper.createFilteredDatabaseByGroup(context, tempDbFile, groupId)
            val mediaPaths = DatabaseSnapshotHelper.getMediaPathsForGroup(context, groupId)
            val mediaCopyDir = File(exportDir, "media")
            if (!mediaCopyDir.exists()) mediaCopyDir.mkdirs()
            for (srcPath in mediaPaths) {
                val srcFile = File(srcPath)
                if (srcFile.exists()) {
                    val relativePath = ZipFileUtils.getRelativePathFromMediaDir(context, srcFile)
                    val destFile = File(mediaCopyDir, relativePath)
                    destFile.parentFile?.mkdirs()
                    ZipFileUtils.copyFile(srcFile, destFile)
                }
            }
            context.contentResolver.openOutputStream(destUri).use { out ->
                ZipOutputStream(out).use { zos ->
                    ZipFileUtils.zipFolder(exportDir, "", zos)
                }
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Export group error", e)
            return false
        } finally {
            if (exportDir != null) ZipFileUtils.deleteFolder(exportDir)
        }
    }

    fun performExportFieldToUri(context: Context, destUri: Uri, fieldId: Int): Boolean {
        var exportDir: File? = null
        try {
            exportDir = File(context.cacheDir, "export_temp_field_${System.currentTimeMillis()}")
            if (!exportDir.exists()) exportDir.mkdirs()
            val tempDbFile = File(exportDir, "database.db")
            DatabaseSnapshotHelper.createFilteredDatabaseByField(context, tempDbFile, fieldId)
            val mediaPaths = DatabaseSnapshotHelper.getMediaPathsForField(context, fieldId)
            val mediaCopyDir = File(exportDir, "media")
            if (!mediaCopyDir.exists()) mediaCopyDir.mkdirs()
            for (srcPath in mediaPaths) {
                val srcFile = File(srcPath)
                if (srcFile.exists()) {
                    val relativePath = ZipFileUtils.getRelativePathFromMediaDir(context, srcFile)
                    val destFile = File(mediaCopyDir, relativePath)
                    destFile.parentFile?.mkdirs()
                    ZipFileUtils.copyFile(srcFile, destFile)
                }
            }
            context.contentResolver.openOutputStream(destUri).use { out ->
                ZipOutputStream(out).use { zos ->
                    ZipFileUtils.zipFolder(exportDir, "", zos)
                }
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Export field error", e)
            return false
        } finally {
            if (exportDir != null) ZipFileUtils.deleteFolder(exportDir)
        }
    }

    @Throws(IOException::class)
    fun exportToTempFileWithName(context: Context, startDate: Long?, endDate: Long?, fileName: String): Uri {
        var safeFileName = fileName.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        if (safeFileName.trim().isEmpty() || safeFileName == ".." || safeFileName == ".") {
            safeFileName = "App_Backup_${System.currentTimeMillis()}.zip"
        }
        val tempZip = File(context.cacheDir, safeFileName)
        if (tempZip.exists()) tempZip.delete()
        val exportDir = File(context.cacheDir, "export_temp_share_${System.currentTimeMillis()}")
        if (!exportDir.exists()) exportDir.mkdirs()
        try {
            val tempDbFile = File(exportDir, "database.db")
            val ok = DatabaseSnapshotHelper.createFilteredDatabase(context, tempDbFile, startDate, endDate)
            if (!ok) throw IOException("Cannot create filtered database")
            val usedMediaPaths = DatabaseSnapshotHelper.getUsedMediaPaths(context, startDate, endDate)
            val mediaCopyDir = File(exportDir, "media")
            if (!mediaCopyDir.exists()) mediaCopyDir.mkdirs()
            for (srcPath in usedMediaPaths) {
                val srcFile = File(srcPath)
                if (srcFile.exists()) {
                    val relativePath = ZipFileUtils.getRelativePathFromMediaDir(context, srcFile)
                    val destFile = File(mediaCopyDir, relativePath)
                    destFile.parentFile?.mkdirs()
                    ZipFileUtils.copyFile(srcFile, destFile)
                }
            }
            FileOutputStream(tempZip).use { fos ->
                ZipOutputStream(fos).use { zos ->
                    ZipFileUtils.zipFolder(exportDir, "", zos)
                }
            }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", tempZip)
            TEMP_SHARE_FILES[uri.toString()] = tempZip
            return uri
        } finally {
            ZipFileUtils.deleteFolder(exportDir)
        }
    }

    @Throws(IOException::class)
    fun exportMachineToTempFile(context: Context, machineId: Int, machineName: String?): Uri {
        return exportEntityToTempFile(context, "Machine_", machineName, "export_temp_machine_",
            DbBuilder { tempDb -> DatabaseSnapshotHelper.createFilteredDatabaseByMachine(context, tempDb, machineId) },
            MediaPathsSupplier { DatabaseSnapshotHelper.getMediaPathsForMachine(context, machineId) }, context)
    }

    @Throws(IOException::class)
    fun exportMachineGroupToTempFile(context: Context, machineGroupId: Int, groupName: String?): Uri {
        return exportEntityToTempFile(context, "MachineGroup_", groupName, "export_temp_machine_group_",
            DbBuilder { tempDb -> DatabaseSnapshotHelper.createFilteredDatabaseByMachineGroup(context, tempDb, machineGroupId) },
            MediaPathsSupplier { DatabaseSnapshotHelper.getMediaPathsForMachineGroup(context, machineGroupId) }, context)
    }

    @Throws(IOException::class)
    fun exportGroupToTempFile(context: Context, groupId: Int, groupName: String?): Uri {
        return exportEntityToTempFile(context, "Group_", groupName, "export_temp_group_",
            DbBuilder { tempDb -> DatabaseSnapshotHelper.createFilteredDatabaseByGroup(context, tempDb, groupId) },
            MediaPathsSupplier { DatabaseSnapshotHelper.getMediaPathsForGroup(context, groupId) }, context)
    }

    @Throws(IOException::class)
    fun exportFieldToTempFile(context: Context, fieldId: Int, fieldTitle: String?): Uri {
        return exportEntityToTempFile(context, "Field_", fieldTitle, "export_temp_field_",
            DbBuilder { tempDb -> DatabaseSnapshotHelper.createFilteredDatabaseByField(context, tempDb, fieldId) },
            MediaPathsSupplier { DatabaseSnapshotHelper.getMediaPathsForField(context, fieldId) }, context)
    }

    @Throws(IOException::class)
    private fun exportEntityToTempFile(
        context: Context, prefix: String?, name: String?, dirPrefix: String?,
        builder: DbBuilder, mediaSupplier: MediaPathsSupplier, ctx: Context?
    ): Uri {
        val safeFileName = "${prefix}${ZipFileUtils.sanitizeFileName(name)}_${System.currentTimeMillis()}.zip"
        val tempZip = File(context.cacheDir, safeFileName)
        if (tempZip.exists()) tempZip.delete()
        val exportDir = File(context.cacheDir, dirPrefix + System.currentTimeMillis())
        if (!exportDir.exists()) exportDir.mkdirs()
        try {
            val tempDbFile = File(exportDir, "database.db")
            builder.build(tempDbFile)
            val mediaPaths = mediaSupplier.get()
            val mediaCopyDir = File(exportDir, "media")
            if (!mediaCopyDir.exists()) mediaCopyDir.mkdirs()
            for (srcPath in mediaPaths) {
                val srcFile = File(srcPath)
                if (srcFile.exists()) {
                    val relativePath = ZipFileUtils.getRelativePathFromMediaDir(context, srcFile)
                    val destFile = File(mediaCopyDir, relativePath)
                    destFile.parentFile?.mkdirs()
                    ZipFileUtils.copyFile(srcFile, destFile)
                }
            }
            FileOutputStream(tempZip).use { fos ->
                ZipOutputStream(fos).use { zos ->
                    ZipFileUtils.zipFolder(exportDir, "", zos)
                }
            }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", tempZip)
            TEMP_SHARE_FILES[uri.toString()] = tempZip
            return uri
        } finally {
            ZipFileUtils.deleteFolder(exportDir)
        }
    }

    fun cleanupTempShareFile(uri: Uri?) {
        if (uri == null) return
        val f = TEMP_SHARE_FILES.remove(uri.toString())
        if (f != null && f.exists()) {
            val deleted = f.delete()
            if (!deleted) Log.w(TAG, "Failed to delete temp share file: ${f.absolutePath}")
        }
    }

    private fun interface DbBuilder {
        @Throws(IOException::class)
        fun build(tempDb: File)
    }

    // ✅ ИСПРАВЛЕНИЕ: MutableList<String?> вместо MutableList<String>
    private fun interface MediaPathsSupplier {
        fun get(): MutableList<String?>
    }
}