package com.example.appic.viewmodels

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.appic.database.DatabaseClient
import com.example.appic.database.models.Field
import com.example.appic.database.models.Media
import com.example.appic.database.repository.FieldRepository
import com.example.appic.utils.Event
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class AddEditFieldViewModel(app: Application) : AndroidViewModel(app) {
    private val repo: FieldRepository
    private val dbClient: DatabaseClient
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val state = MutableLiveData<SaveState?>(SaveState.idle())
    private val errorEvent = MutableLiveData<Event<String?>?>()

    init {
        this.repo = FieldRepository(app)
        this.dbClient = DatabaseClient.getInstance(app)!!
    }

    fun getState(): LiveData<SaveState?> = state
    fun getErrorEvent(): LiveData<Event<String?>?> = errorEvent

    fun save(
        existingFieldId: Int, machineId: Int, groupId: Int,
        title: String?, text: String?, customValuesJson: String?, media: MutableList<Media?>
    ) {
        val cur = state.value
        if (cur != null && cur.inProgress) return
        state.value = SaveState.running()
        // ✅ ИСПРАВЛЕНИЕ: ArrayList<Media> вместо ArrayList<Media?>
        val mediaSnapshot: MutableList<Media> = media.filterNotNull().toMutableList()
        try {
            executor.execute {
                try {
                    val savedFieldId = intArrayOf(existingFieldId)
                    val newIdsByIndex: MutableMap<Int?, Int?> = HashMap()
                    dbClient.database().runInTransaction {
                        if (existingFieldId == -1) {
                            val now = System.currentTimeMillis()
                            val order = repo.getNextOrder(machineId, groupId)
                            val f = Field(0, machineId, title, text, now, now, order, groupId, true, customValuesJson)
                            val newId = repo.insert(f)
                            savedFieldId[0] = newId.toInt()
                        } else {
                            val existing = repo.getById(existingFieldId)
                            checkNotNull(existing) { "FIELD_NOT_FOUND" }
                            val f = Field(existingFieldId, machineId, title, text, existing.createdAt, System.currentTimeMillis(), existing.order, existing.groupId, existing.isRead, customValuesJson)
                            repo.update(f)
                        }
                        for (i in mediaSnapshot.indices) {
                            val m = mediaSnapshot[i]
                            if (m.id == 0) {
                                val fresh = Media(0, savedFieldId[0], m.type, m.path)
                                val id = repo.insertMedia(fresh)
                                newIdsByIndex[i] = id.toInt()
                            }
                        }
                    }
                    state.postValue(SaveState.success(savedFieldId[0], newIdsByIndex))
                } catch (e: Exception) {
                    Log.e(TAG, "save failed", e)
                    val msg = if ("FIELD_NOT_FOUND" == e.message) "Ошибка: поле не найдено" else "Ошибка сохранения: ${e.message ?: "неизвестно"}"
                    state.postValue(SaveState.finished(false))
                    errorEvent.postValue(Event(msg))
                }
            }
        } catch (e: RejectedExecutionException) {
            state.postValue(SaveState.finished(false))
            errorEvent.postValue(Event("Сохранение невозможно"))
        }
    }

    override fun onCleared() {
        super.onCleared()
        executor.shutdown()
    }

    class SaveState private constructor(
        val inProgress: Boolean, val finished: Boolean, val success: Boolean,
        val fieldId: Int, val newMediaIdsByIndex: MutableMap<Int?, Int?>?
    ) {
        companion object {
            fun idle() = SaveState(false, false, false, -1, null)
            fun running() = SaveState(true, false, false, -1, null)
            fun success(fieldId: Int, ids: MutableMap<Int?, Int?>?) = SaveState(false, true, true, fieldId, ids)
            fun finished(s: Boolean) = SaveState(false, true, s, -1, null)
        }
    }

    companion object {
        private const val TAG = "AddEditFieldVM"
    }
}