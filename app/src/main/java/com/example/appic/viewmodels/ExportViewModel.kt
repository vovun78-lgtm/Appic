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

class ExportViewModel(application: Application) : AndroidViewModel(application) {
    enum class OperationType {
        EXPORT_ALL, EXPORT_FILTERED, EXPORT_MACHINE_TO_URI, SHARE_MACHINE,
        SHARE_FILTERED, EXPORT_GROUP_TO_URI, SHARE_GROUP, EXPORT_FIELD_TO_URI,
        SHARE_FIELD, EXPORT_MACHINE_GROUP_TO_URI, SHARE_MACHINE_GROUP
    }

    class ExportState(val inProgress: Boolean, val message: String?)
    class ExportResult(val operation: OperationType?, val success: Boolean, val sharedUri: Uri?)

    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val state = MutableLiveData<ExportState?>(ExportState(false, null))
    private val resultEvent = MutableLiveData<Event<ExportResult?>?>()

    fun getState(): LiveData<ExportState?> = state
    fun getResultEvent(): LiveData<Event<ExportResult?>?> = resultEvent

    val isOperationInProgress: Boolean
        get() = state.value?.inProgress == true

    // ✅ fun interface — позволяет SAM-конверсию
    fun interface Work {
        @Throws(Exception::class)
        fun execute(): Any?
    }

    private fun checkUri(op: OperationType?, uri: Uri?): Boolean {
        if (uri == null) {
            Log.w(TAG, "Operation $op rejected: null Uri")
            resultEvent.postValue(Event(ExportResult(op, false, null)))
            return false
        }
        return true
    }

    private fun run(op: OperationType?, message: String?, work: Work) {
        if (isOperationInProgress) {
            resultEvent.postValue(Event(ExportResult(op, false, null)))
            return
        }
        state.value = ExportState(true, message)
        try {
            executor.execute {
                var success = false
                var uri: Uri? = null
                try {
                    val result = work.execute()
                    if (result is Boolean) success = result
                    else if (result is Uri) { uri = result; success = uri != null }
                } catch (e: Exception) {
                    Log.e(TAG, "Operation $op failed", e)
                } finally {
                    state.postValue(ExportState(false, null))
                    resultEvent.postValue(Event(ExportResult(op, success, uri)))
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "Operation $op rejected", e)
            state.postValue(ExportState(false, null))
            resultEvent.postValue(Event(ExportResult(op, false, null)))
        }
    }

    fun exportAll(uri: Uri?) {
        if (!checkUri(OperationType.EXPORT_ALL, uri)) return
        run(OperationType.EXPORT_ALL, "Экспорт данных...", Work { ExportImportHelper.performExport(getApplication(), uri) })
    }

    fun exportFiltered(uri: Uri?, startDate: Long, endDate: Long) {
        if (!checkUri(OperationType.EXPORT_FILTERED, uri)) return
        run(OperationType.EXPORT_FILTERED, "Экспорт данных...", Work { ExportImportHelper.performExportFiltered(getApplication(), uri, startDate, endDate) })
    }

    fun exportMachineToUri(uri: Uri?, machineId: Int) {
        if (!checkUri(OperationType.EXPORT_MACHINE_TO_URI, uri)) return
        run(OperationType.EXPORT_MACHINE_TO_URI, "Экспорт...", Work { ExportImportHelper.performExportMachineToUri(getApplication(), uri, machineId) })
    }

    fun exportGroupToUri(uri: Uri?, groupId: Int) {
        if (!checkUri(OperationType.EXPORT_GROUP_TO_URI, uri)) return
        run(OperationType.EXPORT_GROUP_TO_URI, "Экспорт группы...", Work { ExportImportHelper.performExportGroupToUri(getApplication(), uri, groupId) })
    }

    fun exportFieldToUri(uri: Uri?, fieldId: Int) {
        if (!checkUri(OperationType.EXPORT_FIELD_TO_URI, uri)) return
        run(OperationType.EXPORT_FIELD_TO_URI, "Экспорт записи...", Work { ExportImportHelper.performExportFieldToUri(getApplication(), uri, fieldId) })
    }

    fun exportMachineGroupToUri(uri: Uri?, machineGroupId: Int) {
        if (!checkUri(OperationType.EXPORT_MACHINE_GROUP_TO_URI, uri)) return
        run(OperationType.EXPORT_MACHINE_GROUP_TO_URI, "Экспорт группы...", Work { ExportImportHelper.performExportMachineGroupToUri(getApplication(), uri, machineGroupId) })
    }

    fun shareMachine(machineId: Int, machineName: String?) {
        run(OperationType.SHARE_MACHINE, "Подготовка архива...", Work { ExportImportHelper.exportMachineToTempFile(getApplication(), machineId, machineName) })
    }

    fun shareFiltered(startDate: Long, endDate: Long, fileName: String?) {
        run(OperationType.SHARE_FILTERED, "Подготовка архива...", Work { ExportImportHelper.exportToTempFileWithName(getApplication(), startDate, endDate, fileName ?: "") })
    }

    fun shareGroup(groupId: Int, groupName: String?) {
        run(OperationType.SHARE_GROUP, "Подготовка архива...", Work { ExportImportHelper.exportGroupToTempFile(getApplication(), groupId, groupName) })
    }

    fun shareField(fieldId: Int, fieldTitle: String?) {
        run(OperationType.SHARE_FIELD, "Подготовка архива...", Work { ExportImportHelper.exportFieldToTempFile(getApplication(), fieldId, fieldTitle) })
    }

    fun shareMachineGroup(machineGroupId: Int, groupName: String?) {
        run(OperationType.SHARE_MACHINE_GROUP, "Подготовка архива...", Work { ExportImportHelper.exportMachineGroupToTempFile(getApplication(), machineGroupId, groupName) })
    }

    override fun onCleared() {
        super.onCleared()
        executor.shutdown()
    }

    companion object {
        private const val TAG = "ExportViewModel"
    }
}