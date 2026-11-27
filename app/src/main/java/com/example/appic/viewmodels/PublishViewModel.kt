package com.example.appic.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.appic.utils.Event
import com.example.appic.utils.publish.DocumentPublisher
import com.example.appic.utils.publish.PublishOptions
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class PublishViewModel(app: Application) : AndroidViewModel(app) {

    class State(val inProgress: Boolean, val message: String?, val progress: Int)
    class Result(val file: File?, val error: String?)

    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val state = MutableLiveData<State?>(State(false, null, 0))
    private val resultEvent = MutableLiveData<Event<Result?>?>()
    private val photoList = MutableLiveData<MutableList<String>?>(mutableListOf())

    fun getState(): LiveData<State?> = state
    fun getResultEvent(): LiveData<Event<Result?>?> = resultEvent
    fun getPhotoList(): LiveData<MutableList<String>?> = photoList

    val isBusy: Boolean get() = state.value?.inProgress == true

    private val listener = object : DocumentPublisher.Listener {
        override fun onStage(message: String) {
            state.postValue(State(true, message, state.value?.progress ?: 0))
        }
        override fun onProgress(percent: Int) {
            state.postValue(State(true, state.value?.message, percent))
        }
    }

    fun loadPhotos(fieldId: Int) {
        try {
            executor.execute {
                val list = DocumentPublisher.photoPaths(getApplication(), fieldId)
                photoList.postValue(list)
            }
        } catch (e: RejectedExecutionException) {
            photoList.postValue(mutableListOf())
        }
    }

    fun publish(fieldId: Int, options: PublishOptions) {
        if (isBusy) return
        state.value = State(true, "Подготовка…", 0)
        try {
            executor.execute {
                val file = DocumentPublisher.publish(
                    getApplication(), fieldId, options, listener
                )
                state.postValue(State(false, null, if (file != null) 100 else 0))
                resultEvent.postValue(
                    Event(Result(file, if (file != null) null else DocumentPublisher.lastError))
                )
            }
        } catch (e: RejectedExecutionException) {
            state.postValue(State(false, null, 0))
            resultEvent.postValue(Event(Result(null, "Операция недоступна")))
        }
    }

    override fun onCleared() {
        super.onCleared()
        executor.shutdownNow()
    }
}