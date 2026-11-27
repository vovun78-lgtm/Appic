package com.example.appic.activities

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
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import com.example.appic.R
import com.example.appic.database.models.MachineGroup
import com.example.appic.database.repository.MachineGroupRepository
import com.example.appic.utils.ThemeHelper
import com.example.appic.utils.filter.FilterStore
import com.example.appic.utils.filter.ObjectFilter
import com.google.android.material.button.MaterialButton
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class ObjectFilterActivity : BaseActivity() {

    private var scope: String = ""
    private var filter = ObjectFilter()
    private val groups: MutableList<MachineGroup> = mutableListOf()
    private var executor: ExecutorService? = null

    private var llGroups: LinearLayout? = null
    private var btnSortMode: MaterialButton? = null
    private var btnSortDir: MaterialButton? = null
    private var btnRecords: MaterialButton? = null
    private var btnUnread: MaterialButton? = null
    private var btnMedia: MaterialButton? = null
    private var etName: EditText? = null
    private var tvSortHint: TextView? = null

    // Служебный экран — глобальные пункты меню не нужны
    override fun shouldAddGlobalSearch(): Boolean = false
    override fun shouldAddHelp(): Boolean = false
    override fun shouldAddSettings(): Boolean = false
    override fun shouldAddCalendar(): Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_object_filter)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        supportActionBar?.let {
            it.title = "Фильтры объектов"
            it.setDisplayHomeAsUpEnabled(true)
        }

        scope = intent.getStringExtra(EXTRA_SCOPE) ?: ""
        if (scope.isEmpty()) {
            finish()
            return
        }
        filter = FilterStore.loadObjects(this, scope)

        llGroups = findViewById(R.id.ll_groups)
        btnSortMode = findViewById(R.id.btn_sort_mode)
        btnSortDir = findViewById(R.id.btn_sort_dir)
        btnRecords = findViewById(R.id.btn_records)
        btnUnread = findViewById(R.id.btn_unread)
        btnMedia = findViewById(R.id.btn_media)
        etName = findViewById(R.id.et_name)
        tvSortHint = findViewById(R.id.tv_sort_hint)

        etName?.setText(filter.nameQuery)
        etName?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filter.nameQuery = s?.toString() ?: ""
            }
        })

        btnSortMode?.setOnClickListener { showSortMenu() }
        btnSortDir?.setOnClickListener {
            filter.sortDesc = !filter.sortDesc
            refreshButtons()
        }
        btnRecords?.setOnClickListener { showRecordsMenu() }
        btnUnread?.setOnClickListener { showUnreadMenu() }
        btnMedia?.setOnClickListener { showMediaMenu() }

        findViewById<MaterialButton>(R.id.btn_reset)?.setOnClickListener {
            filter = ObjectFilter()
            etName?.setText("")
            refreshButtons()
            buildGroupBlocks()
        }

        findViewById<MaterialButton>(R.id.btn_apply)?.setOnClickListener {
            filter.nameQuery = etName?.text?.toString() ?: ""
            FilterStore.saveObjects(this, scope, filter)
            setResult(RESULT_OK)
            finish()
        }

        refreshButtons()
        buildGroupBlocks()

        executor = Executors.newSingleThreadExecutor()
        loadGroups()
    }

    private fun loadGroups() {
        try {
            executor?.execute {
                val list: List<MachineGroup> =
                    MachineGroupRepository(this).all?.filterNotNull() ?: mutableListOf<MachineGroup>()
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    groups.clear()
                    groups.addAll(list)
                    buildGroupBlocks()
                }
            }
        } catch (e: RejectedExecutionException) {
            // executor уже закрыт — экран закрывается
        }
    }

    private fun refreshButtons() {
        btnSortMode?.text = ObjectFilter.sortTitle(filter.sortMode)
        btnSortDir?.text = if (filter.sortDesc) "По убыванию" else "По возрастанию"

        val manual = filter.sortMode == ObjectFilter.SORT_MANUAL
        btnSortDir?.visibility = if (manual) View.GONE else View.VISIBLE
        tvSortHint?.text = if (manual) {
            "При ручном порядке доступно перетаскивание."
        } else {
            "Порядок задан автоматически — перетаскивание выключено."
        }

        btnRecords?.text = "Записи: " + ObjectFilter.recordsTitle(filter.hasRecords).lowercase()
        btnUnread?.text = "Непрочитанные: " + ObjectFilter.unreadTitle(filter.hasUnread).lowercase()
        btnMedia?.text = "Файлы: " + ObjectFilter.mediaTitle(filter.media).lowercase()
    }

    private fun showSortMenu() {
        val anchor = btnSortMode ?: return
        val p = PopupMenu(this, anchor)
        p.menu.add(0, 0, 0, "Ручной порядок")
        p.menu.add(0, 1, 1, "Название")
        p.menu.add(0, 2, 2, "Количество записей")
        p.menu.add(0, 3, 3, "Дата последней записи")
        p.setOnMenuItemClickListener { item ->
            filter.sortMode = when (item.itemId) {
                1 -> ObjectFilter.SORT_NAME
                2 -> ObjectFilter.SORT_RECORDS_COUNT
                3 -> ObjectFilter.SORT_LAST_RECORD
                else -> ObjectFilter.SORT_MANUAL
            }
            refreshButtons()
            true
        }
        p.show()
    }

    private fun showRecordsMenu() {
        val anchor = btnRecords ?: return
        val p = PopupMenu(this, anchor)
        val keys = listOf(
            ObjectFilter.RECORDS_ALL,
            ObjectFilter.RECORDS_WITH,
            ObjectFilter.RECORDS_EMPTY
        )
        keys.forEachIndexed { idx, k -> p.menu.add(0, idx, idx, ObjectFilter.recordsTitle(k)) }
        p.setOnMenuItemClickListener { item ->
            filter.hasRecords = keys.getOrElse(item.itemId) { ObjectFilter.RECORDS_ALL }
            refreshButtons()
            true
        }
        p.show()
    }

    private fun showUnreadMenu() {
        val anchor = btnUnread ?: return
        val p = PopupMenu(this, anchor)
        val keys = listOf(ObjectFilter.UNREAD_ALL, ObjectFilter.UNREAD_YES)
        keys.forEachIndexed { idx, k -> p.menu.add(0, idx, idx, ObjectFilter.unreadTitle(k)) }
        p.setOnMenuItemClickListener { item ->
            filter.hasUnread = keys.getOrElse(item.itemId) { ObjectFilter.UNREAD_ALL }
            refreshButtons()
            true
        }
        p.show()
    }

    private fun showMediaMenu() {
        val anchor = btnMedia ?: return
        val p = PopupMenu(this, anchor)
        val keys = listOf(
            ObjectFilter.MEDIA_ALL,
            ObjectFilter.MEDIA_PHOTO,
            ObjectFilter.MEDIA_VIDEO,
            ObjectFilter.MEDIA_DOC,
            ObjectFilter.MEDIA_NONE
        )
        keys.forEachIndexed { idx, k -> p.menu.add(0, idx, idx, ObjectFilter.mediaTitle(k)) }
        p.setOnMenuItemClickListener { item ->
            filter.media = keys.getOrElse(item.itemId) { ObjectFilter.MEDIA_ALL }
            refreshButtons()
            true
        }
        p.show()
    }

    private fun buildGroupBlocks() {
        val container = llGroups ?: return
        container.removeAllViews()

        val hintTv = TextView(this).apply {
            text = "Ничего не отмечено — показываются все группы"
            textSize = 12f
        }
        container.addView(hintTv)

        val cbUngrouped = CheckBox(this).apply {
            text = "Без группы"
            textSize = 14f
            isChecked = filter.includeUngrouped
            setOnCheckedChangeListener { _, checked ->
                filter.includeUngrouped = checked
            }
        }
        container.addView(cbUngrouped)

        if (groups.isEmpty()) {
            val tv = TextView(this).apply {
                text = "Групп объектов пока нет."
                textSize = 13f
            }
            container.addView(tv)
            return
        }

        for (g in groups) {
            val id = g.id
            val cb = CheckBox(this).apply {
                text = g.name ?: "Группа $id"
                textSize = 14f
                isChecked = filter.groupIds.contains(id)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) {
                        if (!filter.groupIds.contains(id)) filter.groupIds.add(id)
                    } else {
                        filter.groupIds.remove(id)
                    }
                }
            }
            container.addView(cb)
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onDestroy() {
        super.onDestroy()
        executor?.shutdownNow()
    }

    companion object {
        private const val EXTRA_SCOPE = "object_filter_scope"

        fun newIntent(context: Context?, scope: String): Intent =
            Intent(context, ObjectFilterActivity::class.java)
                .putExtra(EXTRA_SCOPE, scope)
    }
}