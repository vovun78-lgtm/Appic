package com.example.appic.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.appic.database.models.MachineGroup

@Dao
interface MachineGroupDao {

    // ✅ MachineGroup вместо MachineGroup?
    @Insert
    fun insert(group: MachineGroup): Long

    // ✅ MachineGroup вместо MachineGroup?
    @Update
    fun update(group: MachineGroup)

    @Query("DELETE FROM machine_groups WHERE id = :id")
    fun deleteById(id: Int)

    @Query("SELECT * FROM machine_groups WHERE id = :id LIMIT 1")
    fun getById(id: Int): MachineGroup?

    @get:Query("SELECT * FROM machine_groups ORDER BY sort_order ASC")
    val all: MutableList<MachineGroup?>?

    @Query("UPDATE machine_groups SET sort_order = :order WHERE id = :id")
    fun updateOrderSingle(id: Int, order: Int)

    @get:Query("SELECT MAX(sort_order) FROM machine_groups")
    val maxOrder: Int?

    // ✅ MutableList<Int> вместо MutableList<Int?>
    @get:Query("SELECT id FROM machine_groups ORDER BY sort_order ASC")
    val groupIdsOrdered: MutableList<Int>

    @Query("SELECT id FROM machine_groups WHERE name = :name LIMIT 1")
    fun findIdByName(name: String?): Int?

    @Transaction
    fun reorderAll() {
        val ids = groupIdsOrdered
        for (i in ids.indices) {
            updateOrderSingle(ids[i], i)
        }
    }
}