package com.example.appic.activities

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.adapters.FieldsAdapter
import com.example.appic.database.DatabaseClient
import com.example.appic.database.models.Field
import com.example.appic.database.models.FieldTemplate
import com.example.appic.database.repository.FieldRepository
import com.example.appic.utils.ExportImportHelper
import com.example.appic.utils.FieldTransferHelper
import com.example.appic.utils.MaterialProgressDialog
import com.example.appic.utils.ThemeHelper
import com.example.appic.utils.filter.FilterStore
import com.example.appic.utils.filter.RecordFilter
import com.example.appic.utils.filter.RecordFilterEngine
import com.example.appic.viewmodels.ExportViewModel
import com.example.appic.viewmodels.ImportViewModel
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.util.Collections
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.concurrent.Volatile

class GroupFieldsActivity : BaseActivity(), FieldsAdapter.OnStartDragListener {

    private var machineId = 0
    private var groupId = 0
    private var groupName: String? = null

    private var recycler: RecyclerView? = null
    private var btnAdd: FloatingActionButton? = null
    private var fieldRepository: FieldRepository? = null
    private var dbClient: DatabaseClient? = null

    private val fields: MutableList<Field> = mutableListOf()
    private val templates: MutableList<FieldTemplate> = mutableListOf()
    private var adapter: FieldsAdapter? = null
    private var itemTouchHelper: ItemTouchHelper? = null

    // ===== ФИЛЬТРЫ =====
    private var scope: String = ""
    private var filter = RecordFilter()
    private var flatMode = false
    private var shownCount = 0
    private var totalCount = 0

    @Volatile
    private var isDragging = false

    @Volatile
    private var refreshScheduled = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lightExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var transferHelper: FieldTransferHelper? = null
    private var progressDialog: MaterialProgressDialog? = null
    private var exportViewModel: ExportViewModel? = null
    private var importViewModel: ImportViewModel? = null
    private var importProgressDialog: MaterialProgressDialog? = null

    private var exportingFieldId = -1

    private val filterLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { loadFields() }

    private val fieldExportLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val uri = result.data?.data
            if (uri != null && exportingFieldId != -1) {
                val id = exportingFieldId
                exportingFieldId = -1
                exportViewModel?.exportFieldToUri(uri, id)
                return@registerForActivityResult
            }
        }
        exportingFieldId = -1
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val uri = result.data?.data
            if (uri != null) exportViewModel?.exportAll(uri)
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val uri = result.data?.data
            if (uri != null) importViewModel?.startImport(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group_fields)

        if (savedInstanceState != null) {
            exportingFieldId = savedInstanceState.getInt(KEY_EXPORTING_FIELD_ID, -1)
        }

        machineId = intent.getIntExtra("machine_id", -1)
        groupId = intent.getIntExtra("group_id", -1)
        groupName = intent.getStringExtra("group_name")

        if (machineId == -1 || groupId == -1) {
            Toast.makeText(this, R.string.error_machine_or_group_not_specified, Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        scope = FilterStore.groupKey(groupId)
        filter = FilterStore.load(this, scope)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        supportActionBar?.apply {
            title = groupName
            setDisplayHomeAsUpEnabled(true)
        }

        fieldRepository = FieldRepository(this)
        dbClient = DatabaseClient.getInstance(this)
        transferHelper = FieldTransferHelper(this, lightExecutor, mainHandler)

        recycler = findViewById(R.id.recycler_group_fields)
        btnAdd = findViewById(R.id.btn_add_field)

        adapter = FieldsAdapter(
            fields,
            templates,
            object : FieldsAdapter.OnItemClickListener {
                override fun onItemClick(field: Field?) {
                    field?.let {
                        startActivity(AddEditFieldActivity.newIntent(this@GroupFieldsActivity, it.id, machineId, groupId))
                    }
                }
            },
            object : FieldsAdapter.OnItemLongClickListener {
                override fun onItemLongClick(field: Field?): Boolean {
                    field?.let { showFieldOptionsDialog(it) }
                    return true
                }
            },
            this
        )
        recycler?.layoutManager = LinearLayoutManager(this)
        recycler?.adapter = adapter

        val callback: ItemTouchHelper.Callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
            override fun isLongPressDragEnabled() = false

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                if (flatMode) return false
                val fromPos = viewHolder.absoluteAdapterPosition
                val toPos = target.absoluteAdapterPosition
                if (fromPos == RecyclerView.NO_POSITION || toPos == RecyclerView.NO_POSITION) return false
                if (fromPos < toPos) {
                    for (i in fromPos until toPos) Collections.swap(fields, i, i + 1)
                } else {
                    for (i in fromPos downTo toPos + 1) Collections.swap(fields, i, i - 1)
                }
                adapter?.notifyItemMoved(fromPos, toPos)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                isDragging = actionState == ItemTouchHelper.ACTION_STATE_DRAG
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                isDragging = false
                if (!flatMode) saveFieldsOrder()
                loadFields()
            }
        }
        itemTouchHelper = ItemTouchHelper(callback)
        itemTouchHelper?.attachToRecyclerView(recycler)

        exportViewModel = ViewModelProvider(this)[ExportViewModel::class.java]
        importViewModel = ViewModelProvider(this)[ImportViewModel::class.java]
        observeExportState()
        observeImportState()

        btnAdd?.setOnClickListener {
            startActivity(AddEditFieldActivity.newIntent(this@GroupFieldsActivity, -1, machineId, groupId))
        }
    }

    private fun updateSubtitle() {
        val ab = supportActionBar ?: return
        if (!flatMode) { ab.subtitle = null; return }
        val n = RecordFilterEngine.countFilters(filter)
        val parts = mutableListOf<String>()
        parts.add("Показано $shownCount из $totalCount")
        if (!RecordFilterEngine.isManualOrder(filter)) parts.add("сортировка")
        if (n > 0) parts.add("фильтров: $n")
        ab.subtitle = parts.joinToString(" · ")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_EXPORTING_FIELD_ID, exportingFieldId)
    }

    override fun onPause() {
        super.onPause()
        isDragging = false
    }

    private fun observeExportState() {
        exportViewModel?.getState()?.observe(this) { s ->
            if (s == null) return@observe
            if (s.inProgress) showProgressDialog(s.message) else dismissProgressDialog()
        }
        exportViewModel?.getResultEvent()?.observe(this) { event ->
            if (event == null) return@observe
            val result = event.contentIfNotHandled ?: return@observe
            dismissProgressDialog()
            when (result.operation) {
                ExportViewModel.OperationType.EXPORT_ALL,
                ExportViewModel.OperationType.EXPORT_FIELD_TO_URI -> {
                    Toast.makeText(
                        this,
                        if (result.success) R.string.archive_export_completed else R.string.archive_export_error,
                        Toast.LENGTH_SHORT
                    ).show()
                }
                ExportViewModel.OperationType.SHARE_FIELD -> {
                    if (result.success && result.sharedUri != null) shareArchive(result.sharedUri)
                    else Toast.makeText(this, R.string.status_archive_error, Toast.LENGTH_SHORT).show()
                }
                else -> {}
            }
        }
    }

    private fun observeImportState() {
        importViewModel?.getState()?.observe(this) { state ->
            if (state == null) return@observe
            if (state.inProgress) showOrUpdateImportProgressDialog(state.progress)
            else dismissImportProgressDialog()
        }
        importViewModel?.getFinishedEvent()?.observe(this) { event ->
            if (event == null) return@observe
            val success = event.contentIfNotHandled ?: return@observe
            dismissImportProgressDialog()
            if (success) {
                Toast.makeText(this, R.string.status_import_success, Toast.LENGTH_LONG).show()
                loadFields()
            } else {
                Toast.makeText(this, R.string.status_import_error, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun scheduleRefresh() {
        if (refreshScheduled) return
        refreshScheduled = true
        mainHandler.postDelayed({
            refreshScheduled = false
            loadFields()
        }, 300)
    }

    private fun loadFields() {
        filter = FilterStore.load(this, scope)
        val localFilter = filter.copyOf()
        try {
            lightExecutor.execute {
                val all = (fieldRepository?.getByGroupId(groupId) ?: mutableListOf()).filterNotNull()
                val newTemplates = dbClient?.fieldTemplateDao()?.all?.filterNotNull() ?: mutableListOf()
                val flat = RecordFilterEngine.isFlatMode(localFilter)

                val result: MutableList<Field>
                if (!flat) {
                    result = all.toMutableList()
                } else {
                    val mediaKinds = HashMap<Int, Set<String>>()
                    if (localFilter.media != RecordFilter.MEDIA_ALL) {
                        for (f in all) {
                            val kinds = mutableSetOf<String>()
                            val media = fieldRepository?.getMediaByFieldId(f.id) ?: listOf()
                            for (m in media.filterNotNull()) { m.type?.let { kinds.add(it) } }
                            mediaKinds[f.id] = kinds
                        }
                    }
                    result = RecordFilterEngine.apply(all, localFilter, newTemplates, mediaKinds)
                }
                val total = all.size
                val shown = result.size

                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    if (isDragging) { scheduleRefresh(); return@post }
                    flatMode = flat
                    shownCount = shown
                    totalCount = total
                    templates.clear()
                    templates.addAll(newTemplates)
                    fields.clear()
                    fields.addAll(result)
                    adapter?.updateTemplates(templates)
                    adapter?.notifyDataSetChanged()
                    updateSubtitle()
                    invalidateOptionsMenu()
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "loadFields rejected", e)
        }
    }

    private fun saveFieldsOrder() {
        if (flatMode) return
        val snapshot: MutableList<Field> = ArrayList(fields)
        try {
            lightExecutor.execute { fieldRepository?.updateOrder(snapshot, groupId) }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "saveOrder rejected", e)
        }
    }

    private fun startFieldTransfer(field: Field, mode: FieldTransferHelper.Mode) {
        transferHelper?.start(field, mode) { targetMachineId, targetGroupId ->
            try {
                lightExecutor.execute {
                    val ok = if (mode == FieldTransferHelper.Mode.MOVE) {
                        fieldRepository?.moveTo(field.id, targetMachineId, targetGroupId) ?: false
                    } else {
                        (fieldRepository?.copyTo(field.id, targetMachineId, targetGroupId) ?: -1L) > 0L
                    }
                    mainHandler.post {
                        if (isFinishing || isDestroyed) return@post
                        val msg = when {
                            ok && mode == FieldTransferHelper.Mode.MOVE -> "Запись перемещена"
                            ok -> "Запись скопирована"
                            mode == FieldTransferHelper.Mode.MOVE -> "Запись уже в этом месте"
                            else -> "Не удалось скопировать запись"
                        }
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                        loadFields()
                    }
                }
            } catch (e: RejectedExecutionException) {
                Log.w(TAG, "transfer rejected", e)
            }
        }
    }

    private fun showFieldOptionsDialog(field: Field) {
        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_action_field_title)
            .setItems(
                arrayOf(
                    getString(R.string.edit),
                    getString(R.string.delete),
                    getString(R.string.share),
                    getString(R.string.save),
                    "Переместить в…",
                    "Копировать в…"
                )
            ) { _, which ->
                when (which) {
                    0 -> startActivity(AddEditFieldActivity.newIntent(this@GroupFieldsActivity, field.id, machineId, groupId))
                    1 -> {
                        AlertDialog.Builder(this)
                            .setTitle(R.string.delete_confirm)
                            .setMessage(getString(R.string.dialog_delete_field_message, field.title))
                            .setPositiveButton(R.string.yes) { _, _ ->
                                try {
                                    lightExecutor.execute {
                                        fieldRepository?.delete(field.id)
                                        mainHandler.post { loadFields() }
                                    }
                                } catch (e: RejectedExecutionException) {
                                    Log.w(TAG, "delete rejected", e)
                                }
                            }
                            .setNegativeButton(R.string.no, null)
                            .show()
                    }
                    2 -> {
                        if (exportViewModel?.isOperationInProgress == true) {
                            Toast.makeText(this, R.string.status_operation_in_progress_short, Toast.LENGTH_SHORT).show()
                            return@setItems
                        }
                        exportViewModel?.shareField(field.id, field.title)
                    }
                    3 -> {
                        if (exportViewModel?.isOperationInProgress == true) {
                            Toast.makeText(this, R.string.status_operation_in_progress_short, Toast.LENGTH_SHORT).show()
                            return@setItems
                        }
                        exportingFieldId = field.id
                        ExportImportHelper.exportFieldToUri(this, fieldExportLauncher, field.id, field.title)
                    }
                    4 -> startFieldTransfer(field, FieldTransferHelper.Mode.MOVE)
                    5 -> startFieldTransfer(field, FieldTransferHelper.Mode.COPY)
                }
            }
            .show()
    }

    private fun shareArchive(uri: Uri?) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.archive_send_chooser_title)))
        mainHandler.postDelayed({ ExportImportHelper.cleanupTempShareFile(uri) }, SHARE_FILE_LIFETIME_MS)
    }

    override fun onStartDrag(viewHolder: FieldsAdapter.ViewHolder?) {
        if (flatMode) {
            Toast.makeText(
                this,
                "Перетаскивание выключено: активен фильтр или сортировка",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (viewHolder != null) itemTouchHelper?.startDrag(viewHolder)
    }

    override fun onResume() {
        super.onResume()
        loadFields()
        findViewById<Toolbar>(R.id.toolbar)?.let { ThemeHelper.applyToToolbar(it) }
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
        dismissProgressDialog()
        dismissImportProgressDialog()
        lightExecutor.shutdownNow()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val result = super.onCreateOptionsMenu(menu)
        menuInflater.inflate(R.menu.menu_main, menu)
        menu.add(Menu.NONE, MENU_FILTER_ID, 20, "Фильтры")
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        menu.add(Menu.NONE, MENU_FILTER_RESET_ID, 21, "Сбросить фильтры")
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return result
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val n = RecordFilterEngine.countFilters(filter)
        menu.findItem(MENU_FILTER_ID)?.title = if (n > 0) "Фильтры · $n" else "Фильтры"
        menu.findItem(MENU_FILTER_RESET_ID)?.isVisible = flatMode
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val id = item.itemId
        if (id == android.R.id.home) { finish(); return true }
        if (id == MENU_FILTER_ID) {
            filterLauncher.launch(RecordFilterActivity.newIntent(this, scope))
            return true
        }
        if (id == MENU_FILTER_RESET_ID) {
            FilterStore.clear(this, scope)
            loadFields()
            Toast.makeText(this, "Фильтры сброшены", Toast.LENGTH_SHORT).show()
            return true
        }
        if (id == R.id.action_settings) return super.onOptionsItemSelected(item)
        if (id == R.id.action_export || id == R.id.action_export_date_range || id == R.id.action_import_data) {
            if (isAnyOperationInProgress) {
                Toast.makeText(this, R.string.status_operation_in_progress, Toast.LENGTH_SHORT).show()
                return true
            }
        }
        when (id) {
            R.id.action_export -> { showExportFileNameDialog(); return true }
            R.id.action_export_date_range -> {
                startActivity(Intent(this, ExportDateRangeActivity::class.java)); return true
            }
            R.id.action_import_data -> { showImportWarningDialog(); return true }
        }
        return super.onOptionsItemSelected(item)
    }

    private val isAnyOperationInProgress: Boolean
        get() = (exportViewModel?.isOperationInProgress == true) || (importViewModel?.isImportInProgress == true)

    private fun showExportFileNameDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle(R.string.archive_name_dialog_title)
        val input = EditText(this)
        ThemeHelper.applyToEditText(input)
        input.setText(R.string.archive_default_name)
        builder.setView(input)
        builder.setPositiveButton(R.string.archive_export_btn) { _, _ ->
            var fileName = input.text.toString().trim()
            if (fileName.isEmpty()) fileName = getString(R.string.archive_default_name)
            if (!fileName.endsWith(".zip")) fileName += ".zip"
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/zip"
                putExtra(Intent.EXTRA_TITLE, fileName)
            }
            exportLauncher.launch(intent)
        }
        builder.setNegativeButton(R.string.cancel, null)
        builder.show()
    }

    private fun showImportWarningDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_import_title)
            .setMessage(R.string.dialog_import_message)
            .setPositiveButton(R.string.dialog_import_continue) { _, _ ->
                ExportImportHelper.importData(this, importLauncher)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showOrUpdateImportProgressDialog(percent: Int) {
        if (importProgressDialog?.isShowing != true) {
            if (isFinishing || isDestroyed) return
            importProgressDialog = MaterialProgressDialog(this).apply {
                setProgressStyle(MaterialProgressDialog.STYLE_HORIZONTAL)
                setMessage(getString(R.string.progress_importing))
                setCancelable(false)
                setMax(100)
                try { show() } catch (ignored: Exception) {}
            }
        }
        importProgressDialog?.setProgress(percent)
        importProgressDialog?.setMessage(getString(R.string.progress_importing_percent, percent))
    }

    private fun dismissImportProgressDialog() {
        if (importProgressDialog?.isShowing == true) {
            try { importProgressDialog?.dismiss() } catch (ignored: Exception) {}
        }
        importProgressDialog = null
    }

    private fun showProgressDialog(message: String?) {
        if (isFinishing || isDestroyed) return
        if (progressDialog?.isShowing == true) progressDialog?.dismiss()
        progressDialog = MaterialProgressDialog(this).apply {
            setMessage(message)
            setCancelable(false)
            try { show() } catch (ignored: Exception) {}
        }
    }

    private fun dismissProgressDialog() {
        if (progressDialog?.isShowing == true) {
            try { progressDialog?.dismiss() } catch (ignored: Exception) {}
        }
    }

    companion object {
        private const val TAG = "GroupFieldsActivity"
        private const val KEY_EXPORTING_FIELD_ID = "exporting_field_id"
        private const val SHARE_FILE_LIFETIME_MS = 5L * 60 * 1000
        private const val MENU_FILTER_ID = 9101
        private const val MENU_FILTER_RESET_ID = 9102

        fun newIntent(context: Context?, machineId: Int, groupId: Int, groupName: String?): Intent {
            val i = Intent(context, GroupFieldsActivity::class.java)
            i.putExtra("machine_id", machineId)
            i.putExtra("group_id", groupId)
            i.putExtra("group_name", groupName)
            return i
        }
    }
}