package com.example.appic.viewmodels

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.appic.utils.Event
import com.example.appic.utils.ExportImportHelper
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class ImportViewModel(application: Application) : AndroidViewModel(application) {
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val state = MutableLiveData<ImportUiState?>(ImportUiState(false, 0))
    private val finishedEvent = MutableLiveData<Event<Boolean?>?>()

    fun getState(): LiveData<ImportUiState?> = state
    fun getFinishedEvent(): LiveData<Event<Boolean?>?> = finishedEvent

    val isImportInProgress: Boolean
        get() = state.value?.inProgress == true

    fun startImport(uri: Uri?) {
        if (uri == null) {
            Log.w(TAG, "startImport rejected: null Uri")
            finishedEvent.postValue(Event(false))
            return
        }
        if (state.value?.inProgress == true) return
        state.value = ImportUiState(true, 0)
        try {
            executor.execute {
                var success = false
                try {
                    success = ExportImportHelper.performImport(getApplication(), uri, object : ExportImportHelper.ImportProgressListener {
                        override fun onProgressUpdate(percent: Int) {
                            state.postValue(ImportUiState(true, percent))
                        }
                        override fun onFinished(s: Boolean) {}
                    }, ExportImportHelper.IMPORT_MODE_MERGE)
                } catch (e: Exception) {
                    Log.e(TAG, "Import failed", e)
                } finally {
                    state.postValue(ImportUiState(false, if (success) 100 else 0))
                    finishedEvent.postValue(Event(success))
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "Import rejected", e)
            state.postValue(ImportUiState(false, 0))
            finishedEvent.postValue(Event(false))
        }
    }

    override fun onCleared() {
        super.onCleared()
        executor.shutdown()
    }

    class ImportUiState(val inProgress: Boolean, val progress: Int)

    companion object {
        private const val TAG = "ImportViewModel"
    }
}