package com.example.appic.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.appic.database.models.ReportDefinition

@Dao
interface ReportDefinitionDao {

    // ✅ ReportDefinition вместо ReportDefinition?
    @Insert
    fun insert(def: ReportDefinition): Long

    // ✅ ReportDefinition вместо ReportDefinition?
    @Update
    fun update(def: ReportDefinition)

    @Query("DELETE FROM report_definitions WHERE id = :id")
    fun deleteById(id: Int)

    @get:Query("SELECT * FROM report_definitions ORDER BY updated_at DESC")
    val all: MutableList<ReportDefinition?>?

    @Query("SELECT * FROM report_definitions WHERE id = :id LIMIT 1")
    fun getById(id: Int): ReportDefinition?

    @get:Query("SELECT COUNT(*) FROM report_definitions")
    val count: Int
}