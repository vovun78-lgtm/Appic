package com.example.appic.activities

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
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
import com.example.appic.adapters.MachineDetailsAdapter
import com.example.appic.adapters.MachineDetailsAdapter.FieldViewHolder
import com.example.appic.database.DatabaseClient
import com.example.appic.database.models.Field
import com.example.appic.database.models.FieldTemplate
import com.example.appic.database.models.Group
import com.example.appic.database.repository.FieldRepository
import com.example.appic.database.repository.GroupRepository
import com.example.appic.database.repository.MachineRepository
import com.example.appic.utils.ExportImportHelper
import com.example.appic.utils.FieldTransferHelper
import com.example.appic.utils.MaterialProgressDialog
import com.example.appic.utils.TermsHelper
import com.example.appic.utils.TextCapitalizer
import com.example.appic.utils.ThemeHelper
import com.example.appic.utils.filter.FilterStore
import com.example.appic.utils.filter.RecordFilter
import com.example.appic.utils.filter.RecordFilterEngine
import com.example.appic.viewmodels.ExportViewModel
import com.example.appic.viewmodels.ImportViewModel
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.concurrent.Volatile

class MachineDetailsActivity : BaseActivity(), MachineDetailsAdapter.OnStartDragListener {

    private var machineId = 0
    private var recycler: RecyclerView? = null
    private var btnAdd: FloatingActionButton? = null
    private var btnAddGroup: FloatingActionButton? = null
    private var fieldRepository: FieldRepository? = null
    private var groupRepository: GroupRepository? = null
    private var machineRepository: MachineRepository? = null
    private var dbClient: DatabaseClient? = null

    private val items: MutableList<Any?> = mutableListOf()
    private val templates: MutableList<FieldTemplate> = mutableListOf()
    private var adapter: MachineDetailsAdapter? = null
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

    private var lastDraggedCenterX = 0f
    private var lastDraggedCenterY = 0f
    private var hasDraggedPosition = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lightExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var transferHelper: FieldTransferHelper? = null
    private var progressDialog: MaterialProgressDialog? = null
    private var exportViewModel: ExportViewModel? = null
    private var importViewModel: ImportViewModel? = null
    private var importProgressDialog: MaterialProgressDialog? = null

    private var exportingGroupId = -1
    private var exportingFieldId = -1

    private val filterLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { loadItems() }

    private val groupExportLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val uri = result.data?.data
            if (uri != null && exportingGroupId != -1) {
                val id = exportingGroupId
                exportingGroupId = -1
                exportViewModel?.exportGroupToUri(uri, id)
                return@registerForActivityResult
            }
        }
        exportingGroupId = -1
    }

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
        setContentView(R.layout.activity_machine_details)

        if (savedInstanceState != null) {
            exportingGroupId = savedInstanceState.getInt(KEY_EXPORTING_GROUP_ID, -1)
            exportingFieldId = savedInstanceState.getInt(KEY_EXPORTING_FIELD_ID, -1)
        }

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        machineId = intent.getIntExtra("machine_id", -1)
        if (machineId == -1) {
            Toast.makeText(this, R.string.error_machine_not_specified, Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        scope = FilterStore.machineKey(machineId)
        filter = FilterStore.load(this, scope)

        fieldRepository = FieldRepository(this)
        groupRepository = GroupRepository(this)
        machineRepository = MachineRepository(this)
        dbClient = DatabaseClient.getInstance(this)
        transferHelper = FieldTransferHelper(this, lightExecutor, mainHandler)

        loadMachineTitle()

        recycler = findViewById(R.id.recycler_fields)
        btnAdd = findViewById(R.id.btn_add_field)
        btnAddGroup = findViewById(R.id.btn_add_group)

        adapter = MachineDetailsAdapter(
            items,
            templates,
            object : MachineDetailsAdapter.OnGroupClickListener {
                override fun onGroupClick(group: Group?) {
                    group?.let {
                        startActivity(GroupFieldsActivity.newIntent(this@MachineDetailsActivity, machineId, it.id, it.name))
                    }
                }
                override fun onGroupLongClick(group: Group?) {
                    group?.let { showGroupOptionsDialog(it) }
                }
            },
            object : MachineDetailsAdapter.OnFieldClickListener {
                override fun onFieldClick(field: Field?) {
                    field?.let {
                        startActivity(AddEditFieldActivity.newIntent(this@MachineDetailsActivity, it.id, machineId, it.groupId))
                    }
                }
            },
            object : MachineDetailsAdapter.OnFieldLongClickListener {
                override fun onFieldLongClick(field: Field?): Boolean {
                    field?.let { showFieldOptionsDialog(it) }
                    return true
                }
            },
            this
        )
        recycler?.layoutManager = LinearLayoutManager(this)
        recycler?.adapter = adapter

        exportViewModel = ViewModelProvider(this)[ExportViewModel::class.java]
        importViewModel = ViewModelProvider(this)[ImportViewModel::class.java]
        observeExportState()
        observeImportState()

        setupDragAndDrop()

        btnAdd?.setOnClickListener {
            startActivity(AddEditFieldActivity.newIntent(this@MachineDetailsActivity, -1, machineId, 0))
        }
        btnAddGroup?.setOnClickListener { showCreateGroupDialog() }
    }

    private fun loadMachineTitle() {
        supportActionBar?.title = TermsHelper.getFieldPlural(this)
    }

    /** Подзаголовок показывает состояние фильтра. */
    private fun updateSubtitle() {
        val ab = supportActionBar ?: return
        if (!flatMode) {
            ab.subtitle = null
            return
        }
        val n = RecordFilterEngine.countFilters(filter)
        val parts = mutableListOf<String>()
        parts.add("Показано $shownCount из $totalCount")
        if (!RecordFilterEngine.isManualOrder(filter)) parts.add("сортировка")
        if (n > 0) parts.add("фильтров: $n")
        ab.subtitle = parts.joinToString(" · ")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_EXPORTING_GROUP_ID, exportingGroupId)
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
                ExportViewModel.OperationType.EXPORT_GROUP_TO_URI,
                ExportViewModel.OperationType.EXPORT_FIELD_TO_URI -> {
                    Toast.makeText(
                        this,
                        if (result.success) R.string.archive_export_completed else R.string.archive_export_error,
                        Toast.LENGTH_SHORT
                    ).show()
                }
                ExportViewModel.OperationType.SHARE_GROUP,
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
                loadItems()
            } else {
                Toast.makeText(this, R.string.status_import_error, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun setupDragAndDrop() {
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
                if (fromPos == toPos || fromPos == RecyclerView.NO_POSITION || toPos == RecyclerView.NO_POSITION) return false
                val fromType = viewHolder.itemViewType
                val toType = target.itemViewType
                if (fromType == MachineDetailsAdapter.TYPE_GROUP && toType == MachineDetailsAdapter.TYPE_GROUP) {
                    adapter?.onItemMove(fromPos, toPos)
                    return true
                }
                if (fromType == MachineDetailsAdapter.TYPE_FIELD && toType == MachineDetailsAdapter.TYPE_FIELD) {
                    adapter?.onItemMove(fromPos, toPos)
                    return true
                }
                return false
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

            override fun onChildDraw(
                c: Canvas, recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean
            ) {
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && isCurrentlyActive) {
                    val draggedView = viewHolder.itemView
                    lastDraggedCenterX = draggedView.x + draggedView.width / 2f
                    lastDraggedCenterY = draggedView.y + draggedView.height / 2f
                    hasDraggedPosition = true
                }
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                viewHolder.itemView.animate().cancel()
                viewHolder.itemView.translationX = 0f
                viewHolder.itemView.translationY = 0f
                val currentPos = viewHolder.absoluteAdapterPosition
                if (currentPos != RecyclerView.NO_POSITION) {
                    recyclerView.layoutManager?.scrollToPosition(currentPos)
                }
                isDragging = false
                // ВАЖНО: в плоском режиме порядок не сохраняем
                if (!flatMode) saveOrders()
                if (!flatMode && hasDraggedPosition && viewHolder is FieldViewHolder) {
                    val targetView = recyclerView.findChildViewUnder(lastDraggedCenterX, lastDraggedCenterY)
                    if (targetView != null && targetView !== viewHolder.itemView) {
                        val targetHolder = recyclerView.getChildViewHolder(targetView)
                        if (targetHolder is MachineDetailsAdapter.GroupViewHolder) {
                            val targetPos = targetHolder.absoluteAdapterPosition
                            if (targetPos != RecyclerView.NO_POSITION && targetPos < items.size) {
                                val obj = items[targetPos]
                                if (obj is Group) {
                                    val draggedPos = viewHolder.absoluteAdapterPosition
                                    if (draggedPos != RecyclerView.NO_POSITION && draggedPos < items.size && items[draggedPos] is Field) {
                                        val draggedField = items[draggedPos] as Field
                                        hasDraggedPosition = false
                                        showMoveToGroupDialog(draggedField, obj)
                                        return
                                    }
                                }
                            }
                        }
                    }
                }
                hasDraggedPosition = false
                loadItems()
            }

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    isDragging = true
                    hasDraggedPosition = false
                } else if (actionState == ItemTouchHelper.ACTION_STATE_IDLE) {
                    isDragging = false
                }
            }
        }
        itemTouchHelper = ItemTouchHelper(callback)
        itemTouchHelper?.attachToRecyclerView(recycler)
    }

    private fun scheduleRefresh() {
        if (refreshScheduled) return
        refreshScheduled = true
        mainHandler.postDelayed({
            refreshScheduled = false
            loadItems()
        }, 300)
    }

    private fun showMoveToGroupDialog(field: Field, group: Group) {
        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_move_to_group_title)
            .setMessage(getString(R.string.dialog_move_field_to_group_message, field.title ?: "", group.name ?: ""))
            .setPositiveButton(R.string.yes) { _, _ ->
                try {
                    lightExecutor.execute {
                        fieldRepository?.moveToGroup(field.id, group.id)
                        mainHandler.post { loadItems() }
                    }
                } catch (e: RejectedExecutionException) {
                    Log.w(TAG, "move rejected", e)
                }
            }
            .setNegativeButton(R.string.no) { _, _ -> loadItems() }
            .show()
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
                        loadItems()
                    }
                }
            } catch (e: RejectedExecutionException) {
                Log.w(TAG, "transfer rejected", e)
            }
        }
    }

    private fun loadItems() {
        filter = FilterStore.load(this, scope)
        val localFilter = filter.copyOf()
        try {
            lightExecutor.execute {
                val groups = (groupRepository?.getByMachineId(machineId) ?: mutableListOf()).filterNotNull()
                val ungrouped = (fieldRepository?.getByMachineId(machineId) ?: mutableListOf()).filterNotNull()
                val loadedTemplates = dbClient?.fieldTemplateDao()?.all?.filterNotNull() ?: mutableListOf()

                val newItems: MutableList<Any?> = mutableListOf()
                var shown = 0
                var total = 0
                val flat = RecordFilterEngine.isFlatMode(localFilter)

                if (!flat) {
                    newItems.addAll(groups)
                    if (groups.isNotEmpty() && ungrouped.isNotEmpty()) {
                        newItems.add(MachineDetailsAdapter.SectionDivider())
                    }
                    newItems.addAll(ungrouped)
                    shown = ungrouped.size
                    total = ungrouped.size
                } else {
                    // собираем ВСЕ записи объекта, включая лежащие в группах
                    val all = mutableListOf<Field>()
                    all.addAll(ungrouped)
                    for (g in groups) {
                        val inside = (fieldRepository?.getByGroupId(g.id) ?: mutableListOf()).filterNotNull()
                        all.addAll(inside)
                    }
                    total = all.size

                    val mediaKinds = HashMap<Int, Set<String>>()
                    if (localFilter.media != RecordFilter.MEDIA_ALL) {
                        for (f in all) {
                            val kinds = mutableSetOf<String>()
                            val media = fieldRepository?.getMediaByFieldId(f.id) ?: listOf()
                            for (m in media.filterNotNull()) {
                                m.type?.let { kinds.add(it) }
                            }
                            mediaKinds[f.id] = kinds
                        }
                    }
                    val filtered = RecordFilterEngine.apply(all, localFilter, loadedTemplates, mediaKinds)
                    shown = filtered.size
                    newItems.addAll(filtered)
                }

                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    if (isDragging) { scheduleRefresh(); return@post }
                    flatMode = flat
                    shownCount = shown
                    totalCount = total
                    templates.clear()
                    templates.addAll(loadedTemplates)
                    items.clear()
                    items.addAll(newItems)
                    adapter?.updateTemplates(templates)
                    adapter?.updateItems(items)
                    updateSubtitle()
                    invalidateOptionsMenu()
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "loadItems rejected", e)
        }
    }

    private fun saveOrders() {
        if (flatMode) return
        val groupSnapshot: MutableList<Group?> = items.filterIsInstance<Group>().toMutableList()
        val fieldSnapshot: MutableList<Field> = items.filterIsInstance<Field>().toMutableList()
        try {
            lightExecutor.execute {
                if (groupSnapshot.isNotEmpty()) groupRepository?.updateOrder(groupSnapshot)
                if (fieldSnapshot.isNotEmpty()) fieldRepository?.updateOrder(fieldSnapshot, 0)
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "saveOrders rejected", e)
        }
    }

    private fun showGroupOptionsDialog(group: Group) {
        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_action_group_title)
            .setItems(
                arrayOf(getString(R.string.edit), getString(R.string.delete), getString(R.string.share), getString(R.string.save))
            ) { _, which ->
                when (which) {
                    0 -> showEditGroupDialog(group)
                    1 -> {
                        AlertDialog.Builder(this)
                            .setTitle(R.string.delete_confirm)
                            .setMessage(getString(R.string.dialog_delete_group_message, group.name ?: ""))
                            .setPositiveButton(R.string.yes) { _, _ ->
                                try {
                                    lightExecutor.execute {
                                        groupRepository?.delete(group.id)
                                        mainHandler.post { loadItems() }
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
                        exportViewModel?.shareGroup(group.id, group.name)
                    }
                    3 -> {
                        if (exportViewModel?.isOperationInProgress == true) {
                            Toast.makeText(this, R.string.status_operation_in_progress_short, Toast.LENGTH_SHORT).show()
                            return@setItems
                        }
                        exportingGroupId = group.id
                        ExportImportHelper.exportGroupToUri(this, groupExportLauncher, group.id, group.name)
                    }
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

    private fun showEditGroupDialog(group: Group) {
        val builder = AlertDialog.Builder(this)
        builder.setTitle(R.string.dialog_edit_group_title)
        val input = EditText(this)
        ThemeHelper.applyToEditText(input)
        TextCapitalizer.apply(input)
        input.setText(group.name)
        builder.setView(input)
        builder.setPositiveButton(R.string.save) { _, _ ->
            val newName = TextCapitalizer.capitalizeSentences(input.text.toString().trim())
            if (!newName.isNullOrEmpty()) {
                group.name = newName
                try {
                    lightExecutor.execute {
                        groupRepository?.update(group)
                        mainHandler.post { loadItems() }
                    }
                } catch (e: RejectedExecutionException) {
                    Log.w(TAG, "update rejected", e)
                }
            } else {
                Toast.makeText(this, R.string.dialog_group_name_empty, Toast.LENGTH_SHORT).show()
            }
        }
        builder.setNegativeButton(R.string.cancel, null)
        builder.show()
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
                    0 -> startActivity(AddEditFieldActivity.newIntent(this@MachineDetailsActivity, field.id, machineId, field.groupId))
                    1 -> {
                        AlertDialog.Builder(this)
                            .setTitle(R.string.delete_confirm)
                            .setMessage(getString(R.string.dialog_delete_field_message, field.title ?: ""))
                            .setPositiveButton(R.string.yes) { _, _ ->
                                try {
                                    lightExecutor.execute {
                                        fieldRepository?.delete(field.id)
                                        mainHandler.post { loadItems() }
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

    override fun onStartDrag(viewHolder: RecyclerView.ViewHolder?) {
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
        loadItems()
        loadMachineTitle()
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
            loadItems()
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
                try { show() } catch (e: Exception) { Log.w(TAG, "show progress failed", e) }
            }
        }
        importProgressDialog?.setProgress(percent)
        importProgressDialog?.setMessage(getString(R.string.progress_importing_percent, percent))
    }

    private fun dismissImportProgressDialog() {
        if (importProgressDialog?.isShowing == true) {
            try { importProgressDialog?.dismiss() } catch (e: Exception) { Log.w(TAG, "dismiss import progress failed", e) }
        }
        importProgressDialog = null
    }

    private fun showProgressDialog(message: String?) {
        if (isFinishing || isDestroyed) return
        if (progressDialog?.isShowing == true) progressDialog?.dismiss()
        progressDialog = MaterialProgressDialog(this).apply {
            setMessage(message)
            setCancelable(false)
            try { show() } catch (e: Exception) { Log.w(TAG, "show progress failed", e) }
        }
    }

    private fun dismissProgressDialog() {
        if (progressDialog?.isShowing == true) {
            try { progressDialog?.dismiss() } catch (e: Exception) { Log.w(TAG, "dismiss progress failed", e) }
        }
    }

    private fun showCreateGroupDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle(R.string.dialog_new_group_title)
        val input = EditText(this)
        ThemeHelper.applyToEditText(input)
        TextCapitalizer.apply(input)
        builder.setView(input)
        builder.setPositiveButton(R.string.create) { _, _ ->
            val name = TextCapitalizer.capitalizeSentences(input.text.toString().trim())
            if (!name.isNullOrEmpty()) {
                try {
                    lightExecutor.execute {
                        groupRepository?.insertWithOrder(Group(0, machineId, name, 0))
                        mainHandler.post { loadItems() }
                    }
                } catch (e: RejectedExecutionException) {
                    Log.w(TAG, "create group rejected", e)
                }
            } else {
                Toast.makeText(this, R.string.dialog_enter_name, Toast.LENGTH_SHORT).show()
            }
        }
        builder.setNegativeButton(R.string.cancel, null)
        builder.show()
    }

    companion object {
        private const val TAG = "MachineDetailsActivity"
        private const val KEY_EXPORTING_GROUP_ID = "exporting_group_id"
        private const val KEY_EXPORTING_FIELD_ID = "exporting_field_id"
        private const val SHARE_FILE_LIFETIME_MS = 5L * 60 * 1000
        private const val MENU_FILTER_ID = 9101
        private const val MENU_FILTER_RESET_ID = 9102

        fun newIntent(context: Context?, machineId: Int): Intent {
            val i = Intent(context, MachineDetailsActivity::class.java)
            i.putExtra("machine_id", machineId)
            return i
        }
    }
}