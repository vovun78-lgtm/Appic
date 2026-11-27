package com.example.appic.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.appic.database.models.Media

@Dao
interface MediaDao {

    // ✅ Media вместо Media? — Room запрещает nullable в @Insert
    @Insert
    fun insert(media: Media): Long

    // ✅ Media вместо Media? — Room запрещает nullable в @Update
    @Update
    fun update(media: Media)

    // ✅ Media вместо Media? — Room запрещает nullable в @Delete
    @Delete
    fun delete(media: Media)

    @Query("DELETE FROM media WHERE id = :id")
    fun deleteById(id: Int)

    @Query("DELETE FROM media WHERE field_id = :fieldId")
    fun deleteByFieldId(fieldId: Int)

    // ✅ List<Int> вместо MutableList<Int?>? — список не может быть null
    @Query("DELETE FROM media WHERE field_id IN (:fieldIds)")
    fun deleteByFieldIds(fieldIds: List<Int>)

    @Query("DELETE FROM media WHERE field_id IN (SELECT id FROM fields WHERE machine_id = :machineId)")
    fun deleteByMachineId(machineId: Int)

    @Query("SELECT * FROM media WHERE id = :id LIMIT 1")
    fun getById(id: Int): Media?

    @Query("SELECT * FROM media WHERE field_id = :fieldId")
    fun getByFieldId(fieldId: Int): MutableList<Media?>?

    @Query("SELECT path FROM media WHERE field_id = :fieldId")
    fun getPathsByFieldId(fieldId: Int): MutableList<String?>?

    @Query("SELECT path FROM media WHERE field_id IN (SELECT id FROM fields WHERE machine_id = :machineId)")
    fun getPathsByMachineId(machineId: Int): MutableList<String?>?
}