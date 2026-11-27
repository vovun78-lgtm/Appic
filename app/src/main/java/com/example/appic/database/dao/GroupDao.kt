package com.example.appic.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.appic.database.models.Group
import com.example.appic.database.models.GroupWithUnread

@Dao
interface GroupDao {

    // ✅ Group вместо Group? — Room запрещает nullable-параметры в @Insert
    @Insert
    fun insert(group: Group): Long

    // ✅ Group вместо Group? — Room запрещает nullable-параметры в @Update
    @Update
    fun update(group: Group)

    @Query("DELETE FROM groups WHERE id = :id")
    fun deleteById(id: Int)

    @Query("DELETE FROM groups WHERE machine_id = :machineId")
    fun deleteByMachineId(machineId: Int)

    @Query("SELECT * FROM groups WHERE id = :id LIMIT 1")
    fun getById(id: Int): Group?

    @Query("SELECT EXISTS(SELECT 1 FROM fields WHERE group_id = :groupId AND is_read = 0)")
    fun hasUnreadFields(groupId: Int): Boolean

    // ✅ ИСПРАВЛЕНИЕ: AS has_unread вместо AS hasUnread —
    //    совпадает с @ColumnInfo(name = "has_unread") в GroupWithUnread
    //    и с конвенцией MachineDao
    @Query(
        "SELECT g.*, " +
                "EXISTS(SELECT 1 FROM fields f WHERE f.group_id = g.id AND f.is_read = 0) AS has_unread " +
                "FROM groups g WHERE g.machine_id = :machineId ORDER BY g.sort_order ASC"
    )
    fun getByMachineIdWithUnread(machineId: Int): MutableList<GroupWithUnread?>?

    @Query("SELECT MAX(sort_order) FROM groups WHERE machine_id = :machineId")
    fun getMaxOrderForMachine(machineId: Int): Int?

    @Query("UPDATE groups SET sort_order = :order WHERE id = :id")
    fun updateOrderSingle(id: Int, order: Int)

    // ✅ MutableList<Int> — id это PRIMARY KEY, NULL невозможен
    @Query("SELECT id FROM groups WHERE machine_id = :machineId ORDER BY sort_order ASC")
    fun getGroupIdsOrdered(machineId: Int): MutableList<Int>

    @Transaction
    fun reorderGroupsForMachine(machineId: Int) {
        val ids = getGroupIdsOrdered(machineId)
        for (i in ids.indices) {
            updateOrderSingle(ids[i], i)
        }
    }
}