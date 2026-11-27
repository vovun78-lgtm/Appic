package com.example.appic.viewmodels

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.appic.database.models.Machine
import com.example.appic.database.repository.MachineRepository
import com.example.appic.utils.Event
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class AddMachineViewModel(app: Application) : AndroidViewModel(app) {
    private val repo: MachineRepository
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val state = MutableLiveData<SaveState?>(SaveState.Companion.idle())
    private val errorEvent = MutableLiveData<Event<String?>?>()

    init {
        this.repo = MachineRepository(app)
    }

    fun getState(): LiveData<SaveState?> {
        return state
    }

    fun getErrorEvent(): LiveData<Event<String?>?> {
        return errorEvent
    }

    fun save(machineId: Int, name: String?, groupId: Int) {
        val cur = state.getValue()
        if (cur != null && cur.inProgress) return

        state.setValue(SaveState.Companion.running())
        try {
            executor.execute(Runnable {
                var ok = false
                var errorMsg: String? = null
                try {
                    if (machineId == -1) {
                        repo.insertWithOrder(Machine(0, name, 0, groupId))
                        ok = true
                    } else {
                        // ПАТЧ 3: проверяем, что объект не был удалён.
                        ok = repo.updateName(machineId, name)
                        if (!ok) {
                            errorMsg = "Объект не найден — возможно, он был удалён"
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "save failed", e)
                    errorMsg = "Не удалось сохранить объект"
                    ok = false
                }
                state.postValue(SaveState.Companion.finished(ok))
                if (errorMsg != null) {
                    errorEvent.postValue(Event<String?>(errorMsg))
                }
            })
        } catch (e: RejectedExecutionException) {
            state.postValue(SaveState.Companion.finished(false))
            errorEvent.postValue(Event<String?>("Сохранение невозможно"))
        }
    }

    override fun onCleared() {
        super.onCleared()
        executor.shutdown()
    }

    class SaveState private constructor(
        val inProgress: Boolean,
        val finished: Boolean,
        val success: Boolean
    ) {
        companion object {
            fun idle(): SaveState {
                return SaveState(false, false, false)
            }

            fun running(): SaveState {
                return SaveState(true, false, false)
            }

            fun finished(s: Boolean): SaveState {
                return SaveState(false, true, s)
            }
        }
    }

    companion object {
        private const val TAG = "AddMachineVM"
    }
}