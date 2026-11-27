package com.example.appic

import android.app.Application
import android.database.Cursor
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.appic.database.AppDatabase
import com.example.appic.utils.ThemeHelper
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class App : Application() {
    
    private val cleanupExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        // Применяем сохранённую тему (или дефолтную) при старте.
        ThemeHelper.setDarkMode(this, ThemeHelper.getDarkMode(this))
        
        // В Kotlin лямбду можно передавать напрямую (SAM conversion)
        cleanupExecutor.execute { runCleanup() }
    }

    private fun runCleanup() {
        try {
            cleanupStaleCache()
        } catch (e: Exception) {
            Log.w(TAG, "cleanupStaleCache failed", e)
        }
        try {
            cleanupOrphanedMedia()
        } catch (e: Exception) {
            Log.w(TAG, "cleanupOrphanedMedia failed", e)
        }
    }

    private fun cleanupStaleCache() {
        val cacheDir = cacheDir ?: return
        if (!cacheDir.isDirectory) return

        val files = cacheDir.listFiles() ?: return

        val now = System.currentTimeMillis()
        var deletedZips = 0
        var deletedDirs = 0

        for (f in files) {
            try {
                if (f.isFile) {
                    val lm = f.lastModified()
                    val isStale = f.name.endsWith(".zip") && lm > 0 && (now - lm > STALE_FILE_AGE_MS)
                    if (isStale) {
                        if (f.delete()) deletedZips++
                        else Log.w(TAG, "Failed to delete stale temp zip: ${f.name}")
                    }
                } else if (f.isDirectory) {
                    if (f.name.startsWith("export_temp") || f.name == "import_temp") {
                        deleteRecursive(f)
                        deletedDirs++
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Cleanup failed for: ${f.name}", e)
            }
        }

        if (deletedZips > 0 || deletedDirs > 0) {
            Log.i(TAG, "Cache cleanup: zips=$deletedZips dirs=$deletedDirs")
        }
    }

    private fun deleteRecursive(fileOrDir: File) {
        if (fileOrDir.isDirectory) {
            val children = fileOrDir.listFiles()
            if (children != null) {
                for (child in children) deleteRecursive(child)
            }
        }
        if (!fileOrDir.delete()) {
            Log.w(TAG, "Failed to delete: ${fileOrDir.absolutePath}")
        }
    }

    private fun cleanupOrphanedMedia() {
        val mediaDir = getExternalFilesDir("media") ?: File(filesDir, "media")
        if (!mediaDir.isDirectory) return

        val files = mediaDir.listFiles() ?: return
        val referenced = mutableSetOf<String>()

        try {
            val db = AppDatabase.getInstance(this)?.openHelper?.writableDatabase ?: run {
                Log.w(TAG, "cleanupOrphanedMedia: DB instance is null, skip")
                return
            }

            db.query("SELECT path FROM media").use { cursor ->
                val idx = cursor.getColumnIndex("path")
                if (idx >= 0) {
                    while (cursor.moveToNext()) {
                        val path = cursor.getString(idx)
                        if (!path.isNullOrEmpty()) {
                            referenced.add(path)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "cleanupOrphanedMedia: DB unavailable, skip", e)
            return
        }

        // 👇 ЭТОТ КОД БЫЛ ВЫНЕСЕН ЗА ПРЕДЕЛЫ ФУНКЦИИ, ТЕПЕРЬ ОН НА СВОЕМ МЕСТЕ 👇
        val now = System.currentTimeMillis()
        var deleted = 0
        
        for (f in files) {
            if (referenced.contains(f.absolutePath)) continue

            val lm = f.lastModified()
            if (lm > 0 && (now - lm) > STALE_FILE_AGE_MS) {
                if (f.delete()) deleted++
                else Log.w(TAG, "Failed to delete orphan media: ${f.name}")
            }
        }

        if (deleted > 0) {
            Log.i(TAG, "Orphan media cleanup: deleted=$deleted")
        }
    }

    companion object {
        private const val TAG = "App"
        private const val STALE_FILE_AGE_MS = 24L * 60 * 60 * 1000
    }
}