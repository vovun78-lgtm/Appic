package com.example.appic.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.appic.database.models.Field

@Dao
interface FieldDao {

    @Insert
    fun insert(field: Field): Long

    @Update
    fun update(field: Field)

    @Query("UPDATE fields SET is_read = 1 WHERE id = :fieldId")
    fun markAsRead(fieldId: Int)

    @Query("DELETE FROM fields WHERE id = :id")
    fun deleteById(id: Int)

    @Query("DELETE FROM fields WHERE machine_id = :machineId")
    fun deleteByMachineId(machineId: Int)

    @Query("SELECT id FROM fields WHERE machine_id = :machineId")
    fun getFieldIdsByMachineId(machineId: Int): MutableList<Int>

    @Query("SELECT * FROM fields WHERE id = :id LIMIT 1")
    fun getById(id: Int): Field?

    // ===== НОВОЕ: все записи для календаря =====
    @Query("SELECT * FROM fields")
    fun getAllFields(): MutableList<Field?>?

    @Query(
        "SELECT * FROM fields " +
                "WHERE machine_id = :machineId " +
                "AND (group_id = 0 OR group_id IS NULL) " +
                "ORDER BY sort_order ASC"
    )
    fun getByMachineId(machineId: Int): MutableList<Field?>?

    @Query("SELECT * FROM fields WHERE group_id = :groupId ORDER BY sort_order ASC")
    fun getByGroupId(groupId: Int): MutableList<Field?>?

    @Query("UPDATE fields SET group_id = :groupId, sort_order = :order, updated_at = :updatedAt WHERE id = :fieldId")
    fun moveToGroup(fieldId: Int, groupId: Int, order: Int, updatedAt: Long)

    /** Перенос записи в ДРУГОЙ объект и группу одновременно. */
    @Query(
        "UPDATE fields SET machine_id = :machineId, group_id = :groupId, " +
                "sort_order = :order, updated_at = :updatedAt WHERE id = :fieldId"
    )
    fun moveToMachineAndGroup(
        fieldId: Int,
        machineId: Int,
        groupId: Int,
        order: Int,
        updatedAt: Long
    )

    @Query("UPDATE fields SET sort_order = :order WHERE id = :id")
    fun updateOrderSingle(id: Int, order: Int)

    @Query(
        "SELECT MAX(sort_order) FROM fields " +
                "WHERE machine_id = :machineId " +
                "AND (group_id = 0 OR group_id IS NULL)"
    )
    fun getMaxOrderForUngrouped(machineId: Int): Int?

    @Query(
        "SELECT MAX(sort_order) FROM fields " +
                "WHERE machine_id = :machineId AND group_id = :groupId"
    )
    fun getMaxOrderForGroup(machineId: Int, groupId: Int): Int?

    @Query(
        "SELECT id FROM fields " +
                "WHERE machine_id = :machineId " +
                "AND (group_id = 0 OR group_id IS NULL) " +
                "ORDER BY sort_order ASC"
    )
    fun getUngroupedFieldIdsOrdered(machineId: Int): MutableList<Int>

    @Query("SELECT id FROM fields WHERE group_id = :groupId ORDER BY sort_order ASC")
    fun getGroupFieldIdsOrdered(groupId: Int): MutableList<Int>

    @Query("UPDATE fields SET updated_at = :updatedAt WHERE id = :id")
    fun setUpdatedAt(id: Int, updatedAt: Long)

    @Transaction
    fun reorderFieldsInGroup(groupId: Int) {
        val ids = getGroupFieldIdsOrdered(groupId)
        for (i in ids.indices) {
            updateOrderSingle(ids[i], i)
        }
    }

    @Transaction
    fun reorderUngrouped(machineId: Int) {
        val ids = getUngroupedFieldIdsOrdered(machineId)
        for (i in ids.indices) {
            updateOrderSingle(ids[i], i)
        }
    }
}