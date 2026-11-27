package com.example.appic.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.appic.database.models.FieldTemplate

@Dao
interface FieldTemplateDao {

    // ✅ FieldTemplate вместо FieldTemplate?
    @Insert
    fun insert(template: FieldTemplate): Long

    // ✅ FieldTemplate вместо FieldTemplate?
    @Update
    fun update(template: FieldTemplate)

    // ✅ FieldTemplate вместо FieldTemplate?
    @Delete
    fun delete(template: FieldTemplate)

    @get:Query("SELECT * FROM field_templates ORDER BY sort_order ASC")
    val all: MutableList<FieldTemplate?>?

    @get:Query("SELECT COUNT(*) FROM field_templates")
    val count: Int

    @get:Query("SELECT MAX(sort_order) FROM field_templates")
    val maxOrder: Int?
}