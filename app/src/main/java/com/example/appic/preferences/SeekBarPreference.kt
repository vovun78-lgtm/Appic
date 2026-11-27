package com.example.appic.preferences

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.TypedValue
import android.widget.SeekBar
import android.widget.SeekBar.OnSeekBarChangeListener
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.example.appic.R
import com.example.appic.utils.ThemeHelper

class SeekBarPreference : Preference, OnSeekBarChangeListener {
    private var minValue = 0
    private var maxValue = 100
    private var currentValue = 0
    private var valueTextView: TextView? = null
    private var seekBar: SeekBar? = null
    private var isUpdating = false

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs) {
        init(attrs)
    }

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(
        context,
        attrs,
        defStyleAttr
    ) {
        init(attrs)
    }

    private fun init(attrs: AttributeSet?) {
        setLayoutResource(R.layout.preference_seekbar)
        if (attrs != null) {
            val a = getContext().obtainStyledAttributes(attrs, R.styleable.SeekBarPreference)
            try {
                minValue = a.getInt(R.styleable.SeekBarPreference_minValue, 0)
                maxValue = a.getInt(R.styleable.SeekBarPreference_maxValue, 100)
            } finally {
                a.recycle()
            }
        }
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        seekBar = holder.findViewById(R.id.seekbar) as SeekBar?
        valueTextView = holder.findViewById(R.id.value_text) as TextView?

        if (valueTextView != null) {
            valueTextView!!.setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                ThemeHelper.getTextSizeBodySp(getContext())
            )
        }

        if (seekBar != null) {
            seekBar!!.setMax(maxValue - minValue)
            seekBar!!.setProgress(currentValue - minValue)
            seekBar!!.setOnSeekBarChangeListener(this)
        }
        updateValueDisplaySilent(currentValue)
    }

    override fun onSetInitialValue(defaultValue: Any?) {
        var saved: String? = null
        try {
            saved = getPersistedString(null)
        } catch (e: ClassCastException) {
            // Значение сохранено как int в старой версии — миграция
            try {
                val oldValue = getPersistedInt(minValue)
                saved = oldValue.toString()
                persistString(saved)
            } catch (ignored: Exception) {
                saved = null
            }
        }
        if (saved != null) {
            try {
                currentValue = saved.toInt()
            } catch (ignored: NumberFormatException) {
            }
        } else if (defaultValue != null) {
            try {
                currentValue = defaultValue.toString().toInt()
            } catch (ignored: NumberFormatException) {
            }
        } else {
            currentValue = minValue
        }
    }

    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
        if (isUpdating) return
        currentValue = minValue + progress
        updateValueDisplaySilent(currentValue)
        if (fromUser) {
            persistString(currentValue.toString())
            Handler(Looper.getMainLooper()).post(Runnable {
                isUpdating = true
                setSummary(currentValue.toString() + " dp")
                isUpdating = false
            })
            callChangeListener(currentValue)
        }
    }

    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
    override fun onStopTrackingTouch(seekBar: SeekBar?) {}

    private fun updateValueDisplaySilent(value: Int) {
        if (valueTextView != null) valueTextView!!.setText(value.toString() + " dp")
    }

    fun setCurrentValue(value: Int) {
        currentValue = value
        persistString(value.toString())
    }
}