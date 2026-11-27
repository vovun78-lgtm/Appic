package com.example.appic.activities

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.MenuItem
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import com.example.appic.R
import com.example.appic.database.DatabaseClient
import com.example.appic.database.models.FieldTemplate
import com.example.appic.utils.ThemeHelper
import com.example.appic.utils.filter.FieldCondition
import com.example.appic.utils.filter.FilterStore
import com.example.appic.utils.filter.RecordFilter
import com.example.appic.utils.filter.RecordFilterEngine
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class RecordFilterActivity : BaseActivity() {

    private var scope: String = ""
    private var filter = RecordFilter()
    private var templates: MutableList<FieldTemplate> = mutableListOf()
    private var executor: ExecutorService? = null

    private var llFields: LinearLayout? = null
    private var btnSortMode: MaterialButton? = null
    private var btnSortDir: MaterialButton? = null
    private var btnPeriod: MaterialButton? = null
    private var btnDates: MaterialButton? = null
    private var btnDateSource: MaterialButton? = null
    private var btnRead: MaterialButton? = null
    private var btnMedia: MaterialButton? = null
    private var etQuery: EditText? = null
    private var tvSortHint: TextView? = null

    private val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_record_filter)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        supportActionBar?.let {
            it.title = "Фильтры и сортировка"
            it.setDisplayHomeAsUpEnabled(true)
        }

        scope = intent.getStringExtra(EXTRA_SCOPE) ?: ""
        if (scope.isEmpty()) { finish(); return }
        filter = FilterStore.load(this, scope)

        llFields = findViewById(R.id.ll_fields)
        btnSortMode = findViewById(R.id.btn_sort_mode)
        btnSortDir = findViewById(R.id.btn_sort_dir)
        btnPeriod = findViewById(R.id.btn_period)
        btnDates = findViewById(R.id.btn_dates)
        btnDateSource = findViewById(R.id.btn_date_source)
        btnRead = findViewById(R.id.btn_read)
        btnMedia = findViewById(R.id.btn_media)
        etQuery = findViewById(R.id.et_query)
        tvSortHint = findViewById(R.id.tv_sort_hint)

        etQuery?.setText(filter.query)
        etQuery?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { filter.query = s?.toString() ?: "" }
        })

        btnSortMode?.setOnClickListener { showSortMenu() }
        btnSortDir?.setOnClickListener {
            filter.sortDesc = !filter.sortDesc
            refreshButtons()
        }
        btnPeriod?.setOnClickListener { showPeriodMenu() }
        btnDates?.setOnClickListener { pickRange() }
        btnDateSource?.setOnClickListener {
            filter.dateSource =
                if (filter.dateSource == RecordFilter.DATE_CREATED) RecordFilter.DATE_UPDATED
                else RecordFilter.DATE_CREATED
            refreshButtons()
        }
        btnRead?.setOnClickListener { showReadMenu() }
        btnMedia?.setOnClickListener { showMediaMenu() }

        findViewById<MaterialButton>(R.id.btn_reset)?.setOnClickListener {
            filter = RecordFilter()
            etQuery?.setText("")
            refreshButtons()
            buildFieldBlocks()
        }
        findViewById<MaterialButton>(R.id.btn_apply)?.setOnClickListener {
            filter.query = etQuery?.text?.toString() ?: ""
            FilterStore.save(this, scope, filter)
            setResult(RESULT_OK)
            finish()
        }

        refreshButtons()

        executor = Executors.newSingleThreadExecutor()
        try {
            executor?.execute {
                val list = DatabaseClient.getInstance(this)
                    .fieldTemplateDao()?.all?.filterNotNull() ?: mutableListOf()
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    templates.clear()
                    templates.addAll(list)
                    buildFieldBlocks()
                }
            }
        } catch (ignored: Exception) { }
    }

    private fun refreshButtons() {
        val modeTitle = if (filter.sortMode == RecordFilter.SORT_FIELD) {
            val name = templates.firstOrNull { it.id.toString() == filter.sortFieldKey }?.name
            "Значение поля: ${name ?: "выберите поле"}"
        } else RecordFilter.sortTitle(filter.sortMode)

        btnSortMode?.text = modeTitle
        btnSortDir?.text = if (filter.sortDesc) "По убыванию" else "По возрастанию"
        val manual = filter.sortMode == RecordFilter.SORT_MANUAL
        btnSortDir?.visibility = if (manual) View.GONE else View.VISIBLE
        tvSortHint?.text = if (manual) "При ручном порядке доступно перетаскивание."
        else "Порядок задан автоматически — перетаскивание выключено."

        btnPeriod?.text = RecordFilter.periodTitle(filter.period)
        btnDates?.visibility =
            if (filter.period == RecordFilter.PERIOD_CUSTOM) View.VISIBLE else View.GONE
        btnDates?.text = if (filter.dateFrom > 0 && filter.dateTo > 0)
            sdf.format(filter.dateFrom) + " — " + sdf.format(filter.dateTo) else "Выбрать даты"
        btnDateSource?.text =
            if (filter.dateSource == RecordFilter.DATE_CREATED) "По дате создания" else "По дате изменения"
        btnRead?.text = "Прочитано: " + RecordFilter.readTitle(filter.readState).lowercase()
        btnMedia?.text = "Файлы: " + RecordFilter.mediaTitle(filter.media).lowercase()
    }

    private fun showSortMenu() {
        val anchor = btnSortMode ?: return
        val p = PopupMenu(this, anchor)
        p.menu.add(0, 0, 0, "Ручной порядок")
        p.menu.add(0, 1, 1, "Дата создания")
        p.menu.add(0, 2, 2, "Дата изменения")
        p.menu.add(0, 3, 3, "Заголовок")
        var i = 10
        for (t in templates) {
            p.menu.add(0, i, i, "Поле: " + (t.name ?: "Поле ${t.id}"))
            i++
        }
        p.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                0 -> filter.sortMode = RecordFilter.SORT_MANUAL
                1 -> filter.sortMode = RecordFilter.SORT_CREATED
                2 -> filter.sortMode = RecordFilter.SORT_UPDATED
                3 -> filter.sortMode = RecordFilter.SORT_TITLE
                else -> {
                    val t = templates.getOrNull(item.itemId - 10)
                    if (t != null) {
                        filter.sortMode = RecordFilter.SORT_FIELD
                        filter.sortFieldKey = t.id.toString()
                    }
                }
            }
            refreshButtons()
            true
        }
        p.show()
    }

    private fun showPeriodMenu() {
        val anchor = btnPeriod ?: return
        val p = PopupMenu(this, anchor)
        val keys = listOf(
            RecordFilter.PERIOD_ALL, RecordFilter.PERIOD_THIS_MONTH,
            RecordFilter.PERIOD_LAST_MONTH, RecordFilter.PERIOD_LAST_30,
            RecordFilter.PERIOD_THIS_YEAR, RecordFilter.PERIOD_CUSTOM
        )
        keys.forEachIndexed { idx, k -> p.menu.add(0, idx, idx, RecordFilter.periodTitle(k)) }
        p.setOnMenuItemClickListener { item ->
            filter.period = keys.getOrElse(item.itemId) { RecordFilter.PERIOD_ALL }
            refreshButtons()
            true
        }
        p.show()
    }

    private fun showReadMenu() {
        val anchor = btnRead ?: return
        val p = PopupMenu(this, anchor)
        val keys = listOf(RecordFilter.READ_ALL, RecordFilter.READ_UNREAD, RecordFilter.READ_READ)
        keys.forEachIndexed { idx, k -> p.menu.add(0, idx, idx, RecordFilter.readTitle(k)) }
        p.setOnMenuItemClickListener { item ->
            filter.readState = keys.getOrElse(item.itemId) { RecordFilter.READ_ALL }
            refreshButtons()
            true
        }
        p.show()
    }

    private fun showMediaMenu() {
        val anchor = btnMedia ?: return
        val p = PopupMenu(this, anchor)
        val keys = listOf(
            RecordFilter.MEDIA_ALL, RecordFilter.MEDIA_PHOTO, RecordFilter.MEDIA_VIDEO,
            RecordFilter.MEDIA_DOC, RecordFilter.MEDIA_NONE
        )
        keys.forEachIndexed { idx, k -> p.menu.add(0, idx, idx, RecordFilter.mediaTitle(k)) }
        p.setOnMenuItemClickListener { item ->
            filter.media = keys.getOrElse(item.itemId) { RecordFilter.MEDIA_ALL }
            refreshButtons()
            true
        }
        p.show()
    }

    private fun pickRange() {
        val c = Calendar.getInstance()
        DatePickerDialog(
            this,
            { _, y, m, d ->
                val cal = Calendar.getInstance()
                cal.clear(); cal.set(y, m, d)
                filter.dateFrom = RecordFilterEngine.startOfDay(cal.timeInMillis)
                pickRangeEnd()
            },
            c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun pickRangeEnd() {
        val c = Calendar.getInstance()
        DatePickerDialog(
            this,
            { _, y, m, d ->
                val cal = Calendar.getInstance()
                cal.clear(); cal.set(y, m, d)
                filter.dateTo = RecordFilterEngine.endOfDay(cal.timeInMillis)
                filter.period = RecordFilter.PERIOD_CUSTOM
                refreshButtons()
            },
            c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun cond(key: String): FieldCondition {
        var c = filter.conditions[key]
        if (c == null) { c = FieldCondition(); filter.conditions[key] = c }
        return c
    }

    private fun buildFieldBlocks() {
        val container = llFields ?: return
        container.removeAllViews()
        val pad = (12 * resources.displayMetrics.density).toInt()

        if (templates.isEmpty()) {
            val tv = TextView(this)
            tv.text = "Дополнительных полей нет."
            tv.textSize = 13f
            container.addView(tv)
            refreshButtons()
            return
        }

        for (t in templates) {
            val key = t.id.toString()
            val block = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad, pad, pad)
            }
            val title = TextView(this).apply {
                text = t.name ?: "Поле ${t.id}"
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            block.addView(title)

            when (t.type) {
                "DROPDOWN", "MULTISELECT" -> {
                    val opts = (t.options ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (opts.isEmpty()) {
                        block.addView(hint("Варианты не заданы"))
                    } else {
                        for (o in opts) {
                            val cb = CheckBox(this).apply {
                                text = o
                                textSize = 14f
                                isChecked = cond(key).values.contains(o)
                                setOnCheckedChangeListener { _, checked ->
                                    val c = cond(key)
                                    if (checked) { if (!c.values.contains(o)) c.values.add(o) }
                                    else c.values.remove(o)
                                }
                            }
                            block.addView(cb)
                        }
                    }
                }
                "CHECKBOX" -> {
                    val rg = RadioGroup(this)
                    val ids = listOf("Все", "Да", "Нет")
                    ids.forEachIndexed { idx, label ->
                        val rb = RadioButton(this).apply {
                            text = label
                            textSize = 14f
                            id = View.generateViewId()
                        }
                        rg.addView(rb)
                        val cur = cond(key).bool
                        val want = when (idx) { 1 -> "true"; 2 -> "false"; else -> null }
                        if (cur == want) rb.isChecked = true
                    }
                    rg.setOnCheckedChangeListener { group, checkedId ->
                        val idx = (0 until group.childCount).firstOrNull { group.getChildAt(it).id == checkedId } ?: 0
                        cond(key).bool = when (idx) { 1 -> "true"; 2 -> "false"; else -> null }
                    }
                    block.addView(rg)
                }
                "NUMBER", "RATING", "PROGRESS" -> {
                    block.addView(hint("Диапазон (можно только «от» или только «до»)"))
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    val from = EditText(this).apply {
                        hint = "от"
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                        textSize = 14f
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        setText(cond(key).from ?: "")
                        addTextChangedListener(simpleWatcher { cond(key).from = it })
                    }
                    val to = EditText(this).apply {
                        hint = "до"
                        inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                        textSize = 14f
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        setText(cond(key).to ?: "")
                        addTextChangedListener(simpleWatcher { cond(key).to = it })
                    }
                    row.addView(from); row.addView(to)
                    block.addView(row)
                }
                "DATE", "DATETIME" -> {
                    val btn = MaterialButton(this).apply {
                        text = rangeLabel(key)
                        isAllCaps = false
                        setOnClickListener {
                            val c = Calendar.getInstance()
                            DatePickerDialog(this@RecordFilterActivity, { _, y, m, d ->
                                val cal = Calendar.getInstance(); cal.clear(); cal.set(y, m, d)
                                cond(key).dateFrom = RecordFilterEngine.startOfDay(cal.timeInMillis)
                                DatePickerDialog(this@RecordFilterActivity, { _, y2, m2, d2 ->
                                    val cal2 = Calendar.getInstance(); cal2.clear(); cal2.set(y2, m2, d2)
                                    cond(key).dateTo = RecordFilterEngine.endOfDay(cal2.timeInMillis)
                                    this.text = rangeLabel(key)
                                }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
                            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
                        }
                    }
                    block.addView(btn)
                    val clear = MaterialButton(this).apply {
                        text = "Сбросить даты"
                        isAllCaps = false
                        setOnClickListener {
                            cond(key).dateFrom = 0; cond(key).dateTo = 0
                            btn.text = rangeLabel(key)
                        }
                    }
                    block.addView(clear)
                }
                else -> {
                    val et = EditText(this).apply {
                        hint = "содержит…"
                        textSize = 14f
                        setText(cond(key).text ?: "")
                        addTextChangedListener(simpleWatcher { cond(key).text = it })
                    }
                    block.addView(et)
                }
            }
            container.addView(block)
        }
        refreshButtons()
    }

    private fun rangeLabel(key: String): String {
        val c = cond(key)
        return if (c.dateFrom > 0 && c.dateTo > 0)
            sdf.format(c.dateFrom) + " — " + sdf.format(c.dateTo) else "Выбрать диапазон"
    }

    private fun hint(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 12f
    }

    private fun simpleWatcher(onChange: (String) -> Unit) = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(s: Editable?) { onChange(s?.toString() ?: "") }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) { finish(); return true }
        return super.onOptionsItemSelected(item)
    }

    override fun onDestroy() {
        super.onDestroy()
        executor?.shutdownNow()
    }

    companion object {
        private const val EXTRA_SCOPE = "filter_scope"
        fun newIntent(context: Context?, scope: String): Intent =
            Intent(context, RecordFilterActivity::class.java)
                .putExtra(EXTRA_SCOPE, scope)
    }
}