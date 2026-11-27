package com.example.appic.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager

object TermsHelper {

    private const val KEY_APP_NAME = "term_app_name"
    private const val KEY_TERM_MACHINE_SINGLE = "term_machine_single"
    private const val KEY_TERM_MACHINE_PLURAL = "term_machine_plural"
    private const val KEY_TERM_FIELD_SINGLE = "term_field_single"
    private const val KEY_TERM_FIELD_PLURAL = "term_field_plural"
    private const val KEY_ONBOARDING_DONE = "onboarding_done"
    private const val KEY_TITLE_TYPE = "term_title_type"
    private const val KEY_TITLE_OPTIONS = "term_title_options"
    private const val KEY_TITLE_AUTO_FILL = "term_title_auto_fill"
    private const val KEY_CONTENT_TYPE = "term_content_type"
    private const val KEY_CONTENT_OPTIONS = "term_content_options"
    private const val KEY_CONTENT_AUTO_FILL = "term_content_auto_fill"

    private const val DEFAULT_APP_NAME = "Приложение"
    private const val DEFAULT_MACHINE_SINGLE = "Объект"
    private const val DEFAULT_MACHINE_PLURAL = "Объекты"
    private const val DEFAULT_FIELD_SINGLE = "Запись"
    private const val DEFAULT_FIELD_PLURAL = "Записи"

    // ✅ ИСПРАВЛЕНИЕ: getPrefs теперь возвращает non-null SharedPreferences
    // (PreferenceManager.getDefaultSharedPreferences никогда не возвращает null)
    private fun getPrefs(context: Context): SharedPreferences {
        return PreferenceManager.getDefaultSharedPreferences(context)
    }

    fun isOnboardingDone(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_ONBOARDING_DONE, false)
    }

    fun setOnboardingDone(context: Context) {
        getPrefs(context).edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
    }

    fun getAppName(context: Context): String {
        return getPrefs(context).getString(KEY_APP_NAME, DEFAULT_APP_NAME) ?: DEFAULT_APP_NAME
    }

    fun getMachineSingle(context: Context): String {
        return getPrefs(context)
            .getString(KEY_TERM_MACHINE_SINGLE, DEFAULT_MACHINE_SINGLE) ?: DEFAULT_MACHINE_SINGLE
    }

    fun getMachinePlural(context: Context): String {
        return getPrefs(context)
            .getString(KEY_TERM_MACHINE_PLURAL, DEFAULT_MACHINE_PLURAL) ?: DEFAULT_MACHINE_PLURAL
    }

    fun getFieldSingle(context: Context): String {
        return getPrefs(context)
            .getString(KEY_TERM_FIELD_SINGLE, DEFAULT_FIELD_SINGLE) ?: DEFAULT_FIELD_SINGLE
    }

    fun getFieldPlural(context: Context): String {
        return getPrefs(context)
            .getString(KEY_TERM_FIELD_PLURAL, DEFAULT_FIELD_PLURAL) ?: DEFAULT_FIELD_PLURAL
    }

    fun getTitleType(context: Context): String {
        return getPrefs(context).getString(KEY_TITLE_TYPE, "TEXT") ?: "TEXT"
    }

    fun getTitleOptions(context: Context): String {
        return getPrefs(context).getString(KEY_TITLE_OPTIONS, "[]") ?: "[]"
    }

    fun isTitleAutoFill(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_TITLE_AUTO_FILL, false)
    }

    fun getContentType(context: Context): String {
        return getPrefs(context).getString(KEY_CONTENT_TYPE, "TEXT") ?: "TEXT"
    }

    fun getContentOptions(context: Context): String {
        return getPrefs(context).getString(KEY_CONTENT_OPTIONS, "[]") ?: "[]"
    }

    fun isContentAutoFill(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_CONTENT_AUTO_FILL, false)
    }

    fun saveTerms(
        context: Context, appName: String?, machineSingle: String?, machinePlural: String?,
        fieldSingle: String?, fieldPlural: String?,
        titleType: String?, titleOptions: String?, titleAutoFill: Boolean,
        contentType: String?, contentOptions: String?, contentAutoFill: Boolean
    ) {
        getPrefs(context).edit()
            .putString(KEY_APP_NAME, appName)
            .putString(KEY_TERM_MACHINE_SINGLE, machineSingle)
            .putString(KEY_TERM_MACHINE_PLURAL, machinePlural)
            .putString(KEY_TERM_FIELD_SINGLE, fieldSingle)
            .putString(KEY_TERM_FIELD_PLURAL, fieldPlural)
            .putString(KEY_TITLE_TYPE, titleType)
            .putString(KEY_TITLE_OPTIONS, titleOptions)
            .putBoolean(KEY_TITLE_AUTO_FILL, titleAutoFill)
            .putString(KEY_CONTENT_TYPE, contentType)
            .putString(KEY_CONTENT_OPTIONS, contentOptions)
            .putBoolean(KEY_CONTENT_AUTO_FILL, contentAutoFill)
            .putBoolean(KEY_ONBOARDING_DONE, true)
            .apply()
    }
}