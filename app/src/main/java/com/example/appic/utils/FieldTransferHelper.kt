package com.example.appic.utils

import android.app.AlertDialog
import android.os.Handler
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.appic.database.models.Field
import com.example.appic.database.models.Group
import com.example.appic.database.models.Machine
import com.example.appic.database.models.MachineGroup
import com.example.appic.database.repository.GroupRepository
import com.example.appic.database.repository.MachineGroupRepository
import com.example.appic.database.repository.MachineRepository
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException

/**
 * Диалог выбора назначения для записи: любой объект → любая его группа.
 * Шаг 1: список всех объектов (с подписью группы объектов и меткой «текущий»).
 * Шаг 2: «Без группы» + все группы записей выбранного объекта.
 */
class FieldTransferHelper(
    private val activity: AppCompatActivity,
    private val executor: ExecutorService,
    private val mainHandler: Handler
) {

    enum class Mode { MOVE, COPY }

    fun start(field: Field, mode: Mode, onResult: (Int, Int) -> Unit) {
        try {
            executor.execute {
                val machines: List<Machine> =
                    MachineRepository(activity).all.filterNotNull()
                val machineGroups: List<MachineGroup> =
                    MachineGroupRepository(activity).all?.filterNotNull() ?: emptyList()
                mainHandler.post {
                    if (activity.isFinishing || activity.isDestroyed) return@post
                    if (machines.isEmpty()) {
                        Toast.makeText(activity, "Нет объектов", Toast.LENGTH_SHORT).show()
                        return@post
                    }
                    showMachinePicker(field, mode, machines, machineGroups, onResult)
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "start rejected", e)
        }
    }

    private fun showMachinePicker(
        field: Field,
        mode: Mode,
        machines: List<Machine>,
        machineGroups: List<MachineGroup>,
        onResult: (Int, Int) -> Unit
    ) {
        val groupNames = HashMap<Int, String>()
        for (g in machineGroups) groupNames[g.id] = g.name ?: ""

        val labels = arrayOfNulls<String>(machines.size)
        for (i in machines.indices) {
            val m = machines[i]
            val base = m.name ?: "Без названия"
            val mgName = if (m.groupId != 0) groupNames[m.groupId] else null
            var label = if (!mgName.isNullOrEmpty()) "$base · $mgName" else base
            if (m.id == field.machineId) label = "$label (текущий)"
            labels[i] = label
        }

        val title = if (mode == Mode.MOVE)
            "Переместить: выберите объект"
        else
            "Копировать: выберите объект"

        AlertDialog.Builder(activity)
            .setTitle(title)
            .setItems(labels) { _, which ->
                showGroupPicker(mode, machines[which], onResult)
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showGroupPicker(
        mode: Mode,
        target: Machine,
        onResult: (Int, Int) -> Unit
    ) {
        try {
            executor.execute {
                val groups: List<Group> =
                    GroupRepository(activity).getByMachineId(target.id).filterNotNull()
                mainHandler.post {
                    if (activity.isFinishing || activity.isDestroyed) return@post
                    val labels = arrayOfNulls<String>(groups.size + 1)
                    labels[0] = "Без группы"
                    for (i in groups.indices) {
                        labels[i + 1] = groups[i].name ?: "Без названия"
                    }
                    val action = if (mode == Mode.MOVE) "Переместить" else "Копировать"
                    val machineName = target.name ?: ""
                    AlertDialog.Builder(activity)
                        .setTitle("$action в «$machineName»")
                        .setItems(labels) { _, which ->
                            val targetGroupId = if (which == 0) 0 else groups[which - 1].id
                            onResult(target.id, targetGroupId)
                        }
                        .setNegativeButton("Отмена", null)
                        .show()
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "group load rejected", e)
        }
    }

    companion object {
        private const val TAG = "FieldTransferHelper"
    }
}