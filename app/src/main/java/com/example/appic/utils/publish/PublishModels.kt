package com.example.appic.utils.publish

import com.example.appic.database.models.Field
import com.example.appic.database.models.FieldTemplate
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DocType(val title: String, val ext: String, val mime: String) {
    HTML("Веб-страница", "html", "text/html"),
    PDF("PDF", "pdf", "application/pdf"),
    DOCX("Документ Word", "docx",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
}

enum class PageFormat(val title: String) {
    A4("Страница A4"),
    STORY("Сторис — экран смартфона")
}

class PublishOptions(
    val docType: DocType,
    val format: PageFormat,
    val includeMedia: Boolean,
    val allPhotos: Boolean,
    val selectedPaths: MutableList<String>
)

/** Один абзац документа. label != null → строка «Название: значение». */
class PublishBlock(val label: String?, val text: String)

class PublishContent(
    val title: String,
    val body: String,
    val blocks: MutableList<PublishBlock>
)

object PublishContentBuilder {

    fun build(field: Field, templates: List<FieldTemplate>): PublishContent {
        val title = field.title?.trim().orEmpty().ifEmpty { "Без заголовка" }
        val body = field.text?.trim().orEmpty()
        val blocks = mutableListOf<PublishBlock>()

        if (field.createdAt > 0) {
            val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
            blocks.add(PublishBlock("Дата создания", fmt.format(Date(field.createdAt))))
        }

        val values = parseValues(field.customValues)
        for (t in templates.sortedBy { it.sortOrder }) {
            val raw = values[t.id.toString()]?.trim().orEmpty()
            if (raw.isEmpty()) continue
            val name = t.name?.trim().orEmpty().ifEmpty { "Поле" }
            blocks.add(PublishBlock(name, display(raw, t.type)))
        }
        return PublishContent(title, body, blocks)
    }

    private fun parseValues(json: String?): Map<String, String> {
        if (json.isNullOrBlank() || json.trim() == "{}") return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, String>>() {}.type
            Gson().fromJson<Map<String, String>>(json, type) ?: emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun display(raw: String, type: String?): String = when (type) {
        "CHECKBOX" -> if (raw == "true") "Да" else "Нет"
        "PROGRESS" -> {
            val p = raw.toFloatOrNull()?.toInt() ?: 0
            "$p%"
        }
        "RATING" -> {
            val r = raw.toFloatOrNull() ?: 0f
            val sb = StringBuilder()
            for (i in 1..5) sb.append(if (i <= r) '★' else '☆')
            sb.toString()
        }
        else -> raw
    }
}