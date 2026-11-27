package com.example.appic.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.appic.utils.Event
import com.example.appic.utils.cloud.CloudSyncManager
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class CloudSyncViewModel(app: Application) : AndroidViewModel(app) {

    enum class Op { TEST, SYNC, RESTORE }

    class State(val inProgress: Boolean, val message: String?, val progress: Int)
    class Result(val op: Op?, val success: Boolean, val error: String?)

    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val state = MutableLiveData<State?>(State(false, null, 0))
    private val resultEvent = MutableLiveData<Event<Result?>?>()

    fun getState(): LiveData<State?> = state
    fun getResultEvent(): LiveData<Event<Result?>?> = resultEvent

    val isBusy: Boolean get() = state.value?.inProgress == true

    fun test() = run(Op.TEST, "Проверка подключения…") {
        CloudSyncManager.test(getApplication())
    }

    fun sync() = run(Op.SYNC, "Синхронизация…") {
        CloudSyncManager.syncNow(getApplication(), listener)
    }

    fun restore() = run(Op.RESTORE, "Восстановление…") {
        CloudSyncManager.restore(getApplication(), listener)
    }

    private val listener = object : CloudSyncManager.Listener {
        override fun onStage(message: String) {
            val cur = state.value?.progress ?: 0
            state.postValue(State(true, message, cur))
        }

        override fun onProgress(percent: Int) {
            val msg = state.value?.message
            state.postValue(State(true, msg, percent))
        }
    }

    private fun run(op: Op, message: String, work: () -> Boolean) {
        if (isBusy) return
        state.value = State(true, message, 0)
        try {
            executor.execute {
                val ok = try {
                    work()
                } catch (e: Exception) {
                    false
                }
                state.postValue(State(false, null, if (ok) 100 else 0))
                resultEvent.postValue(
                    Event(Result(op, ok, if (ok) null else CloudSyncManager.lastError))
                )
            }
        } catch (e: RejectedExecutionException) {
            state.postValue(State(false, null, 0))
            resultEvent.postValue(Event(Result(op, false, "Операция недоступна")))
        }
    }

    override fun onCleared() {
        super.onCleared()
        executor.shutdownNow()
    }
}