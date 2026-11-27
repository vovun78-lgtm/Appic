package com.example.appic.activities

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.widget.ViewFlipper
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.appic.R
import com.example.appic.database.DatabaseClient
import com.example.appic.database.models.FieldTemplate
import com.example.appic.utils.TermsHelper
import com.example.appic.utils.TextCapitalizer
import com.example.appic.utils.ThemeHelper
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Collections

/**
 * SetTextI18n — счётчики шагов и описания полей динамические.
 * NotifyDataSetChanged — полная перезагрузка списка шаблонов из БД.
 * ClickableViewAccessibility — touch-листенер только скрывает клавиатуру,
 *   клик по выпадающему списку обрабатывает сам MaterialAutoCompleteTextView.
 */
@SuppressLint("SetTextI18n", "NotifyDataSetChanged", "ClickableViewAccessibility")
class OnboardingActivity : AppCompatActivity() {

    private var currentStep = 0
    private var isEditMode = false
    private var isSaving = false
    private var viewFlipper: ViewFlipper? = null
    private var stepProgress: ProgressBar? = null
    private var tvStepCount: TextView? = null
    private var btnBack: Button? = null
    private var btnNext: Button? = null
    private var etMachineSingle: EditText? = null
    private var etMachinePlural: EditText? = null
    private var etFieldSingle: EditText? = null
    private var etFieldPlural: EditText? = null
    private var spinnerTitleType: MaterialAutoCompleteTextView? = null
    private var spinnerContentType: MaterialAutoCompleteTextView? = null
    private var tilTitleOptions: TextInputLayout? = null
    private var tilContentOptions: TextInputLayout? = null
    private var etTitleOptions: TextInputEditText? = null
    private var etContentOptions: TextInputEditText? = null
    private var cbTitleAutoFill: MaterialCheckBox? = null
    private var cbContentAutoFill: MaterialCheckBox? = null
    private var recyclerTemplates: RecyclerView? = null
    private var btnAddTemplate: Button? = null

    private val templates: MutableList<FieldTemplate?> = mutableListOf()
    private val originalTemplates: MutableList<FieldTemplate?> = mutableListOf()

    private var adapter: TemplateAdapter? = null
    private var itemTouchHelper: ItemTouchHelper? = null
    private var dbClient: DatabaseClient? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(ThemeHelper.getThemeResId(this))
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContentView(R.layout.activity_onboarding)

        dbClient = DatabaseClient.getInstance(this)
        isEditMode = TermsHelper.isOnboardingDone(this)

        viewFlipper = findViewById(R.id.view_flipper)
        stepProgress = findViewById(R.id.step_progress)
        tvStepCount = findViewById(R.id.tv_step_count)
        btnBack = findViewById(R.id.btn_back)
        btnNext = findViewById(R.id.btn_next)
        etMachineSingle = findViewById(R.id.et_machine_single)
        etMachinePlural = findViewById(R.id.et_machine_plural)
        etFieldSingle = findViewById(R.id.et_field_single)
        etFieldPlural = findViewById(R.id.et_field_plural)
        spinnerTitleType = findViewById(R.id.spinner_title_type)
        spinnerContentType = findViewById(R.id.spinner_content_type)
        tilTitleOptions = findViewById(R.id.til_title_options)
        tilContentOptions = findViewById(R.id.til_content_options)
        etTitleOptions = findViewById(R.id.et_title_options)
        etContentOptions = findViewById(R.id.et_content_options)
        cbTitleAutoFill = findViewById(R.id.cb_title_auto_fill)
        cbContentAutoFill = findViewById(R.id.cb_content_auto_fill)
        recyclerTemplates = findViewById(R.id.recycler_templates)
        btnAddTemplate = findViewById(R.id.btn_add_template)

        TextCapitalizer.apply(etMachineSingle)
        TextCapitalizer.apply(etMachinePlural)
        TextCapitalizer.apply(etFieldSingle)
        TextCapitalizer.apply(etFieldPlural)
        TextCapitalizer.apply(etTitleOptions)
        TextCapitalizer.apply(etContentOptions)

        setupTypeSpinners()
        setupRecyclerView()

        if (savedInstanceState != null && savedInstanceState.containsKey(KEY_TEMPLATES_JSON)) {
            restoreFromBundle(savedInstanceState)
        } else if (isEditMode) {
            loadFromDb()
        } else {
            setDefaults()
        }

        if (savedInstanceState != null) {
            val savedStep = savedInstanceState.getInt(KEY_CURRENT_STEP, 0)
            if (savedStep in 1 until TOTAL_STEPS) {
                repeat(savedStep) { viewFlipper?.showNext() }
                currentStep = savedStep
            }
        }

        btnAddTemplate?.setOnClickListener label@{
            if (templates.size >= MAX_TEMPLATES) {
                Toast.makeText(this, R.string.onboarding_max_fields, Toast.LENGTH_SHORT).show()
                return@label
            }
            showTemplateDialog(null)
        }
        btnNext?.setOnClickListener { goNext() }
        btnBack?.setOnClickListener { goBack() }

        setupTextWatchers()
        updateStepUI()
        applyInputSizes()
    }

    private fun restoreFromBundle(savedInstanceState: Bundle) {
        try {
            val listType = object : TypeToken<MutableList<FieldTemplate?>?>() {}.type
            val gson = Gson()

            val restored = gson.fromJson<MutableList<FieldTemplate?>?>(
                savedInstanceState.getString(KEY_TEMPLATES_JSON), listType
            )
            if (restored != null) {
                templates.clear()
                templates.addAll(restored)
            }
            val restoredOrig = gson.fromJson<MutableList<FieldTemplate?>?>(
                savedInstanceState.getString(KEY_ORIGINAL_TEMPLATES_JSON), listType
            )
            if (restoredOrig != null) {
                originalTemplates.clear()
                originalTemplates.addAll(restoredOrig)
            }

            if (isEditMode) {
                etMachineSingle?.setText(TermsHelper.getMachineSingle(this))
                etMachinePlural?.setText(TermsHelper.getMachinePlural(this))
                etFieldSingle?.setText(TermsHelper.getFieldSingle(this))
                etFieldPlural?.setText(TermsHelper.getFieldPlural(this))
                setupMainFieldType(
                    spinnerTitleType!!, TermsHelper.getTitleType(this),
                    TermsHelper.getTitleOptions(this), tilTitleOptions!!, etTitleOptions!!,
                    cbTitleAutoFill!!, TermsHelper.isTitleAutoFill(this)
                )
                setupMainFieldType(
                    spinnerContentType!!, TermsHelper.getContentType(this),
                    TermsHelper.getContentOptions(this), tilContentOptions!!, etContentOptions!!,
                    cbContentAutoFill!!, TermsHelper.isContentAutoFill(this)
                )
            }
            adapter?.notifyDataSetChanged()
        } catch (e: Exception) {
            Log.e(TAG, "restoreFromBundle failed", e)
        }
    }

    private fun loadFromDb() {
        etMachineSingle?.setText(TermsHelper.getMachineSingle(this))
        etMachinePlural?.setText(TermsHelper.getMachinePlural(this))
        etFieldSingle?.setText(TermsHelper.getFieldSingle(this))
        etFieldPlural?.setText(TermsHelper.getFieldPlural(this))
        setupMainFieldType(
            spinnerTitleType!!, TermsHelper.getTitleType(this),
            TermsHelper.getTitleOptions(this), tilTitleOptions!!, etTitleOptions!!,
            cbTitleAutoFill!!, TermsHelper.isTitleAutoFill(this)
        )
        setupMainFieldType(
            spinnerContentType!!, TermsHelper.getContentType(this),
            TermsHelper.getContentOptions(this), tilContentOptions!!, etContentOptions!!,
            cbContentAutoFill!!, TermsHelper.isContentAutoFill(this)
        )

        Thread {
            try {
                val loaded = dbClient?.fieldTemplateDao()?.all ?: mutableListOf()
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    originalTemplates.clear()
                    originalTemplates.addAll(loaded)
                    templates.clear()
                    templates.addAll(loaded)
                    adapter?.notifyDataSetChanged()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load templates", e)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(
                        this, R.string.onboarding_templates_load_error, Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun setDefaults() {
        etMachineSingle?.setText(DEFAULT_VALUES[0])
        etMachinePlural?.setText(DEFAULT_VALUES[1])
        etFieldSingle?.setText(DEFAULT_VALUES[2])
        etFieldPlural?.setText(DEFAULT_VALUES[3])
        spinnerTitleType?.setText("Текст", false)
        spinnerContentType?.setText("Текст", false)
        cbTitleAutoFill?.isChecked = false
        cbContentAutoFill?.isChecked = false
    }

    private fun setupRecyclerView() {
        adapter = TemplateAdapter()
        recyclerTemplates?.layoutManager = LinearLayoutManager(this)
        recyclerTemplates?.isNestedScrollingEnabled = false
        recyclerTemplates?.adapter = adapter

        val callback: ItemTouchHelper.Callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
            override fun isLongPressDragEnabled(): Boolean = false

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val fromPos = viewHolder.absoluteAdapterPosition
                val toPos = target.absoluteAdapterPosition
                if (fromPos == RecyclerView.NO_POSITION || toPos == RecyclerView.NO_POSITION) return false
                Collections.swap(templates, fromPos, toPos)
                adapter?.notifyItemMoved(fromPos, toPos)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                for (i in templates.indices) templates[i]?.sortOrder = i
            }
        }
        itemTouchHelper = ItemTouchHelper(callback)
        itemTouchHelper?.attachToRecyclerView(recyclerTemplates)
    }

    private fun setupTypeSpinners() {
        spinnerTitleType?.setSimpleItems(TYPE_OPTIONS)
        spinnerContentType?.setSimpleItems(TYPE_OPTIONS)
        spinnerTitleType?.setOnItemClickListener { _, _, position, _ ->
            updateMainFieldVisibility(TYPE_OPTIONS[position], tilTitleOptions!!, cbTitleAutoFill!!)
        }
        spinnerContentType?.setOnItemClickListener { _, _, position, _ ->
            updateMainFieldVisibility(TYPE_OPTIONS[position], tilContentOptions!!, cbContentAutoFill!!)
        }
    }

    private fun updateMainFieldVisibility(
        selectedTypeUi: String?,
        tilOptions: TextInputLayout,
        cbAutoFill: MaterialCheckBox
    ) {
        val isDate = "Дата" == selectedTypeUi || "Дата и время" == selectedTypeUi
        cbAutoFill.visibility = if (isDate) View.VISIBLE else View.GONE
        if (!isDate) cbAutoFill.isChecked = false
        val isList = "Выбор из списка" == selectedTypeUi || "Множественный выбор" == selectedTypeUi
        tilOptions.visibility = if (isList) View.VISIBLE else View.GONE
    }

    private fun setupMainFieldType(
        spinner: MaterialAutoCompleteTextView, type: String,
        optionsJson: String?, tilOptions: TextInputLayout,
        etOptions: TextInputEditText,
        cbAutoFill: MaterialCheckBox, autoFill: Boolean
    ) {
        spinner.setText(getTypeString(type), false)
        cbAutoFill.isChecked = autoFill
        val isDate = "DATE" == type || "DATETIME" == type
        cbAutoFill.visibility = if (isDate) View.VISIBLE else View.GONE
        val isList = "DROPDOWN" == type || "MULTISELECT" == type
        tilOptions.visibility = if (isList) View.VISIBLE else View.GONE
        if (isList && optionsJson != null) {
            try {
                val listType = object : TypeToken<MutableList<String?>?>() {}.type
                val opts: MutableList<String?>? = Gson().fromJson(optionsJson, listType)
                if (opts != null) etOptions.setText(TextUtils.join(", ", opts))
            } catch (e: Exception) {
                Log.w(TAG, "setupMainFieldType: parse options failed", e)
            }
        }
    }

    private fun getTypeFromSpinner(spinner: MaterialAutoCompleteTextView): String =
        getTypeFromUi(spinner.text.toString())

    private fun setupTextWatchers() {
        val watcher: TextWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = updateNextButtonState()
        }
        etMachineSingle?.addTextChangedListener(watcher)
        etMachinePlural?.addTextChangedListener(watcher)
        etFieldSingle?.addTextChangedListener(watcher)
        etFieldPlural?.addTextChangedListener(watcher)
    }

    private fun updateNextButtonState() {
        val enabled = when (currentStep) {
            0 -> !TextUtils.isEmpty(etMachineSingle?.text) && !TextUtils.isEmpty(etMachinePlural?.text)
            1 -> !TextUtils.isEmpty(etFieldSingle?.text) && !TextUtils.isEmpty(etFieldPlural?.text)
            else -> true
        }
        btnNext?.isEnabled = enabled && !isSaving
        btnNext?.alpha = if (enabled) 1f else 0.4f
    }

    private fun goNext() {
        if (btnNext?.isEnabled != true) return
        if (currentStep == TOTAL_STEPS - 1) {
            saveAll()
            return
        }
        viewFlipper?.setInAnimation(this, R.anim.slide_in_right)
        viewFlipper?.setOutAnimation(this, R.anim.slide_out_left)
        currentStep++
        viewFlipper?.showNext()
        updateStepUI()
    }

    private fun goBack() {
        if (currentStep == 0) return
        viewFlipper?.setInAnimation(this, R.anim.slide_in_left)
        viewFlipper?.setOutAnimation(this, R.anim.slide_out_right)
        currentStep--
        viewFlipper?.showPrevious()
        updateStepUI()
    }

    private fun updateStepUI() {
        tvStepCount?.text = "Шаг ${currentStep + 1} из $TOTAL_STEPS"
        stepProgress?.progress = currentStep + 1
        btnBack?.visibility = if (currentStep == 0) View.INVISIBLE else View.VISIBLE
        btnNext?.text = if (currentStep == TOTAL_STEPS - 1)
            (if (isEditMode) getString(R.string.save) else "Начать работу")
        else "Далее"
        updateNextButtonState()
    }

    private fun applyInputSizes() {
        ThemeHelper.applyToInputView(etMachineSingle)
        ThemeHelper.applyToInputView(etMachinePlural)
        ThemeHelper.applyToInputView(etFieldSingle)
        ThemeHelper.applyToInputView(etFieldPlural)
        ThemeHelper.applyToInputView(spinnerTitleType)
        ThemeHelper.applyToInputView(spinnerContentType)
        ThemeHelper.applyToInputView(etTitleOptions)
        ThemeHelper.applyToInputView(etContentOptions)
        ThemeHelper.applyToInputView(cbTitleAutoFill)
        ThemeHelper.applyToInputView(cbContentAutoFill)

        val rv = recyclerTemplates ?: return
        for (i in 0 until rv.childCount) {
            val child = rv.getChildAt(i) ?: continue
            val tvName = child.findViewById<View?>(R.id.tv_field_name)
            val tvType = child.findViewById<View?>(R.id.tv_field_type)
            val tvRequired = child.findViewById<View?>(R.id.tv_field_required)
            if (tvName is TextView) ThemeHelper.applyToTextViewPrimary(tvName)
            if (tvType is TextView) ThemeHelper.applyToTextViewSecondary(tvType)
            if (tvRequired is TextView) ThemeHelper.applyToTextViewSecondary(tvRequired)
        }
    }

    override fun onResume() {
        super.onResume()
        applyInputSizes()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_CURRENT_STEP, currentStep)
        val gson = Gson()
        try {
            outState.putString(KEY_TEMPLATES_JSON, gson.toJson(templates))
            outState.putString(KEY_ORIGINAL_TEMPLATES_JSON, gson.toJson(originalTemplates))
        } catch (e: Exception) {
            Log.w(TAG, "saveInstanceState: failed to serialize templates", e)
        }
    }

    private fun saveAll() {
        if (isSaving) return
        isSaving = true
        btnNext?.isEnabled = false

        val newTitleType = getTypeFromSpinner(spinnerTitleType!!)
        val newContentType = getTypeFromSpinner(spinnerContentType!!)
        val titleTypeChanged = isEditMode && TermsHelper.getTitleType(this) != newTitleType
        val contentTypeChanged = isEditMode && TermsHelper.getContentType(this) != newContentType

        if (!titleTypeChanged && !contentTypeChanged) {
            performSaveAll(newTitleType, newContentType)
            return
        }

        Thread {
            try {
                val hasTitleData = titleTypeChanged && hasDataInColumn("title")
                val hasContentData = contentTypeChanged && hasDataInColumn("text")
                runOnUiThread {
                    if (isFinishing || isDestroyed) {
                        isSaving = false
                        btnNext?.isEnabled = true
                        return@runOnUiThread
                    }
                    if (hasTitleData || hasContentData) {
                        showSystemFieldTypeChangeWarning(
                            hasTitleData, hasContentData, newTitleType, newContentType
                        )
                    } else {
                        performSaveAll(newTitleType, newContentType)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "saveAll: type check failed", e)
                runOnUiThread {
                    isSaving = false
                    btnNext?.isEnabled = true
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(this, R.string.onboarding_data_check_error, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun showSystemFieldTypeChangeWarning(
        hasTitleData: Boolean, hasContentData: Boolean,
        newTitleType: String?, newContentType: String?
    ) {
        val message = StringBuilder()
        message.append(getString(R.string.onboarding_system_change_base)).append("\n\n")
        if (hasTitleData) {
            message.append(
                getString(R.string.onboarding_system_change_field, TermsHelper.getFieldSingle(this))
            ).append("\n")
        }
        if (hasContentData) {
            message.append(getString(R.string.onboarding_system_change_content)).append("\n")
        }
        message.append("\n").append(getString(R.string.onboarding_system_change_confirm))

        AlertDialog.Builder(this)
            .setTitle(R.string.onboarding_type_change_title)
            .setMessage(message.toString())
            .setPositiveButton(R.string.onboarding_type_change_confirm) { _, _ ->
                Thread {
                    try {
                        if (hasTitleData) clearDataInColumn("title")
                        if (hasContentData) clearDataInColumn("text")
                        runOnUiThread {
                            if (isFinishing || isDestroyed) {
                                isSaving = false
                                btnNext?.isEnabled = true
                                return@runOnUiThread
                            }
                            performSaveAll(newTitleType, newContentType)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to clear column data", e)
                        runOnUiThread {
                            isSaving = false
                            btnNext?.isEnabled = true
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            Toast.makeText(
                                this, R.string.onboarding_data_clear_error, Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }.start()
            }
            .setNegativeButton(R.string.cancel) { _, _ ->
                isSaving = false
                btnNext?.isEnabled = true
            }
            .setOnCancelListener {
                isSaving = false
                btnNext?.isEnabled = true
            }
            .show()
    }

    private fun performSaveAll(newTitleType: String?, newContentType: String?) {
        val appName = getString(R.string.app_name)
        var mSingle = TextCapitalizer.capitalizeSentences(inputText(etMachineSingle))
        var mPlural = TextCapitalizer.capitalizeSentences(inputText(etMachinePlural))
        var fSingle = TextCapitalizer.capitalizeSentences(inputText(etFieldSingle))
        var fPlural = TextCapitalizer.capitalizeSentences(inputText(etFieldPlural))
        if (mSingle.isNullOrEmpty()) mSingle = "Объект"
        if (mPlural.isNullOrEmpty()) mPlural = "Объекты"
        if (fSingle.isNullOrEmpty()) fSingle = "Запись"
        if (fPlural.isNullOrEmpty()) fPlural = "Записи"

        val titleOptionsJson = buildOptionsJson(spinnerTitleType, etTitleOptions)
        val contentOptionsJson = buildOptionsJson(spinnerContentType, etContentOptions)
        val fTitleAutoFill = cbTitleAutoFill?.isChecked ?: false
        val fContentAutoFill = cbContentAutoFill?.isChecked ?: false

        val finalTemplates: MutableList<FieldTemplate> = templates.filterNotNull().toMutableList()
        val removedTemplates: List<FieldTemplate> = originalTemplates.filterNotNull()
            .filter { orig -> finalTemplates.none { it.id == orig.id } }

        Thread {
            try {
                val db = dbClient?.database()?.openHelper?.writableDatabase
                if (db == null) {
                    runOnUiThread {
                        isSaving = false
                        btnNext?.isEnabled = true
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        Toast.makeText(
                            this, R.string.onboarding_templates_load_error, Toast.LENGTH_LONG
                        ).show()
                    }
                    return@Thread
                }

                db.beginTransaction()
                try {
                    for (orig in removedTemplates) {
                        clearDataForTemplateWithinDb(db, orig.id)
                        db.execSQL("DELETE FROM field_templates WHERE id = ?", arrayOf<Any>(orig.id))
                    }
                    for (i in finalTemplates.indices) {
                        val t = finalTemplates[i]
                        t.sortOrder = i
                        val values = ContentValues()
                        values.put("name", t.name)
                        values.put("type", t.type)
                        values.put("options", t.options)
                        values.put("is_required", if (t.isRequired) 1 else 0)
                        values.put("is_auto_fill", if (t.isAutoFill) 1 else 0)
                        values.put("sort_order", t.sortOrder)
                        if (t.id != 0) {
                            db.update(
                                "field_templates", SQLiteDatabase.CONFLICT_NONE,
                                values, "id = ?", arrayOf<Any>(t.id)
                            )
                        } else {
                            val newId = db.insert("field_templates", SQLiteDatabase.CONFLICT_NONE, values)
                            if (newId != -1L) t.id = newId.toInt()
                        }
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }

                TermsHelper.saveTerms(
                    this@OnboardingActivity, appName, mSingle, mPlural,
                    fSingle, fPlural, newTitleType, titleOptionsJson, fTitleAutoFill,
                    newContentType, contentOptionsJson, fContentAutoFill
                )

                runOnUiThread {
                    isSaving = false
                    btnNext?.isEnabled = true
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(this, R.string.onboarding_saved, Toast.LENGTH_SHORT).show()
                    if (!isEditMode) startActivity(Intent(this, MainActivity::class.java))
                    finish()
                }
            } catch (e: Exception) {
                Log.e(TAG, "performSaveAll failed", e)
                runOnUiThread {
                    isSaving = false
                    btnNext?.isEnabled = true
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(
                        this, getString(R.string.onboarding_save_error, e.message ?: "неизвестно"),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun inputText(et: EditText?): String = et?.text?.toString()?.trim() ?: ""

    private fun buildOptionsJson(
        spinner: MaterialAutoCompleteTextView?,
        etOptions: TextInputEditText?
    ): String {
        val uiType = spinner?.text?.toString()
        if ("Выбор из списка" != uiType && "Множественный выбор" != uiType) return "[]"
        val opts: MutableList<String?> = mutableListOf()
        for (s in (etOptions?.text?.toString() ?: "").split(",")) {
            if (s.trim().isNotEmpty()) opts.add(s.trim())
        }
        return Gson().toJson(opts)
    }

    private fun hasDataInColumn(columnName: String): Boolean {
        try {
            val query = "SELECT COUNT(*) FROM fields WHERE $columnName IS NOT NULL AND TRIM($columnName) != ''"
            val db = dbClient?.database()?.openHelper?.writableDatabase ?: return false
            db.query(query).use { c -> if (c.moveToFirst()) return c.getInt(0) > 0 }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking data in $columnName", e)
        }
        return false
    }

    private fun clearDataInColumn(columnName: String) {
        try {
            val db = dbClient?.database()?.openHelper?.writableDatabase ?: return
            db.beginTransaction()
            try {
                val values = ContentValues()
                values.putNull(columnName)
                db.update("fields", SQLiteDatabase.CONFLICT_NONE, values, null, null)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing data in $columnName", e)
        }
    }

    private fun clearDataForTemplateWithinDb(db: SupportSQLiteDatabase, templateId: Int) {
        val key = templateId.toString()
        try {
            db.query(
                "SELECT id, custom_values FROM fields WHERE custom_values LIKE ?",
                arrayOf<Any>("%\"$key\":%")
            ).use { c ->
                val ids: MutableList<Int> = mutableListOf()
                val jsons: MutableList<String?> = mutableListOf()
                while (c.moveToNext()) {
                    ids.add(c.getInt(0))
                    jsons.add(c.getString(1))
                }
                val gson = Gson()
                val type = object : TypeToken<MutableMap<String?, String?>?>() {}.type
                for (i in ids.indices) {
                    try {
                        val map: MutableMap<String?, String?>? = gson.fromJson(jsons[i], type)
                        if (map != null && map.containsKey(key)) {
                            map.remove(key)
                            val values = ContentValues()
                            values.put("custom_values", gson.toJson(map))
                            db.update(
                                "fields", SQLiteDatabase.CONFLICT_NONE, values,
                                "id = ?", arrayOf<Any>(ids[i])
                            )
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "clearDataForTemplateWithinDb: row parse failed", e)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing data for template $templateId", e)
        }
    }

    private fun showTemplateDialog(editTemplate: FieldTemplate?) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_add_template, null)
        val etName = view.findViewById<TextInputEditText>(R.id.et_template_name)
        val tilOptions = view.findViewById<TextInputLayout>(R.id.til_options)
        val etOptions = view.findViewById<TextInputEditText>(R.id.et_options)
        val spinnerType = view.findViewById<MaterialAutoCompleteTextView>(R.id.spinner_type)
        val cbRequired = view.findViewById<MaterialCheckBox>(R.id.cb_required)
        val cbAutoFill = view.findViewById<MaterialCheckBox>(R.id.cb_auto_fill)

        TextCapitalizer.apply(etName)
        TextCapitalizer.apply(etOptions)
        ThemeHelper.applyToInputView(etName)
        ThemeHelper.applyToInputView(etOptions)
        ThemeHelper.applyToInputView(spinnerType)
        ThemeHelper.applyToInputView(cbRequired)
        ThemeHelper.applyToInputView(cbAutoFill)

        spinnerType.setSimpleItems(TYPE_OPTIONS)
        tilOptions.visibility = View.GONE

        if (editTemplate == null) {
            spinnerType.setText("Текст", false)
            cbAutoFill.isChecked = false
            cbAutoFill.visibility = View.GONE
        } else {
            etName.setText(editTemplate.name)
            cbRequired.isChecked = editTemplate.isRequired
            val typeUi = getTypeString(editTemplate.type)
            if ("DROPDOWN" == editTemplate.type || "MULTISELECT" == editTemplate.type) {
                tilOptions.visibility = View.VISIBLE
                try {
                    val listType = object : TypeToken<MutableList<String?>?>() {}.type
                    val opts: MutableList<String?>? = Gson().fromJson(editTemplate.options, listType)
                    if (opts != null) etOptions.setText(TextUtils.join(", ", opts))
                } catch (e: Exception) {
                    Log.w(TAG, "showTemplateDialog: parse options failed", e)
                }
            }
            spinnerType.setText(typeUi, false)
            cbAutoFill.isChecked = editTemplate.isAutoFill
            val showAutoFill = "Дата" == typeUi || "Дата и время" == typeUi
            cbAutoFill.visibility = if (showAutoFill) View.VISIBLE else View.GONE
        }

        spinnerType.setOnTouchListener { v, event ->
            if (event?.action == MotionEvent.ACTION_DOWN) hideKeyboard(v)
            false
        }

        spinnerType.setOnItemClickListener { _, _, position, _ ->
            val selected: String = TYPE_OPTIONS[position]
            tilOptions.visibility =
                if ("Выбор из списка" == selected || "Множественный выбор" == selected) View.VISIBLE else View.GONE
            val showAutoFill = "Дата" == selected || "Дата и время" == selected
            cbAutoFill.visibility = if (showAutoFill) View.VISIBLE else View.GONE
            if (!showAutoFill) cbAutoFill.isChecked = false
        }

        AlertDialog.Builder(this)
            .setTitle(
                if (editTemplate == null) R.string.dialog_new_template_title
                else R.string.dialog_edit_template_title
            )
            .setView(view)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(
                if (editTemplate == null) R.string.dialog_add_btn else R.string.save
            ) { _, _ ->
                val name = etName.text?.toString()?.trim() ?: ""
                val type = getTypeFromUi(spinnerType.text.toString())
                var optionsJson = "[]"
                if ("DROPDOWN" == type || "MULTISELECT" == type) {
                    val optionsList: MutableList<String?> = mutableListOf()
                    for (s in (etOptions.text?.toString() ?: "").split(",")) {
                        if (s.trim().isNotEmpty()) optionsList.add(s.trim())
                    }
                    optionsJson = Gson().toJson(optionsList)
                }
                val req = cbRequired.isChecked
                val autoFill = cbAutoFill.isChecked

                if (name.isEmpty()) {
                    Toast.makeText(this, R.string.onboarding_enter_field_name, Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                if (editTemplate != null && editTemplate.type != type) {
                    Thread {
                        try {
                            val hasData = hasDataForTemplate(editTemplate.id)
                            runOnUiThread {
                                if (isFinishing || isDestroyed) return@runOnUiThread
                                if (hasData) {
                                    showTypeChangeWarning(editTemplate, name, type, optionsJson, req, autoFill)
                                } else {
                                    applyTemplateChanges(editTemplate, name, type, optionsJson, req, autoFill)
                                }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Type check failed", e)
                        }
                    }.start()
                } else if (editTemplate == null) {
                    templates.add(FieldTemplate(0, name, type, optionsJson, req, templates.size, autoFill))
                    adapter?.notifyItemInserted(templates.size - 1)
                } else {
                    applyTemplateChanges(editTemplate, name, type, optionsJson, req, autoFill)
                }
            }
            .show()
    }

    private fun hideKeyboard(view: View?) {
        if (view == null) return
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager?
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun getTypeFromUi(uiType: String): String = when (uiType) {
        "Число" -> "NUMBER"
        "Дата" -> "DATE"
        "Дата и время" -> "DATETIME"
        "Флажок (Да/Нет)" -> "CHECKBOX"
        "Выбор из списка" -> "DROPDOWN"
        "Множественный выбор" -> "MULTISELECT"
        "Ссылка (URL)" -> "URL"
        "Email" -> "EMAIL"
        "Телефон" -> "PHONE"
        "Рейтинг" -> "RATING"
        "Прогресс" -> "PROGRESS"
        else -> "TEXT"
    }

    private fun getTypeString(type: String?): String = when (type) {
        "TEXT" -> "Текст"
        "NUMBER" -> "Число"
        "DATE" -> "Дата"
        "DATETIME" -> "Дата и время"
        "CHECKBOX" -> "Флажок (Да/Нет)"
        "DROPDOWN" -> "Выбор из списка"
        "MULTISELECT" -> "Множественный выбор"
        "URL" -> "Ссылка (URL)"
        "EMAIL" -> "Email"
        "PHONE" -> "Телефон"
        "RATING" -> "Рейтинг"
        "PROGRESS" -> "Прогресс"
        else -> "Текст"
    }

    private fun showTypeChangeWarning(
        template: FieldTemplate, newName: String?, newType: String?,
        newOptions: String?, newReq: Boolean, newAutoFill: Boolean
    ) {
        AlertDialog.Builder(this)
            .setTitle(R.string.onboarding_type_change_title)
            .setMessage(getString(R.string.onboarding_type_change_message, template.name))
            .setPositiveButton(R.string.onboarding_type_change_confirm) { _, _ ->
                Thread {
                    try {
                        clearDataForTemplate(template.id)
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            applyTemplateChanges(template, newName, newType, newOptions, newReq, newAutoFill)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "clearDataForTemplate failed", e)
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            Toast.makeText(this, R.string.onboarding_clear_old_error, Toast.LENGTH_LONG).show()
                        }
                    }
                }.start()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun applyTemplateChanges(
        template: FieldTemplate, newName: String?, newType: String?,
        newOptions: String?, newReq: Boolean, newAutoFill: Boolean
    ) {
        template.name = newName
        template.type = newType
        template.options = newOptions
        template.isRequired = newReq
        template.isAutoFill = newAutoFill
        val idx = templates.indexOf(template)
        if (idx >= 0) adapter?.notifyItemChanged(idx) else adapter?.notifyDataSetChanged()
    }

    private fun hasDataForTemplate(templateId: Int): Boolean {
        try {
            dbClient?.database()?.query(
                "SELECT id FROM fields WHERE custom_values LIKE ?",
                arrayOf<Any>("%\"$templateId\":%")
            )?.use { c -> return c.count > 0 }
        } catch (e: Exception) {
            Log.w(TAG, "hasDataForTemplate failed", e)
        }
        return false
    }

    private fun clearDataForTemplate(templateId: Int) {
        try {
            val db = dbClient?.database()?.openHelper?.writableDatabase ?: return
            clearDataForTemplateWithinDb(db, templateId)
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing data", e)
        }
    }

    /** ViewHolder — вложенный (не inner) класс Activity: создаётся без receiver'а. */
    private class TemplateVH(v: View) : RecyclerView.ViewHolder(v) {
        val tvName: TextView = v.findViewById(R.id.tv_field_name)
        val tvType: TextView = v.findViewById(R.id.tv_field_type)
        val tvRequired: TextView = v.findViewById(R.id.tv_field_required)
        val btnDelete: ImageButton = v.findViewById(R.id.btn_delete)
        val dragHandle: ImageView = v.findViewById(R.id.iv_drag_handle)
    }

    /**
     * inner — нужен доступ к templates, getTypeString(), showTemplateDialog(),
     * hasDataForTemplate(), isFinishing, runOnUiThread, itemTouchHelper.
     * ViewHolder вынесен наружу: Kotlin запрещает non-inner классы внутри inner-класса.
     */
    private inner class TemplateAdapter : RecyclerView.Adapter<TemplateVH>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TemplateVH =
            TemplateVH(
                LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_template_edit, parent, false)
            )

        override fun onBindViewHolder(holder: TemplateVH, position: Int) {
            val t = templates[position] ?: return
            holder.tvName.text = t.name ?: ""
            holder.tvType.text = "Тип: " + getTypeString(t.type)
            holder.tvRequired.text = "Обязательное: " + (if (t.isRequired) "Да" else "Нет")
            ThemeHelper.applyToTextViewPrimary(holder.tvName)
            ThemeHelper.applyToTextViewSecondary(holder.tvType)
            ThemeHelper.applyToTextViewSecondary(holder.tvRequired)

            holder.itemView.setOnClickListener { showTemplateDialog(t) }

            holder.btnDelete.setOnClickListener label@{
                val pos = holder.absoluteAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@label
                val toDelete = templates[pos] ?: return@label
                if (toDelete.id == 0) {
                    removeTemplate(toDelete)
                    return@label
                }
                Thread {
                    val hasData = hasDataForTemplate(toDelete.id)
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (hasData) {
                            AlertDialog.Builder(this@OnboardingActivity)
                                .setTitle(R.string.onboarding_type_change_title)
                                .setMessage(
                                    "В поле \"${toDelete.name}\" уже есть сохранённые данные. " +
                                            "При удалении поля они будут удалены. Продолжить?"
                                )
                                .setPositiveButton(R.string.yes) { _, _ -> removeTemplate(toDelete) }
                                .setNegativeButton(R.string.no, null)
                                .show()
                        } else {
                            removeTemplate(toDelete)
                        }
                    }
                }.start()
            }

            holder.dragHandle.setOnTouchListener { _, event ->
                if (event?.action == MotionEvent.ACTION_DOWN) {
                    val pos = holder.absoluteAdapterPosition
                    if (pos != RecyclerView.NO_POSITION) itemTouchHelper?.startDrag(holder)
                }
                false
            }
        }

        private fun removeTemplate(toDelete: FieldTemplate) {
            val p = templates.indexOf(toDelete)
            if (p >= 0) {
                templates.removeAt(p)
                notifyItemRemoved(p)
                notifyItemRangeChanged(p, templates.size)
            }
        }

        override fun getItemCount(): Int = templates.size
    }

    companion object {
        private const val TAG = "Onboarding"
        private const val TOTAL_STEPS = 3
        private const val MAX_TEMPLATES = 10
        private const val KEY_CURRENT_STEP = "current_step"
        private const val KEY_TEMPLATES_JSON = "templates_json"
        private const val KEY_ORIGINAL_TEMPLATES_JSON = "original_templates_json"
        private val DEFAULT_VALUES = arrayOf("Объект", "Объекты", "Запись", "Записи")
        private val TYPE_OPTIONS = arrayOf(
            "Текст", "Число", "Дата", "Дата и время", "Флажок (Да/Нет)", "Выбор из списка",
            "Множественный выбор", "Ссылка (URL)", "Email", "Телефон", "Рейтинг", "Прогресс"
        )
    }
}