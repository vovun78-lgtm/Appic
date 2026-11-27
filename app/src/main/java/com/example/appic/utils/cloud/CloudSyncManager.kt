package com.example.appic.utils.cloud

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.appic.utils.ExportImportHelper
import com.example.appic.utils.ExportManager
import com.example.appic.utils.FileUtils
import com.example.appic.utils.ImportManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.Volatile

object CloudSyncManager {

    private const val TAG = "CloudSyncManager"
    private const val LATEST = "latest.txt"
    private const val BACKUPS = "backups"
    private const val KEEP_COPIES = 5

    @Volatile
    var lastError: String? = null
        private set

    interface Listener {
        fun onStage(message: String)
        fun onProgress(percent: Int)
    }

    /** Полная синхронизация: забрать чужое → объединить → отправить своё. */
    fun syncNow(context: Context, l: Listener?): Boolean {
        lastError = null
        val client = CloudCredentials.client(context)
        if (client == null) {
            lastError = "Облако не настроено"
            return false
        }
        val folder = CloudCredentials.folder(context)
        var tmp: File? = null
        var zip: File? = null
        try {
            l?.onStage("Подключение к облаку…")
            client.testConnection()
            client.ensureFolder("$folder/$BACKUPS")

            val remoteName = client.downloadText("$folder/$LATEST")?.trim() ?: ""
            if (remoteName.isNotEmpty() && remoteName != CloudCredentials.lastRemoteName(context)) {
                l?.onStage("Загрузка данных из облака…")
                tmp = File(context.cacheDir, "cloud_restore_${System.currentTimeMillis()}.zip")
                client.download("$folder/$BACKUPS/$remoteName", tmp) { p -> l?.onProgress(p) }
                l?.onStage("Объединение данных…")
                ImportManager.performImport(
                    context, Uri.fromFile(tmp), progressAdapter(l),
                    ExportImportHelper.IMPORT_MODE_MERGE
                )
                CloudCredentials.setLastRemoteName(context, remoteName)
            }

            l?.onStage("Создание резервной копии…")
            l?.onProgress(0)
            zip = ExportManager.createFullBackupFile(context)

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val name = "appic_${stamp}_${CloudCredentials.deviceId(context)}.zip"

            l?.onStage("Отправка в облако…")
            client.upload("$folder/$BACKUPS/$name", zip)
            client.uploadText("$folder/$LATEST", name)
            CloudCredentials.setLastRemoteName(context, name)
            CloudCredentials.setLastSync(context, System.currentTimeMillis())

            prune(client, "$folder/$BACKUPS", name)
            l?.onStage("Готово")
            l?.onProgress(100)
            return true
        } catch (e: Exception) {
            Log.e(TAG, "syncNow failed", e)
            lastError = e.message ?: "Неизвестная ошибка"
            return false
        } finally {
            tmp?.let { FileUtils.deleteFile(it.absolutePath) }
            zip?.let { FileUtils.deleteFile(it.absolutePath) }
        }
    }

    /** Восстановление на новом устройстве: только скачать и объединить. */
    fun restore(context: Context, l: Listener?): Boolean {
        lastError = null
        val client = CloudCredentials.client(context)
        if (client == null) {
            lastError = "Облако не настроено"
            return false
        }
        val folder = CloudCredentials.folder(context)
        var tmp: File? = null
        try {
            l?.onStage("Подключение к облаку…")
            client.testConnection()

            var name = client.downloadText("$folder/$LATEST")?.trim() ?: ""
            if (name.isEmpty()) {
                val files = client.list("$folder/$BACKUPS")
                    .filter { it.name.endsWith(".zip") }
                    .sortedByDescending { it.name }
                if (files.isEmpty()) {
                    lastError = "В облаке пока нет резервных копий"
                    return false
                }
                name = files[0].name
            }

            l?.onStage("Скачивание копии…")
            tmp = File(context.cacheDir, "cloud_restore_${System.currentTimeMillis()}.zip")
            client.download("$folder/$BACKUPS/$name", tmp) { p -> l?.onProgress(p) }

            l?.onStage("Восстановление данных…")
            val ok = ImportManager.performImport(
                context, Uri.fromFile(tmp), progressAdapter(l),
                ExportImportHelper.IMPORT_MODE_MERGE
            )
            if (ok) {
                CloudCredentials.setLastRemoteName(context, name)
                CloudCredentials.setLastSync(context, System.currentTimeMillis())
                l?.onProgress(100)
            } else {
                lastError = "Не удалось прочитать архив"
            }
            return ok
        } catch (e: Exception) {
            Log.e(TAG, "restore failed", e)
            lastError = e.message ?: "Неизвестная ошибка"
            return false
        } finally {
            tmp?.let { FileUtils.deleteFile(it.absolutePath) }
        }
    }

    fun test(context: Context): Boolean {
        lastError = null
        val client = CloudCredentials.client(context)
        if (client == null) {
            lastError = "Заполните логин и пароль"
            return false
        }
        return try {
            client.testConnection()
            client.ensureFolder(CloudCredentials.folder(context) + "/" + BACKUPS)
            true
        } catch (e: Exception) {
            Log.w(TAG, "test failed", e)
            lastError = e.message ?: "Нет соединения"
            false
        }
    }

    private fun prune(client: WebDavClient, path: String, keepName: String) {
        try {
            val files = client.list(path)
                .filter { it.name.startsWith("appic_") && it.name.endsWith(".zip") }
                .sortedByDescending { it.name }
            for (i in KEEP_COPIES until files.size) {
                val f = files[i]
                if (f.name == keepName) continue
                client.delete("$path/${f.name}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "prune failed", e)
        }
    }

    private fun progressAdapter(l: Listener?): ImportManager.ImportProgressListener =
        object : ImportManager.ImportProgressListener {
            override fun onProgressUpdate(percent: Int) {
                l?.onProgress(percent)
            }

            override fun onFinished(success: Boolean) {}
        }
}