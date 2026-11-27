package com.example.appic.database.repository

import android.content.Context
import com.example.appic.database.DatabaseClient
import com.example.appic.database.dao.FieldDao
import com.example.appic.database.dao.GroupDao
import com.example.appic.database.models.Group

class GroupRepository(context: Context?) {

    private val dbClient: DatabaseClient = DatabaseClient.getInstance(context!!)
    private val groupDao: GroupDao = dbClient.groupDao()!!
    private val fieldDao: FieldDao = dbClient.fieldDao()!!

    // ✅ Group вместо Group? — DAO требует non-null
    fun insert(group: Group): Long = groupDao.insert(group)

    // ✅ Group вместо Group? — DAO требует non-null
    fun update(group: Group) {
        groupDao.update(group)
    }

    fun insertWithOrder(group: Group): Long {
        return dbClient.database().runInTransaction<Long?> {
            val maxOrder = groupDao.getMaxOrderForMachine(group.machineId)
            group.order = (maxOrder ?: -1) + 1
            groupDao.insert(group)
        }!!
    }

    fun getById(id: Int): Group? {
        val g = groupDao.getById(id)
        g?.setHasUnread(groupDao.hasUnreadFields(id))
        return g
    }

    fun getByMachineId(machineId: Int): MutableList<Group?> {
        val rows = groupDao.getByMachineIdWithUnread(machineId) ?: mutableListOf()
        val result: MutableList<Group?> = ArrayList(rows.size)
        for (row in rows) {
            row?.group?.setHasUnread(row.hasUnread)
            result.add(row?.group)
        }
        return result
    }

    fun updateOrder(groupsInOrder: MutableList<Group?>) {
        dbClient.database().runInTransaction {
            for (i in groupsInOrder.indices) {
                // ✅ it.id уже non-null Int — !! не нужен
                groupsInOrder[i]?.let { groupDao.updateOrderSingle(it.id, i) }
            }
        }
    }

    /**
     * Удаление группы: поля «отцепляются» (group_id = 0) и получают
     * последовательные sort_order в конце ungrouped-списка,
     * затем группы и ungrouped-поля пересортировываются.
     */
    fun delete(groupId: Int) {
        val group = groupDao.getById(groupId) ?: return
        val machineId = group.machineId

        dbClient.database().runInTransaction {
            // ✅ filterNotNull() — работает и с MutableList<Int?>, и с MutableList<Int>
            val detachedFieldIds = fieldDao.getGroupFieldIdsOrdered(groupId).filterNotNull()
            if (detachedFieldIds.isNotEmpty()) {
                val maxUngrouped = fieldDao.getMaxOrderForUngrouped(machineId)
                var nextOrder = (maxUngrouped ?: -1) + 1
                val now = System.currentTimeMillis()
                for (fieldId in detachedFieldIds) {
                    fieldDao.moveToGroup(fieldId, 0, nextOrder, now)
                    nextOrder++
                }
            }
            groupDao.deleteById(groupId)
            groupDao.reorderGroupsForMachine(machineId)
            fieldDao.reorderUngrouped(machineId)
        }
    }
}