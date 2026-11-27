package com.example.appic.database.repository

import android.content.Context
import com.example.appic.database.DatabaseClient
import com.example.appic.database.dao.FieldDao
import com.example.appic.database.dao.GroupDao
import com.example.appic.database.dao.MachineDao
import com.example.appic.database.dao.MediaDao
import com.example.appic.database.models.Machine
import com.example.appic.utils.FileUtils

class MachineRepository(context: Context?) {

    private val dbClient: DatabaseClient = DatabaseClient.getInstance(context!!)
    private val machineDao: MachineDao = dbClient.machineDao()!!
    private val fieldDao: FieldDao = dbClient.fieldDao()!!
    private val groupDao: GroupDao = dbClient.groupDao()!!
    private val mediaDao: MediaDao = dbClient.mediaDao()!!

    // ✅ Machine вместо Machine? — DAO требует non-null
    fun insert(machine: Machine): Long = machineDao.insert(machine)

    // ✅ Machine вместо Machine? — DAO требует non-null
    fun update(machine: Machine) {
        machineDao.update(machine)
    }

    fun insertWithOrder(machine: Machine): Long {
        return dbClient.database().runInTransaction<Long?> {
            val maxOrder = machineDao.getMaxOrderForGroup(machine.groupId)
            machine.order = (maxOrder ?: -1) + 1
            machineDao.insert(machine)
        }!!
    }

    fun updateName(machineId: Int, newName: String?): Boolean {
        val existing = machineDao.getById(machineId) ?: return false
        existing.name = newName
        machineDao.update(existing)
        return true
    }

    fun getById(id: Int): Machine? = machineDao.getById(id)

    val all: MutableList<Machine?>
        get() {
            val rows = machineDao.allWithUnread ?: mutableListOf()
            val result: MutableList<Machine?> = ArrayList(rows.size)
            for (row in rows) {
                row?.machine?.setHasUnread(row.hasUnread)
                result.add(row?.machine)
            }
            return result
        }

    val ungrouped: MutableList<Machine?>
        get() {
            val rows = machineDao.ungroupedWithUnread ?: mutableListOf()
            val result: MutableList<Machine?> = ArrayList(rows.size)
            for (row in rows) {
                row?.machine?.setHasUnread(row.hasUnread)
                result.add(row?.machine)
            }
            return result
        }

    fun getByGroupId(groupId: Int): MutableList<Machine?> {
        val rows = machineDao.getByGroupIdWithUnread(groupId) ?: mutableListOf()
        val result: MutableList<Machine?> = ArrayList(rows.size)
        for (row in rows) {
            row?.machine?.setHasUnread(row.hasUnread)
            result.add(row?.machine)
        }
        return result
    }

    fun updateOrder(machinesInOrder: MutableList<Machine?>) {
        dbClient.database().runInTransaction {
            for (i in machinesInOrder.indices) {
                machinesInOrder[i]?.let { machineDao.updateOrderSingle(it.id, i) }
            }
        }
    }

    fun updateOrderInGroup(machinesInOrder: MutableList<Machine>, groupId: Int) {
        dbClient.database().runInTransaction {
            var i = 0
            for (m in machinesInOrder) {
                if (m.groupId == groupId) {
                    machineDao.updateOrderSingle(m.id, i)
                    i++
                }
            }
        }
    }

    fun moveToGroup(machineId: Int, groupId: Int) {
        dbClient.database().runInTransaction {
            val maxOrder = machineDao.getMaxOrderForGroup(groupId)
            val order = (maxOrder ?: -1) + 1
            machineDao.moveToGroup(machineId, groupId, order)
        }
    }

    /**
     * Удаление объекта вместе с группами, записями и медиа.
     * Файлы удаляются ПОСЛЕ коммита транзакции — иначе при откате
     * БД ссылалась бы на уже удалённые файлы.
     */
    fun delete(machineId: Int) {
        val paths = mediaDao.getPathsByMachineId(machineId) ?: mutableListOf()
        val machine = machineDao.getById(machineId)
        val groupId = machine?.groupId ?: 0

        dbClient.database().runInTransaction {
            // ✅ Один SQL вместо getFieldIdsByMachineId() + deleteByFieldIds().
            //    Убирает зависимость от типов списков ID (Int? / Int) и работает
            //    быстрее: DELETE ... WHERE field_id IN (SELECT id FROM fields WHERE machine_id = ?)
            //    ВАЖНО: вызывать ДО удаления записей — подзапрос читает таблицу fields.
            mediaDao.deleteByMachineId(machineId)
            fieldDao.deleteByMachineId(machineId)
            groupDao.deleteByMachineId(machineId)
            machineDao.deleteById(machineId)

            if (groupId == 0) {
                machineDao.reorderAll()
            } else {
                machineDao.reorderGroup(groupId)
            }
        }

        for (p in paths) FileUtils.deleteFile(p)
    }
}