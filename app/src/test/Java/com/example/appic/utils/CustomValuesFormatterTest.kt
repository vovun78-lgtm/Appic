package com.example.appic.utils

import com.example.appic.database.models.FieldTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CustomValuesFormatterTest {

    private fun template(
        id: Int,
        name: String,
        type: String
    ): FieldTemplate = FieldTemplate(id, name, type, "[]", false, 0, false)

    private val status = template(1, "Статус", "TEXT")
    private val rating = template(2, "Оценка", "RATING")
    private val progress = template(3, "Прогресс", "PROGRESS")
    private val flag = template(4, "Выполнено", "CHECKBOX")

    @Test
    fun nullJsonReturnsNull() {
        assertNull(CustomValuesFormatter.format(null, mutableListOf(status)))
    }

    @Test
    fun emptyJsonReturnsNull() {
        assertNull(CustomValuesFormatter.format("{}", mutableListOf(status)))
    }

    @Test
    fun noTemplatesReturnsNull() {
        assertNull(CustomValuesFormatter.format("{\"1\":\"Готово\"}", mutableListOf()))
    }

    @Test
    fun textFieldIsFormatted() {
        val result = CustomValuesFormatter.format(
            "{\"1\":\"Готово\"}", mutableListOf(status)
        )
        assertEquals("Статус: Готово", result)
    }

    @Test
    fun ratingBecomesStars() {
        val result = CustomValuesFormatter.format(
            "{\"2\":\"4\"}", mutableListOf(rating)
        )
        assertEquals("Оценка: ★★★★☆", result)
    }

    @Test
    fun zeroRatingIsSkipped() {
        assertNull(CustomValuesFormatter.format("{\"2\":\"0\"}", mutableListOf(rating)))
    }

    @Test
    fun progressBecomesPercent() {
        val result = CustomValuesFormatter.format(
            "{\"3\":\"75\"}", mutableListOf(progress)
        )
        assertEquals("Прогресс: 75%", result)
    }

    @Test
    fun zeroProgressIsSkipped() {
        assertNull(CustomValuesFormatter.format("{\"3\":\"0\"}", mutableListOf(progress)))
    }

    @Test
    fun uncheckedBoxIsSkipped() {
        assertNull(CustomValuesFormatter.format("{\"4\":\"false\"}", mutableListOf(flag)))
    }

    @Test
    fun emptyValueIsSkipped() {
        assertNull(CustomValuesFormatter.format("{\"1\":\"   \"}", mutableListOf(status)))
    }

    @Test
    fun onlyFirstTwoFieldsAreShown() {
        val result = CustomValuesFormatter.format(
            "{\"1\":\"Готово\",\"2\":\"4\",\"3\":\"75\"}",
            mutableListOf(status, rating, progress)
        )
        assertEquals("Статус: Готово · Оценка: ★★★★☆", result)
    }

    @Test
    fun brokenJsonDoesNotCrash() {
        assertNull(CustomValuesFormatter.format("[[[", mutableListOf(status)))
    }

    @Test
    fun unknownTemplateIdIsIgnored() {
        assertNull(CustomValuesFormatter.format("{\"99\":\"Что-то\"}", mutableListOf(status)))
    }
}