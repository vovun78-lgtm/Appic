package com.example.appic.utils.filter

import android.content.Context
import com.google.gson.Gson

object FilterStore {

    private const val PREFS = "record_filters"

    fun machineKey(machineId: Int) = "machine_$machineId"
    fun groupKey(groupId: Int) = "group_$groupId"
    fun objectsKey() = "objects"

    // ---------- Фильтры записей ----------

    fun load(context: Context, scope: String): RecordFilter {
        return try {
            val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(scope, null)
            if (json.isNullOrBlank()) RecordFilter()
            else Gson().fromJson(json, RecordFilter::class.java) ?: RecordFilter()
        } catch (e: Exception) {
            RecordFilter()
        }
    }

    fun save(context: Context, scope: String, filter: RecordFilter) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(scope, Gson().toJson(filter)).apply()
        } catch (ignored: Exception) {
        }
    }

    // ---------- Фильтры объектов ----------

    fun loadObjects(context: Context, scope: String): ObjectFilter {
        return try {
            val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(scope, null)
            if (json.isNullOrBlank()) ObjectFilter()
            else Gson().fromJson(json, ObjectFilter::class.java) ?: ObjectFilter()
        } catch (e: Exception) {
            ObjectFilter()
        }
    }

    fun saveObjects(context: Context, scope: String, filter: ObjectFilter) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(scope, Gson().toJson(filter)).apply()
        } catch (ignored: Exception) {
        }
    }

    fun clear(context: Context, scope: String) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove(scope).apply()
        } catch (ignored: Exception) {
        }
    }
}