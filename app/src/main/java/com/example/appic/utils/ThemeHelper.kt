package com.example.appic.utils

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.MarginLayoutParams
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import com.example.appic.R
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputLayout
import kotlin.math.max

object ThemeHelper {
    private const val TAG = "ThemeHelper"

    const val KEY_TEXT_SIZE_TITLE: String = "text_size_title"
    const val KEY_TEXT_SIZE_BODY: String = "text_size_body"
    const val KEY_TEXT_SIZE_INPUT: String = "text_size_input"
    const val KEY_TOOLBAR_TEXT_SIZE: String = "toolbar_text_size"
    const val KEY_CARD_MARGIN: String = "card_margin"
    const val KEY_CARD_PADDING: String = "card_padding"
    const val KEY_CARD_CORNER_RADIUS: String = "card_corner_radius"
    const val KEY_CARD_ELEVATION: String = "card_elevation"

    const val KEY_DARK_MODE: String = "dark_mode"
    const val KEY_COLOR_THEME: String = "color_theme"

    const val DARK_MODE_LIGHT: Int = 0
    const val DARK_MODE_DARK: Int = 1
    const val DARK_MODE_SYSTEM: Int = 2

    private const val DEFAULT_TEXT_SIZE_TITLE = "18"
    private const val DEFAULT_TEXT_SIZE_BODY = "14"
    private const val DEFAULT_TEXT_SIZE_INPUT = "16"
    private const val DEFAULT_TOOLBAR_TEXT_SIZE = "20"
    private const val DEFAULT_CARD_MARGIN = "8"
    private const val DEFAULT_CARD_PADDING = "12"
    private const val DEFAULT_CARD_CORNER_RADIUS = "8"
    private const val DEFAULT_CARD_ELEVATION = "2"

    private fun getPrefs(context: Context): SharedPreferences? {
        return PreferenceManager.getDefaultSharedPreferences(context)
    }

    private fun getStringSafe(context: Context, key: String?, defaultValue: String): String {
        try {
            val raw: Any? = getPrefs(context)!!.getAll().get(key)
            if (raw == null) return defaultValue
            if (raw is String) return raw
            return raw.toString()
        } catch (e: Exception) {
            Log.w(TAG, "getStringSafe failed for key=" + key, e)
            return defaultValue
        }
    }

    fun migrateLegacyPrefs(context: Context?) {
        // No-op: приложение новое, миграция не требуется.
        // Метод оставлен для обратной совместимости вызовов из SettingsFragment.
    }

    // ======================== ЦВЕТОВЫЕ ТЕМЫ ========================
    fun getColorTheme(context: Context): String {
        return getPrefs(context)!!.getString(KEY_COLOR_THEME, "default")!!
    }

    fun setColorTheme(context: Context, theme: String?) {
        getPrefs(context)!!.edit().putString(KEY_COLOR_THEME, theme).apply()
    }

    fun getThemeResId(context: Context): Int {
        val theme = getColorTheme(context)
        when (theme) {
            "orange" -> return R.style.AppTheme_Orange
            "space" -> return R.style.AppTheme_Space
            "summer" -> return R.style.AppTheme_Summer
            "autumn" -> return R.style.AppTheme_Autumn
            "festival" -> return R.style.AppTheme_Festival
            else -> return R.style.AppTheme
        }
    }

    // ======================== ЧТЕНИЕ ЦВЕТОВ ИЗ ТЕМЫ ========================
    fun getThemeColor(context: Context, attrResId: Int): Int {
        val typedValue = TypedValue()
        if (context.getTheme().resolveAttribute(attrResId, typedValue, true)) {
            if (typedValue.type >= TypedValue.TYPE_FIRST_COLOR_INT && typedValue.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return typedValue.data
            }
            if (typedValue.resourceId != 0) {
                return ContextCompat.getColor(context, typedValue.resourceId)
            }
        }
        return 0
    }

    // ======================== ГЕТТЕРЫ РАЗМЕРОВ ========================
    fun getTextSizeTitleSp(context: Context): Float {
        return parseFloat(getStringSafe(context, KEY_TEXT_SIZE_TITLE, DEFAULT_TEXT_SIZE_TITLE), 18f)
    }

    fun getTextSizeBodySp(context: Context): Float {
        return parseFloat(getStringSafe(context, KEY_TEXT_SIZE_BODY, DEFAULT_TEXT_SIZE_BODY), 14f)
    }

    fun getTextSizeInputSp(context: Context): Float {
        return parseFloat(getStringSafe(context, KEY_TEXT_SIZE_INPUT, DEFAULT_TEXT_SIZE_INPUT), 16f)
    }

    fun getToolbarTextSizeSp(context: Context): Float {
        return parseFloat(
            getStringSafe(context, KEY_TOOLBAR_TEXT_SIZE, DEFAULT_TOOLBAR_TEXT_SIZE),
            20f
        )
    }

    fun getCardMarginPx(context: Context): Int {
        return dpToPx(
            context,
            parseInt(getStringSafe(context, KEY_CARD_MARGIN, DEFAULT_CARD_MARGIN), 8)
        )
    }

    fun getCardPaddingPx(context: Context): Int {
        return dpToPx(
            context,
            parseInt(getStringSafe(context, KEY_CARD_PADDING, DEFAULT_CARD_PADDING), 12)
        )
    }

    fun getCardCornerRadiusPx(context: Context): Int {
        return dpToPx(
            context,
            parseInt(getStringSafe(context, KEY_CARD_CORNER_RADIUS, DEFAULT_CARD_CORNER_RADIUS), 8)
        )
    }

    fun getCardElevationPx(context: Context): Int {
        return dpToPx(
            context,
            parseInt(getStringSafe(context, KEY_CARD_ELEVATION, DEFAULT_CARD_ELEVATION), 2)
        )
    }

    // ======================== РЕЖИМ ТЕМЫ ========================
    fun getDarkMode(context: Context): Int {
        val raw = getStringSafe(context, KEY_DARK_MODE, DARK_MODE_LIGHT.toString())
        try {
            return raw.toInt()
        } catch (e: NumberFormatException) {
            return DARK_MODE_LIGHT
        }
    }

    fun isDarkMode(context: Context): Boolean {
        val mode = getDarkMode(context)
        if (mode == DARK_MODE_SYSTEM) {
            val nightMode = context.getResources()
                .getConfiguration().uiMode and Configuration.UI_MODE_NIGHT_MASK
            return nightMode == Configuration.UI_MODE_NIGHT_YES
        }
        return mode == DARK_MODE_DARK
    }

    fun setDarkMode(context: Context, mode: Int) {
        // ИСПРАВЛЕНО: apply() вместо commit() — не блокируем UI-поток диском
        getPrefs(context)!!.edit().putString(KEY_DARK_MODE, mode.toString()).apply()
        when (mode) {
            DARK_MODE_LIGHT -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            DARK_MODE_DARK -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            DARK_MODE_SYSTEM -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }
    }

    fun resetToDefaults(context: Context) {
        val editor = getPrefs(context)!!.edit()
        editor.putString(KEY_TEXT_SIZE_TITLE, DEFAULT_TEXT_SIZE_TITLE)
        editor.putString(KEY_TEXT_SIZE_BODY, DEFAULT_TEXT_SIZE_BODY)
        editor.putString(KEY_TEXT_SIZE_INPUT, DEFAULT_TEXT_SIZE_INPUT)
        editor.putString(KEY_TOOLBAR_TEXT_SIZE, DEFAULT_TOOLBAR_TEXT_SIZE)
        editor.putString(KEY_CARD_MARGIN, DEFAULT_CARD_MARGIN)
        editor.putString(KEY_CARD_PADDING, DEFAULT_CARD_PADDING)
        editor.putString(KEY_CARD_CORNER_RADIUS, DEFAULT_CARD_CORNER_RADIUS)
        editor.putString(KEY_CARD_ELEVATION, DEFAULT_CARD_ELEVATION)
        editor.putString(KEY_COLOR_THEME, "default")
        editor.apply()

        setDarkMode(context, DARK_MODE_LIGHT)
    }

    // ======================== ПРИМЕНЕНИЕ К VIEW ========================
    fun applyToTextViewPrimary(textView: TextView?) {
        if (textView == null) return
        val ctx = textView.getContext()
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, getTextSizeTitleSp(ctx))
        textView.setTextColor(getThemeColor(ctx, R.attr.textPrimaryColor))
    }

    fun applyToTextViewSecondary(textView: TextView?) {
        if (textView == null) return
        val ctx = textView.getContext()
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, getTextSizeBodySp(ctx))
        textView.setTextColor(getThemeColor(ctx, R.attr.textSecondaryColor))
    }

    fun applyToEditText(editText: EditText?) {
        if (editText == null) return
        val context = editText.getContext()
        editText.setTextSize(TypedValue.COMPLEX_UNIT_SP, getTextSizeInputSp(context))
        editText.setTextColor(getThemeColor(context, R.attr.inputTextColor))
    }

    fun applyToInputView(view: View?) {
        if (view == null) return
        val ctx = view.getContext()
        val sp = getTextSizeInputSp(ctx)

        if (view is TextInputLayout) {
            val til = view
            val et = til.getEditText()
            if (et != null) {
                et.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            }
            val helper =
                til.findViewById<TextView?>(com.google.android.material.R.id.textinput_helper_text)
            if (helper != null) {
                helper.setTextSize(TypedValue.COMPLEX_UNIT_SP, max(10f, sp - 4f))
            }
            val error =
                til.findViewById<TextView?>(com.google.android.material.R.id.textinput_error)
            if (error != null) {
                error.setTextSize(TypedValue.COMPLEX_UNIT_SP, max(10f, sp - 4f))
            }
        } else if (view is TextView) {
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        }
    }

    fun applyToMaterialCardView(cardView: MaterialCardView?, isGroup: Boolean) {
        if (cardView == null) return
        val ctx = cardView.getContext()
        cardView.setRadius(getCardCornerRadiusPx(ctx).toFloat())
        cardView.setCardElevation(getCardElevationPx(ctx).toFloat())
        if (isGroup) {
            cardView.setCardBackgroundColor(getThemeColor(ctx, R.attr.colorGroupBackground))
        } else {
            cardView.setCardBackgroundColor(getThemeColor(ctx, R.attr.cardBackground))
        }
        if (cardView.getLayoutParams() is MarginLayoutParams) {
            val params = cardView.getLayoutParams() as MarginLayoutParams
            val margin = getCardMarginPx(ctx)
            params.setMargins(margin, margin, margin, margin)
            cardView.setLayoutParams(params)
        }
    }

    fun applyCardPadding(contentView: View?) {
        if (contentView == null) return
        val padding = getCardPaddingPx(contentView.getContext())
        contentView.setPadding(padding, padding, padding, padding)
    }

    fun applyToToolbar(toolbar: Toolbar?) {
        if (toolbar == null) return
        val ctx = toolbar.getContext()
        val textSize = getToolbarTextSizeSp(ctx)
        for (i in 0..<toolbar.getChildCount()) {
            val child = toolbar.getChildAt(i)
            if (child is TextView) {
                child.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
                break
            }
        }
    }

    // ======================== УТИЛИТЫ ========================
    private fun parseInt(value: String, def: Int): Int {
        try {
            return value.toInt()
        } catch (e: Exception) {
            return def
        }
    }

    private fun parseFloat(value: String, def: Float): Float {
        try {
            return value.toFloat()
        } catch (e: Exception) {
            return def
        }
    }

    private fun dpToPx(context: Context, dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, dp.toFloat(),
            context.getResources().getDisplayMetrics()
        ).toInt()
    }
}