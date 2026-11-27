package com.example.appic.database.repository

import android.content.Context
import android.util.Log
import com.example.appic.database.DatabaseClient
import com.example.appic.database.dao.FieldDao
import com.example.appic.database.dao.MediaDao
import com.example.appic.database.models.Field
import com.example.appic.database.models.Media
import com.example.appic.utils.FileUtils
import com.example.appic.utils.ZipFileUtils
import java.io.File

class FieldRepository(context: Context?) {

    private val appContext: Context = context!!.applicationContext
    private val dbClient: DatabaseClient = DatabaseClient.getInstance(appContext)
    private val fieldDao: FieldDao = dbClient.fieldDao()!!
    private val mediaDao: MediaDao = dbClient.mediaDao()!!

    fun insert(field: Field): Long = fieldDao.insert(field)

    fun update(field: Field) {
        fieldDao.update(field)
    }

    fun getNextOrder(machineId: Int, groupId: Int): Int {
        val maxOrder = if (groupId == 0)
            fieldDao.getMaxOrderForUngrouped(machineId)
        else
            fieldDao.getMaxOrderForGroup(machineId, groupId)
        return (maxOrder ?: -1) + 1
    }

    fun insertWithOrder(field: Field): Long {
        return dbClient.database().runInTransaction<Long?> {
            field.order = getNextOrder(field.machineId, field.groupId)
            fieldDao.insert(field)
        }!!
    }

    fun markAsRead(fieldId: Int) {
        fieldDao.markAsRead(fieldId)
    }

    fun getById(id: Int): Field? = fieldDao.getById(id)

    /** Записи объекта БЕЗ группы (group_id = 0), отсортированные по sort_order. */
    fun getByMachineId(machineId: Int): MutableList<Field?>? = fieldDao.getByMachineId(machineId)

    fun getByGroupId(groupId: Int): MutableList<Field?>? = fieldDao.getByGroupId(groupId)

    /** Перенос записи в другую группу ТОГО ЖЕ объекта (drag & drop). */
    fun moveToGroup(fieldId: Int, groupId: Int) {
        dbClient.database().runInTransaction {
            val existing = fieldDao.getById(fieldId) ?: return@runInTransaction
            val oldGroupId = existing.groupId
            val machineId = existing.machineId
            if (oldGroupId == groupId) return@runInTransaction
            val order = getNextOrder(machineId, groupId)
            fieldDao.moveToGroup(fieldId, groupId, order, System.currentTimeMillis())
            if (oldGroupId == 0) {
                fieldDao.reorderUngrouped(machineId)
            } else {
                fieldDao.reorderFieldsInGroup(oldGroupId)
            }
        }
    }

    /**
     * НОВОЕ: перенос записи в ЛЮБОЙ объект и любую его группу.
     * Медиафайлы не трогаем — они остаются на диске, меняется только владелец в БД.
     * Возвращает false, если запись не найдена или уже находится в этом месте.
     */
    fun moveTo(fieldId: Int, targetMachineId: Int, targetGroupId: Int): Boolean {
        val existing = fieldDao.getById(fieldId) ?: return false
        val oldMachineId = existing.machineId
        val oldGroupId = existing.groupId
        if (oldMachineId == targetMachineId && oldGroupId == targetGroupId) return false
        return try {
            dbClient.database().runInTransaction {
                val order = getNextOrder(targetMachineId, targetGroupId)
                fieldDao.moveToMachineAndGroup(
                    fieldId, targetMachineId, targetGroupId, order, System.currentTimeMillis()
                )
                if (oldGroupId == 0) {
                    fieldDao.reorderUngrouped(oldMachineId)
                } else {
                    fieldDao.reorderFieldsInGroup(oldGroupId)
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "moveTo failed", e)
            false
        }
    }

    /**
     * НОВОЕ: копия записи в ЛЮБОЙ объект и любую его группу.
     * Копируются: заголовок, содержимое, все доп. поля и все медиафайлы.
     * Файлы дублируются физически, чтобы удаление копии не сломало оригинал.
     * Возвращает id новой записи или -1 при ошибке.
     */
    fun copyTo(fieldId: Int, targetMachineId: Int, targetGroupId: Int): Long {
        val source = fieldDao.getById(fieldId) ?: return -1L
        val media = mediaDao.getByFieldId(fieldId)?.filterNotNull() ?: mutableListOf()
        val dir = mediaDir()
        val copiedFiles: MutableList<File> = mutableListOf()
        val prepared: MutableList<Pair<Media, File>> = mutableListOf()
        var committed = false
        try {
            // 1. Физическое копирование файлов (вне транзакции — это долгий IO)
            for (m in media) {
                val path = m.path ?: continue
                val src = File(path)
                if (!src.exists()) continue
                try {
                    val uniqueName = ZipFileUtils.generateUniqueFileName(dir, src.name)
                    val dst = File(dir, uniqueName)
                    ZipFileUtils.copyFile(src, dst)
                    copiedFiles.add(dst)
                    prepared.add(Pair(m, dst))
                } catch (e: Exception) {
                    Log.w(TAG, "copyTo: не удалось скопировать файл $path", e)
                }
            }
            // 2. Запись в БД одной транзакцией
            val now = System.currentTimeMillis()
            val newId = dbClient.database().runInTransaction<Long?> {
                val order = getNextOrder(targetMachineId, targetGroupId)
                val copy = Field(
                    0, targetMachineId, source.title, source.text,
                    now, now, order, targetGroupId, false, source.customValues
                )
                val fid = fieldDao.insert(copy)
                for (p in prepared) {
                    mediaDao.insert(Media(0, fid.toInt(), p.first.type, p.second.absolutePath))
                }
                fid
            } ?: -1L
            committed = newId > 0
            return if (committed) newId else -1L
        } catch (e: Exception) {
            Log.e(TAG, "copyTo failed", e)
            return -1L
        } finally {
            // Откат транзакции — убираем уже скопированные файлы
            if (!committed) {
                for (f in copiedFiles) FileUtils.deleteFile(f.absolutePath)
            }
        }
    }

    fun updateOrder(fieldsInOrder: MutableList<Field>, groupId: Int) {
        dbClient.database().runInTransaction {
            var i = 0
            for (f in fieldsInOrder) {
                if (f.groupId == groupId) {
                    fieldDao.updateOrderSingle(f.id, i)
                    i++
                }
            }
        }
    }

    /**
     * Удаление записи вместе с медиа.
     * Файлы удаляются ПОСЛЕ коммита транзакции.
     */
    fun delete(fieldId: Int) {
        val field = fieldDao.getById(fieldId) ?: return
        val machineId = field.machineId
        val groupId = field.groupId
        val paths = mediaDao.getPathsByFieldId(fieldId)
        dbClient.database().runInTransaction {
            mediaDao.deleteByFieldId(fieldId)
            fieldDao.deleteById(fieldId)
            if (groupId == 0) {
                fieldDao.reorderUngrouped(machineId)
            } else {
                fieldDao.reorderFieldsInGroup(groupId)
            }
        }
        paths?.forEach { p -> FileUtils.deleteFile(p) }
    }

    fun insertMedia(media: Media): Long = mediaDao.insert(media)

    fun getMediaByFieldId(fieldId: Int): MutableList<Media?>? = mediaDao.getByFieldId(fieldId)

    fun deleteMedia(media: Media) {
        if (media.id != 0) {
            mediaDao.deleteById(media.id)
        }
        FileUtils.deleteFile(media.path)
    }

    private fun mediaDir(): File {
        val dir = appContext.getExternalFilesDir("media") ?: File(appContext.filesDir, "media")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    companion object {
        private const val TAG = "FieldRepository"
    }
}