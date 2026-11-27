package com.example.appic.utils

import com.example.appic.database.models.FieldTemplate
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object CustomValuesFormatter {
    private const val MAX_FIELDS = 2

    fun format(json: String?, templates: MutableList<FieldTemplate>?): String? {
        if (json == null || json.trim().isEmpty() || json == "{}") return null
        if (templates == null || templates.isEmpty()) return null
        try {
            val mapType = object : TypeToken<MutableMap<String?, String?>?>() {}.type
            val values = Gson().fromJson<MutableMap<String?, String?>?>(json, mapType)
            if (values == null || values.isEmpty()) return null
            val sb = StringBuilder()
            var count = 0
            for (template in templates) {
                val key = template.id.toString()
                val value = values[key]
                if (value == null || value.trim().isEmpty() || value == "false") continue
                if (count > 0) sb.append(" · ")
                var displayValue: String? = value
                if ("RATING" == template.type) {
                    try {
                        val rating = value.toFloat()
                        if (rating <= 0f) continue
                        val stars = StringBuilder()
                        for (i in 1..5) {
                            stars.append(if (i <= rating) "★" else "☆")
                        }
                        displayValue = stars.toString()
                    } catch (ignored: Exception) {
                    }
                } else if ("PROGRESS" == template.type) {
                    try {
                        val progress = value.toFloat().toInt()
                        if (progress <= 0) continue
                        displayValue = "$progress%"
                    } catch (ignored: Exception) {
                    }
                }
                sb.append(template.name).append(": ").append(displayValue)
                count++
                if (count >= MAX_FIELDS) break
            }
            return if (sb.isNotEmpty()) sb.toString() else null
        } catch (e: Exception) {
            return null
        }
    }
}