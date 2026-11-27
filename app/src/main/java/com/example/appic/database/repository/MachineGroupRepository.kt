package com.example.appic.database.repository

import android.content.Context
import com.example.appic.database.DatabaseClient
import com.example.appic.database.dao.MachineDao
import com.example.appic.database.dao.MachineGroupDao
import com.example.appic.database.models.MachineGroup

class MachineGroupRepository(context: Context?) {

    private val dbClient: DatabaseClient = DatabaseClient.getInstance(context!!)
    private val machineGroupDao: MachineGroupDao = dbClient.machineGroupDao()!!
    private val machineDao: MachineDao = dbClient.machineDao()!!

    // ✅ MachineGroup вместо MachineGroup? — DAO требует non-null
    fun insert(group: MachineGroup): Long = machineGroupDao.insert(group)

    // ✅ MachineGroup вместо MachineGroup? — DAO требует non-null
    fun update(group: MachineGroup) {
        machineGroupDao.update(group)
    }

    fun insertWithOrder(group: MachineGroup): Long {
        return dbClient.database().runInTransaction<Long?> {
            val maxOrder = machineGroupDao.maxOrder
            group.order = (maxOrder ?: -1) + 1
            machineGroupDao.insert(group)
        }!!
    }

    fun getById(id: Int): MachineGroup? = machineGroupDao.getById(id)

    val all: MutableList<MachineGroup?>?
        get() = machineGroupDao.all

    fun updateOrder(groupsInOrder: MutableList<MachineGroup?>) {
        dbClient.database().runInTransaction {
            for (i in groupsInOrder.indices) {
                groupsInOrder[i]?.let { machineGroupDao.updateOrderSingle(it.id, i) }
            }
        }
    }

    /**
     * Удаление группы объектов: все её объекты «отцепляются» (group_id = 0)
     * и получают последовательные sort_order в конце ungrouped-списка,
     * затем оставшиеся группы пересортировываются.
     */
    fun delete(groupId: Int) {
        dbClient.database().runInTransaction {
            val machinesInGroup = machineDao.getByGroupId(groupId) ?: mutableListOf()
            val maxUngrouped = machineDao.getMaxOrderForGroup(0)
            var nextOrder = (maxUngrouped ?: -1) + 1
            for (m in machinesInGroup) {
                m?.let { machineDao.moveToGroup(it.id, 0, nextOrder) }
                nextOrder++
            }
            machineGroupDao.deleteById(groupId)
            machineGroupDao.reorderAll()
        }
    }
}