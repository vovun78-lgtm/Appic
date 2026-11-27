package com.example.appic.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.appic.database.models.Machine
import com.example.appic.database.models.MachineWithUnread

@Dao
interface MachineDao {

    // ✅ Machine вместо Machine? — Room запрещает nullable в @Insert
    @Insert
    fun insert(machine: Machine): Long

    // ✅ Machine вместо Machine? — Room запрещает nullable в @Update
    @Update
    fun update(machine: Machine)

    @Query("DELETE FROM machines WHERE id = :id")
    fun deleteById(id: Int)

    @Query("SELECT * FROM machines WHERE id = :id LIMIT 1")
    fun getById(id: Int): Machine?

    @get:Query(
        "SELECT m.*, " +
                "EXISTS(SELECT 1 FROM fields f WHERE f.machine_id = m.id AND f.is_read = 0) AS has_unread " +
                "FROM machines m ORDER BY m.sort_order ASC"
    )
    val allWithUnread: MutableList<MachineWithUnread?>?

    @get:Query(
        "SELECT m.*, " +
                "EXISTS(SELECT 1 FROM fields f WHERE f.machine_id = m.id AND f.is_read = 0) AS has_unread " +
                "FROM machines m WHERE m.group_id = 0 ORDER BY m.sort_order ASC"
    )
    val ungroupedWithUnread: MutableList<MachineWithUnread?>?

    @Query(
        "SELECT m.*, " +
                "EXISTS(SELECT 1 FROM fields f WHERE f.machine_id = m.id AND f.is_read = 0) AS has_unread " +
                "FROM machines m WHERE m.group_id = :groupId ORDER BY m.sort_order ASC"
    )
    fun getByGroupIdWithUnread(groupId: Int): MutableList<MachineWithUnread?>?

    @get:Query("SELECT * FROM machines WHERE group_id = 0 ORDER BY sort_order ASC")
    val ungrouped: MutableList<Machine?>?

    @Query("SELECT * FROM machines WHERE group_id = :groupId ORDER BY sort_order ASC")
    fun getByGroupId(groupId: Int): MutableList<Machine?>?

    @Query("UPDATE machines SET sort_order = :order WHERE id = :id")
    fun updateOrderSingle(id: Int, order: Int)

    @Query("UPDATE machines SET group_id = :groupId, sort_order = :order WHERE id = :machineId")
    fun moveToGroup(machineId: Int, groupId: Int, order: Int)

    @Query("UPDATE machines SET group_id = :groupId WHERE id = :machineId")
    fun updateGroupId(machineId: Int, groupId: Int)

    @get:Query("SELECT MAX(sort_order) FROM machines")
    val maxOrder: Int?

    @Query("SELECT MAX(sort_order) FROM machines WHERE group_id = :groupId")
    fun getMaxOrderForGroup(groupId: Int): Int?

    // ✅ MutableList<Int> — id не может быть NULL, !! больше не нужен
    @get:Query("SELECT id FROM machines ORDER BY sort_order ASC")
    val machineIdsOrdered: MutableList<Int>

    @Query("SELECT id FROM machines WHERE group_id = :groupId ORDER BY sort_order ASC")
    fun getMachineIdsOrderedByGroup(groupId: Int): MutableList<Int>

    @Transaction
    fun reorderAll() {
        val ids = machineIdsOrdered
        for (i in ids.indices) {
            updateOrderSingle(ids[i], i)
        }
    }

    @Transaction
    fun reorderGroup(groupId: Int) {
        val ids = getMachineIdsOrderedByGroup(groupId)
        for (i in ids.indices) {
            updateOrderSingle(ids[i], i)
        }
    }
}