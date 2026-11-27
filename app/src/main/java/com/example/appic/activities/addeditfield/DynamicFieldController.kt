package com.example.appic.activities.addeditfield

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.DatePickerDialog.OnDateSetListener
import android.app.TimePickerDialog
import android.app.TimePickerDialog.OnTimeSetListener
import android.content.Context
import android.content.DialogInterface
import android.content.DialogInterface.OnMultiChoiceClickListener
import android.text.InputType
import android.text.TextUtils
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.DatePicker
import android.widget.LinearLayout
import android.widget.RatingBar
import android.widget.TextView
import android.widget.TimePicker
import com.example.appic.R
import com.example.appic.database.models.FieldTemplate
import com.example.appic.utils.TermsHelper
import com.example.appic.utils.TextCapitalizer
import com.example.appic.utils.ThemeHelper
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Arrays
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DynamicFieldController(
    private val context: Context,
    private val systemContainer: LinearLayout,
    private val dynamicContainer: LinearLayout,
    val titleType: String?,
    val contentType: String?
) {
    interface ValidationListener {
        fun onValidationError(message: String?)
    }

    val templates: MutableList<FieldTemplate> = ArrayList()
    private val dynamicViews: MutableMap<String?, View?> = HashMap()
    // ИСПРАВЛЕНО: состояние MULTISELECT хранится здесь, чтобы восстанавливать checkedItems
    private val multiselectStates: MutableMap<View?, MultiselectState?> = HashMap()
    private var titleView: View? = null
    private var contentView: View? = null

    private class MultiselectState(options: Array<String?>) {
        val options: Array<String?>?
        val checked: BooleanArray

        init {
            this.options = options
            this.checked = BooleanArray(options.size)
        }
    }

    // ✅ ИСПРАВЛЕНО: параметр теперь List<FieldTemplate?>? + filterNotNull()
    fun setTemplates(list: List<FieldTemplate?>?) {
        templates.clear()
        list?.filterNotNull()?.let { templates.addAll(it) }
    }

    fun getTitleView(): View {
        return titleView!!
    }

    fun getContentView(): View {
        return contentView!!
    }

    fun build(
        titleHint: String?, contentHint: String?,
        titleOptions: String?, contentOptions: String?,
        titleAutoFill: Boolean, contentAutoFill: Boolean,
        isNewField: Boolean
    ) {
        buildSystem(
            titleHint,
            contentHint,
            titleOptions,
            contentOptions,
            titleAutoFill,
            contentAutoFill,
            isNewField
        )
        buildDynamic(isNewField)
    }

    private fun buildSystem(
        titleHint: String?, contentHint: String?,
        titleOptions: String?, contentOptions: String?,
        titleAutoFill: Boolean, contentAutoFill: Boolean,
        isNewField: Boolean
    ) {
        systemContainer.removeAllViews()
        multiselectStates.clear()
        titleView = createInputView(titleType, titleHint, titleOptions, titleAutoFill, isNewField)
        if (titleView != null) {
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(12)
            titleView!!.setLayoutParams(lp)
            systemContainer.addView(titleView)
        }
        contentView =
            createInputView(contentType, contentHint, contentOptions, contentAutoFill, isNewField)
        if (contentView != null) {
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(12)
            contentView!!.setLayoutParams(lp)
            systemContainer.addView(contentView)
        }
    }

    private fun buildDynamic(isNewField: Boolean) {
        dynamicContainer.removeAllViews()
        dynamicViews.clear()
        if (templates.isEmpty()) return
        for (template in templates) {
            val type = template.type
            val label = (template.name
                    + (if (template.isRequired && "CHECKBOX" != type) " *" else ""))
            val fieldView = createInputView(
                type,
                label,
                template.options,
                template.isAutoFill,
                isNewField
            )
            if (fieldView != null) {
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = dp(12)
                fieldView.setLayoutParams(lp)
                dynamicContainer.addView(fieldView)
                dynamicViews.put(template.id.toString(), fieldView)
            }
        }
    }

    private fun dp(value: Int): Int {
        return (value * context.getResources().getDisplayMetrics().density).toInt()
    }

    private fun createInputView(
        type: String?, label: String?, optionsJson: String?,
        isAutoFill: Boolean, isNewField: Boolean
    ): View {
        if ("CHECKBOX" == type) {
            val til = LayoutInflater.from(context)
                .inflate(
                    R.layout.dynamic_checkbox_field,
                    dynamicContainer,
                    false
                ) as TextInputLayout
            val cb = til.findViewById<MaterialCheckBox?>(R.id.checkbox_input)
            if (cb != null) {
                cb.setText(label)
                ThemeHelper.applyToInputView(cb)
            }
            return til
        } else if ("DROPDOWN" == type) {
            val til = LayoutInflater.from(context)
                .inflate(
                    R.layout.dynamic_dropdown_field,
                    dynamicContainer,
                    false
                ) as TextInputLayout
            til.setHint(label)
            val autoComplete = til.findViewById<MaterialAutoCompleteTextView?>(R.id.dropdown_input)
            if (autoComplete != null) {
                try {
                    val listType = object : TypeToken<MutableList<String?>?>() {}.getType()
                    val options = Gson().fromJson<MutableList<String?>?>(optionsJson, listType)
                    if (options != null && !options.isEmpty()) {
                        autoComplete.setAdapter<ArrayAdapter<String?>?>(
                            ArrayAdapter<String?>(
                                context,
                                android.R.layout.simple_list_item_1, options
                            )
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error parsing dropdown options", e)
                }
            }
            ThemeHelper.applyToInputView(til)
            return til
        } else if ("MULTISELECT" == type) {
            val til = LayoutInflater.from(context)
                .inflate(
                    R.layout.dynamic_multiselect_field,
                    dynamicContainer,
                    false
                ) as TextInputLayout
            til.setHint(label)
            val autoComplete =
                til.findViewById<MaterialAutoCompleteTextView?>(R.id.multiselect_input)
            if (autoComplete != null) {
                try {
                    val listType = object : TypeToken<MutableList<String?>?>() {}.getType()
                    val options = Gson().fromJson<MutableList<String?>?>(optionsJson, listType)
                    if (options != null && !options.isEmpty()) {
                        val optionsArray = options.toTypedArray<String?>()
                        // ИСПРАВЛЕНО: состояние хранится в MultiselectState, а не в локальном массиве
                        val state = MultiselectState(optionsArray)
                        multiselectStates.put(autoComplete, state)
                        autoComplete.setOnClickListener(View.OnClickListener { v: View? ->
                            AlertDialog.Builder(context)
                                .setTitle(label)
                                .setMultiChoiceItems(
                                    state.options, state.checked,
                                    OnMultiChoiceClickListener { dialog: DialogInterface?, which: Int, isChecked: Boolean ->
                                        state.checked[which] = isChecked
                                    })
                                .setPositiveButton(
                                    R.string.ok,
                                    DialogInterface.OnClickListener { dialog: DialogInterface?, which: Int ->
                                        val selected: MutableList<String?> = ArrayList<String?>()
                                        for (i in state.options!!.indices) {
                                            if (state.checked[i]) selected.add(state.options[i])
                                        }
                                        autoComplete.setText(TextUtils.join(", ", selected), false)
                                    })
                                .setNegativeButton(R.string.cancel, null)
                                .show()
                        })
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error parsing multiselect options", e)
                }
            }
            ThemeHelper.applyToInputView(til)
            return til
        } else if ("RATING" == type) {
            val til = LayoutInflater.from(context)
                .inflate(R.layout.dynamic_rating_field, dynamicContainer, false) as TextInputLayout
            val labelView = til.findViewById<TextView?>(R.id.rating_label)
            if (labelView != null) labelView.setText(label)
            return til
        } else if ("PROGRESS" == type) {
            val til = LayoutInflater.from(context)
                .inflate(
                    R.layout.dynamic_progress_field,
                    dynamicContainer,
                    false
                ) as TextInputLayout
            val labelView = til.findViewById<TextView?>(R.id.progress_label)
            if (labelView != null) labelView.setText(label)
            return til
        } else {
            val til = LayoutInflater.from(context)
                .inflate(R.layout.dynamic_text_field, dynamicContainer, false) as TextInputLayout
            til.setHint(label)
            val et = til.findViewById<TextInputEditText?>(R.id.text_input)
            if (et != null) {
                if ("NUMBER" == type) {
                    et.setInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
                } else if ("DATE" == type) {
                    et.setFocusable(false)
                    et.setClickable(true)
                    et.setOnClickListener(View.OnClickListener { v: View? ->
                        showDatePicker(
                            et,
                            til
                        )
                    })
                    if (isAutoFill && isNewField) {
                        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
                        et.setText(sdf.format(Date()))
                    }
                } else if ("DATETIME" == type) {
                    et.setFocusable(false)
                    et.setClickable(true)
                    et.setOnClickListener(View.OnClickListener { v: View? ->
                        showDateTimePicker(
                            et,
                            til
                        )
                    })
                    if (isAutoFill && isNewField) {
                        val sdf = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                        et.setText(sdf.format(Date()))
                    }
                } else if ("URL" == type) {
                    et.setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
                } else if ("EMAIL" == type) {
                    et.setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
                } else if ("PHONE" == type) {
                    et.setInputType(InputType.TYPE_CLASS_PHONE)
                } else if ("TEXT" == type) {
                    TextCapitalizer.apply(et)
                }
            }
            ThemeHelper.applyToInputView(til)
            return til
        }
    }

    private fun showDatePicker(et: TextInputEditText, til: TextInputLayout) {
        val cal = Calendar.getInstance()
        try {
            val current = et.getText().toString()
            if (!TextUtils.isEmpty(current)) {
                val parsed = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).parse(current)
                if (parsed != null) cal.setTime(parsed)
            }
        } catch (ignored: Exception) {
        }
        DatePickerDialog(
            context,
            OnDateSetListener { view: DatePicker?, year: Int, month: Int, day: Int ->
                val selected = Calendar.getInstance()
                selected.set(year, month, day)
                et.setText(
                    SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
                        .format(selected.getTime())
                )
                til.setHintEnabled(false)
                til.setHintEnabled(true)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun showDateTimePicker(et: TextInputEditText, til: TextInputLayout) {
        val cal = Calendar.getInstance()
        try {
            val current = et.getText().toString()
            if (!TextUtils.isEmpty(current)) {
                val parsed =
                    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).parse(current)
                if (parsed != null) cal.setTime(parsed)
            }
        } catch (ignored: Exception) {
        }
        val finalCal = cal
        DatePickerDialog(
            context,
            OnDateSetListener { view: DatePicker?, year: Int, month: Int, day: Int ->
                val selected = Calendar.getInstance()
                selected.set(year, month, day)
                TimePickerDialog(
                    context,
                    OnTimeSetListener { tv: TimePicker?, hour: Int, minute: Int ->
                        selected.set(Calendar.HOUR_OF_DAY, hour)
                        selected.set(Calendar.MINUTE, minute)
                        et.setText(
                            SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                                .format(selected.getTime())
                        )
                        til.setHintEnabled(false)
                        til.setHintEnabled(true)
                    },
                    finalCal.get(Calendar.HOUR_OF_DAY),
                    finalCal.get(Calendar.MINUTE),
                    true
                ).show()
            },
            finalCal.get(Calendar.YEAR),
            finalCal.get(Calendar.MONTH),
            finalCal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun extractFromView(view: View?): String {
        if (view is TextInputLayout) {
            val til = view
            val inner = til.getEditText()
            if (inner is MaterialAutoCompleteTextView) {
                return inner.getText().toString()
            } else if (inner != null) {
                return inner.getText().toString()
            } else {
                val cb = til.findViewById<MaterialCheckBox?>(R.id.checkbox_input)
                if (cb != null) return cb.isChecked().toString()
                val ratingBar = til.findViewById<RatingBar?>(R.id.rating_bar)
                if (ratingBar != null) return ratingBar.getRating().toString()
                val slider = til.findViewById<Slider?>(R.id.progress_slider)
                if (slider != null) return slider.getValue().toInt().toString()
            }
        }
        return ""
    }

    fun setValueToView(view: View?, value: String?) {
        if (value == null || view == null) return
        if (view is TextInputLayout) {
            val til = view
            val inner = til.getEditText()
            if (inner is MaterialAutoCompleteTextView) {
                try {
                    inner.setText(value, false)
                } catch (ignored: Exception) {
                }
                // ИСПРАВЛЕНО: восстанавливаем checkedItems для MULTISELECT
                val state = multiselectStates.get(inner)
                if (state != null) {
                    Arrays.fill(state.checked, false)
                    if (!TextUtils.isEmpty(value)) {
                        for (s in value.split(",".toRegex()).dropLastWhile { it.isEmpty() }
                            .toTypedArray()) {
                            val trimmed = s.trim { it <= ' ' }
                            if (trimmed.isEmpty()) continue
                            for (i in state.options!!.indices) {
                                if (state.options[i] == trimmed) {
                                    state.checked[i] = true
                                    break
                                }
                            }
                        }
                    }
                }
            } else if (inner != null) {
                try {
                    inner.setText(value)
                } catch (ignored: Exception) {
                }
            } else {
                val cb = til.findViewById<MaterialCheckBox?>(R.id.checkbox_input)
                if (cb != null) {
                    cb.setChecked("true".equals(value, ignoreCase = true))
                    return
                }
                val rb = til.findViewById<RatingBar?>(R.id.rating_bar)
                if (rb != null) {
                    try {
                        rb.setRating(value.toFloat())
                    } catch (ignored: Exception) {
                    }
                    return
                }
                val sl = til.findViewById<Slider?>(R.id.progress_slider)
                if (sl != null) {
                    try {
                        sl.setValue(value.toFloat())
                    } catch (ignored: Exception) {
                    }
                }
            }
        }
    }

    fun populateSystemValues(titleValue: String?, contentValue: String?) {
        if (titleValue != null) setValueToView(titleView, titleValue)
        if (contentValue != null) setValueToView(contentView, contentValue)
    }

    fun populateDynamicValues(json: String?) {
        if (TextUtils.isEmpty(json)) return
        try {
            val mapType = object : TypeToken<MutableMap<String?, String?>?>() {}.getType()
            val values = Gson().fromJson<MutableMap<String?, String?>?>(json, mapType)
            if (values == null) return
            for (template in templates) {
                val key = template.id.toString()
                val value = values.get(key)
                if (value == null) continue
                setValueToView(dynamicViews.get(key), value)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing custom values", e)
        }
    }

    val titleValue: String
        get() = extractFromView(titleView)
    val contentValue: String
        get() = extractFromView(contentView)

    fun gatherCustomValues(): String? {
        val values: MutableMap<String?, String?> = HashMap()
        for (template in templates) {
            val key = template.id.toString()
            values.put(key, extractFromView(dynamicViews.get(key)))
        }
        return Gson().toJson(values)
    }

    fun validate(listener: ValidationListener): Boolean {
        val titleVal = this.titleValue
        if ("CHECKBOX" != titleType && TextUtils.isEmpty(titleVal)) {
            listener.onValidationError(
                context.getString(
                    R.string.validation_fill_title,
                    TermsHelper.getFieldSingle(context)
                )
            )
            return false
        }
        for (template in templates) {
            if (!template.isRequired) continue
            val type = template.type
            val key = template.id.toString()
            val `val` = extractFromView(dynamicViews.get(key))
            if ("CHECKBOX" == type) {
                if (!"true".equals(`val`, ignoreCase = true)) {
                    listener.onValidationError(
                        context.getString(
                            R.string.validation_check_box,
                            template.name
                        )
                    )
                    return false
                }
                continue
            }
            if ("RATING" == type) {
                var f: Float
                try {
                    f = `val`.toFloat()
                } catch (e: Exception) {
                    f = 0f
                }
                if (f <= 0f) {
                    listener.onValidationError(
                        context.getString(
                            R.string.validation_set_rating,
                            template.name
                        )
                    )
                    return false
                }
                continue
            }
            if ("PROGRESS" == type) {
                var p: Int
                try {
                    p = `val`.toInt()
                } catch (e: Exception) {
                    p = 0
                }
                if (p <= 0) {
                    listener.onValidationError(
                        context.getString(
                            R.string.validation_set_progress,
                            template.name
                        )
                    )
                    return false
                }
                continue
            }
            if (TextUtils.isEmpty(`val`)) {
                listener.onValidationError(
                    context.getString(
                        R.string.validation_fill_required,
                        template.name
                    )
                )
                return false
            }
        }
        return true
    }

    fun refreshInputSizes() {
        refreshContainer(systemContainer)
        refreshContainer(dynamicContainer)
    }

    private fun refreshContainer(parent: ViewGroup) {
        for (i in 0 until parent.getChildCount()) {
            val child = parent.getChildAt(i)
            if (child is TextInputLayout) {
                ThemeHelper.applyToInputView(child)
                val cb = child.findViewById<MaterialCheckBox?>(R.id.checkbox_input)
                if (cb != null) ThemeHelper.applyToInputView(cb)
            }
        }
    }

    companion object {
        private const val TAG = "DynamicFieldController"
    }
}