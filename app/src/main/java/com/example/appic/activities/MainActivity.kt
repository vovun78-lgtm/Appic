package com.example.appic.activities

import android.app.AlertDialog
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
import com.example.appic.adapters.HomeAdapter
import com.example.appic.database.DatabaseClient
import com.example.appic.database.models.Machine
import com.example.appic.database.models.MachineGroup
import com.example.appic.database.repository.FieldRepository
import com.example.appic.database.repository.MachineGroupRepository
import com.example.appic.database.repository.MachineRepository
import com.example.appic.utils.ExportImportHelper
import com.example.appic.utils.MaterialProgressDialog
import com.example.appic.utils.TextCapitalizer
import com.example.appic.utils.ThemeHelper
import com.example.appic.utils.filter.FilterStore
import com.example.appic.utils.filter.MachineStats
import com.example.appic.utils.filter.ObjectFilter
import com.example.appic.utils.filter.ObjectFilterEngine
import com.example.appic.viewmodels.ExportViewModel
import com.example.appic.viewmodels.ImportViewModel
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.concurrent.Volatile

class MainActivity : BaseActivity(), HomeAdapter.OnStartDragListener {

    private var recyclerView: RecyclerView? = null
    private var fabAddMachine: FloatingActionButton? = null
    private var fabAddGroup: FloatingActionButton? = null
    private var adapter: HomeAdapter? = null
    private var itemTouchHelper: ItemTouchHelper? = null

    private var machineRepository: MachineRepository? = null
    private var machineGroupRepository: MachineGroupRepository? = null
    private var fieldRepository: FieldRepository? = null
    private var dbClient: DatabaseClient? = null
    private val items: MutableList<Any?> = mutableListOf()

    // ===== ФИЛЬТРЫ И СОРТИРОВКА =====
    private val scope = FilterStore.objectsKey()
    private var filter = ObjectFilter()
    private var flatMode = false
    private var shownCount = 0
    private var totalCount = 0

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lightExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    @Volatile
    private var isDragging = false

    @Volatile
    private var refreshScheduled = false

    private var exportViewModel: ExportViewModel? = null
    private var importViewModel: ImportViewModel? = null
    private var progressDialog: MaterialProgressDialog? = null
    private var importProgressDialog: MaterialProgressDialog? = null

    private var exportingGroupId = -1
    private var exportingMachineId = -1

    private val filterLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { loadData() }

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

    private val machineExportLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val uri = result.data?.data
            if (uri != null && exportingMachineId != -1) {
                val id = exportingMachineId
                exportingMachineId = -1
                exportViewModel?.exportMachineToUri(uri, id)
                return@registerForActivityResult
            }
        }
        exportingMachineId = -1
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
        setContentView(R.layout.activity_main)

        if (savedInstanceState != null) {
            exportingGroupId = savedInstanceState.getInt(KEY_EXPORTING_GROUP_ID, -1)
            exportingMachineId = savedInstanceState.getInt(KEY_EXPORTING_MACHINE_ID, -1)
        }

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        supportActionBar?.setTitle(R.string.app_name)

        machineRepository = MachineRepository(this)
        machineGroupRepository = MachineGroupRepository(this)
        fieldRepository = FieldRepository(this)
        dbClient = DatabaseClient.getInstance(this)
        filter = FilterStore.loadObjects(this, scope)

        recyclerView = findViewById(R.id.recycler_machines)
        fabAddMachine = findViewById(R.id.btn_add_machine)
        fabAddGroup = findViewById(R.id.btn_add_machine_group)

        adapter = HomeAdapter(
            items,
            object : HomeAdapter.OnGroupClick {
                override fun onGroupClick(group: MachineGroup?) {
                    group ?: return
                    startActivity(MachineGroupActivity.newIntent(this@MainActivity, group.id, group.name))
                }
            },
            object : HomeAdapter.OnGroupLongClick {
                override fun onGroupLongClick(group: MachineGroup?) {
                    group ?: return
                    showGroupOptionsDialog(group)
                }
            },
            object : HomeAdapter.OnMachineClick {
                override fun onMachineClick(machine: Machine?) {
                    machine ?: return
                    startActivity(MachineDetailsActivity.newIntent(this@MainActivity, machine.id))
                }
            },
            object : HomeAdapter.OnMachineLongClick {
                override fun onMachineLongClick(machine: Machine?) {
                    machine ?: return
                    showMachineOptionsDialog(machine)
                }
            },
            this
        )

        recyclerView?.layoutManager = LinearLayoutManager(this)
        recyclerView?.adapter = adapter

        setupDragAndDrop()

        exportViewModel = ViewModelProvider(this)[ExportViewModel::class.java]
        importViewModel = ViewModelProvider(this)[ImportViewModel::class.java]
        observeExportState()
        observeImportState()

        fabAddMachine?.setOnClickListener {
            startActivity(Intent(this, AddMachineActivity::class.java))
        }
        fabAddGroup?.setOnClickListener { showCreateGroupDialog() }
    }

    /** Подзаголовок показывает состояние фильтра. */
    private fun updateSubtitle() {
        val ab = supportActionBar ?: return
        if (!flatMode) {
            ab.subtitle = null
            return
        }
        val n = ObjectFilterEngine.countFilters(filter)
        val parts = mutableListOf<String>()
        parts.add("Показано $shownCount из $totalCount")
        if (!ObjectFilterEngine.isManualOrder(filter)) parts.add("сортировка")
        if (n > 0) parts.add("фильтров: $n")
        ab.subtitle = parts.joinToString(" · ")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_EXPORTING_GROUP_ID, exportingGroupId)
        outState.putInt(KEY_EXPORTING_MACHINE_ID, exportingMachineId)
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
                ExportViewModel.OperationType.EXPORT_MACHINE_TO_URI -> {
                    Toast.makeText(
                        this,
                        if (result.success) R.string.archive_export_completed else R.string.archive_export_error,
                        Toast.LENGTH_SHORT
                    ).show()
                }
                ExportViewModel.OperationType.SHARE_GROUP,
                ExportViewModel.OperationType.SHARE_MACHINE -> {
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
                loadData()
            } else {
                Toast.makeText(this, R.string.status_import_error, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun setupDragAndDrop() {
        val callback: ItemTouchHelper.Callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
            override fun isLongPressDragEnabled(): Boolean = false

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                if (flatMode) return false
                val fromPos = viewHolder.absoluteAdapterPosition
                val toPos = target.absoluteAdapterPosition
                if (fromPos == toPos ||
                    fromPos == RecyclerView.NO_POSITION ||
                    toPos == RecyclerView.NO_POSITION
                ) return false
                if (fromPos >= items.size || toPos >= items.size) return false

                val fromItem = items[fromPos]
                val toItem = items[toPos]
                if (fromItem == null || toItem == null) return false
                if (fromItem is HomeAdapter.UngroupedHeader || toItem is HomeAdapter.UngroupedHeader) return false
                if (fromItem.javaClass != toItem.javaClass) return false

                adapter?.onItemMove(fromPos, toPos)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    isDragging = true
                } else if (actionState == ItemTouchHelper.ACTION_STATE_IDLE) {
                    isDragging = false
                }
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                viewHolder.itemView.animate().cancel()
                viewHolder.itemView.translationX = 0f
                viewHolder.itemView.translationY = 0f
                isDragging = false
                if (!flatMode) saveOrders()
                loadData()
            }
        }
        itemTouchHelper = ItemTouchHelper(callback)
        itemTouchHelper?.attachToRecyclerView(recyclerView)
    }

    private fun scheduleRefresh() {
        if (refreshScheduled) return
        refreshScheduled = true
        mainHandler.postDelayed({
            refreshScheduled = false
            loadData()
        }, 300)
    }

    private fun loadData() {
        filter = FilterStore.loadObjects(this, scope)
        val localFilter = filter.copyOf()
        try {
            lightExecutor.execute {
                val groups = (machineGroupRepository?.all ?: mutableListOf()).filterNotNull()
                val machines = (machineRepository?.all ?: mutableListOf()).filterNotNull()
                val ungrouped = (machineRepository?.ungrouped ?: mutableListOf()).filterNotNull()

                val flat = ObjectFilterEngine.isFlatMode(localFilter)
                val newItems = mutableListOf<Any?>()
                var shown = 0
                val total = machines.size

                if (!flat) {
                    newItems.addAll(groups)
                    if (groups.isNotEmpty() && ungrouped.isNotEmpty()) {
                        newItems.add(HomeAdapter.UngroupedHeader())
                    }
                    newItems.addAll(ungrouped)
                    shown = ungrouped.size
                } else {
                    var stats: Map<Int, MachineStats> = emptyMap()
                    val needRecords = ObjectFilterEngine.needRecordStats(localFilter)
                    val needMedia = ObjectFilterEngine.needMediaStats(localFilter)

                    if (needRecords || needMedia) {
                        val allFields = (dbClient?.fieldDao()?.getAllFields() ?: mutableListOf())
                            .filterNotNull()

                        var mediaKinds: Map<Int, Set<String>>? = null
                        if (needMedia) {
                            val mk = HashMap<Int, Set<String>>()
                            for (f in allFields) {
                                val kinds = mutableSetOf<String>()
                                val media = fieldRepository?.getMediaByFieldId(f.id) ?: listOf()
                                for (m in media.filterNotNull()) {
                                    m.type?.let { kinds.add(it) }
                                }
                                mk[f.id] = kinds
                            }
                            mediaKinds = mk
                        }

                        stats = ObjectFilterEngine.buildStats(
                            allFields,
                            machines.map { it.id }.toSet(),
                            mediaKinds
                        )
                    }

                    val filtered = ObjectFilterEngine.apply(machines, localFilter, stats)
                    shown = filtered.size
                    newItems.addAll(filtered)
                }

                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    if (isDragging) {
                        scheduleRefresh()
                        return@post
                    }
                    flatMode = flat
                    shownCount = shown
                    totalCount = total
                    items.clear()
                    items.addAll(newItems)
                    adapter?.notifyDataSetChanged()
                    updateSubtitle()
                    invalidateOptionsMenu()
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "loadData rejected", e)
        }
    }

    private fun saveOrders() {
        // при активном фильтре/сортировке порядок НЕ перезаписываем
        if (flatMode) return
        val groupSnapshot = mutableListOf<MachineGroup?>()
        val machineSnapshot = mutableListOf<Machine?>()
        for (item in items) {
            when (item) {
                is MachineGroup -> groupSnapshot.add(item)
                is Machine -> machineSnapshot.add(item)
            }
        }
        try {
            lightExecutor.execute {
                machineGroupRepository?.updateOrder(groupSnapshot)
                machineRepository?.updateOrder(machineSnapshot)
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "saveOrders rejected", e)
        }
    }

    private fun showMachineOptionsDialog(machine: Machine) {
        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_action_machine_title)
            .setItems(
                arrayOf(
                    getString(R.string.edit),
                    getString(R.string.delete),
                    getString(R.string.share),
                    getString(R.string.save)
                )
            ) { _, which ->
                when (which) {
                    0 -> {
                        val intent = Intent(this, AddMachineActivity::class.java)
                        intent.putExtra("machine_id", machine.id)
                        startActivity(intent)
                    }
                    1 -> confirmDeleteMachine(machine)
                    2 -> {
                        if (exportViewModel?.isOperationInProgress == true) {
                            Toast.makeText(this, R.string.status_operation_in_progress_short, Toast.LENGTH_SHORT).show()
                            return@setItems
                        }
                        exportViewModel?.shareMachine(machine.id, machine.name)
                    }
                    3 -> {
                        if (exportViewModel?.isOperationInProgress == true) {
                            Toast.makeText(this, R.string.status_operation_in_progress_short, Toast.LENGTH_SHORT).show()
                            return@setItems
                        }
                        exportingMachineId = machine.id
                        ExportImportHelper.exportMachineToUri(this, machineExportLauncher, machine.id, machine.name)
                    }
                }
            }
            .show()
    }

    private fun confirmDeleteMachine(machine: Machine) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_confirm)
            .setMessage(getString(R.string.dialog_delete_machine_message, machine.name))
            .setPositiveButton(R.string.yes) { _, _ ->
                try {
                    lightExecutor.execute {
                        machineRepository?.delete(machine.id)
                        mainHandler.post { loadData() }
                    }
                } catch (e: RejectedExecutionException) {
                    Log.w(TAG, "delete machine rejected", e)
                }
            }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    private fun showGroupOptionsDialog(group: MachineGroup) {
        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_action_group_title)
            .setItems(
                arrayOf(
                    getString(R.string.edit),
                    getString(R.string.delete),
                    getString(R.string.share),
                    getString(R.string.save)
                )
            ) { _, which ->
                when (which) {
                    0 -> showEditGroupDialog(group)
                    1 -> confirmDeleteGroup(group)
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

    private fun confirmDeleteGroup(group: MachineGroup) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_confirm)
            .setMessage(getString(R.string.dialog_delete_group_message, group.name))
            .setPositiveButton(R.string.yes) { _, _ ->
                try {
                    lightExecutor.execute {
                        machineGroupRepository?.delete(group.id)
                        mainHandler.post { loadData() }
                    }
                } catch (e: RejectedExecutionException) {
                    Log.w(TAG, "delete group rejected", e)
                }
            }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    private fun showEditGroupDialog(group: MachineGroup) {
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
                        machineGroupRepository?.update(group)
                        mainHandler.post { loadData() }
                    }
                } catch (e: RejectedExecutionException) {
                    Log.w(TAG, "update group rejected", e)
                }
            } else {
                Toast.makeText(this, R.string.dialog_group_name_empty, Toast.LENGTH_SHORT).show()
            }
        }
        builder.setNegativeButton(R.string.cancel, null)
        builder.show()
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
                        machineGroupRepository?.insertWithOrder(MachineGroup(0, name, 0))
                        mainHandler.post { loadData() }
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

    private fun shareArchive(uri: Uri?) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.archive_send_chooser_title)))
        mainHandler.postDelayed({ ExportImportHelper.cleanupTempShareFile(uri) }, SHARE_FILE_LIFETIME_MS)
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
        loadData()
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
        menuInflater.inflate(R.menu.menu_main, menu)
        val result = super.onCreateOptionsMenu(menu)
        menu.add(Menu.NONE, MENU_FILTER_ID, 20, "Фильтры")
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        menu.add(Menu.NONE, MENU_FILTER_RESET_ID, 21, "Сбросить фильтры")
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return result
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val n = ObjectFilterEngine.countFilters(filter)
        menu.findItem(MENU_FILTER_ID)?.title = if (n > 0) "Фильтры · $n" else "Фильтры"
        menu.findItem(MENU_FILTER_RESET_ID)?.isVisible = flatMode
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val id = item.itemId
        if (id == MENU_FILTER_ID) {
            filterLauncher.launch(ObjectFilterActivity.newIntent(this, scope))
            return true
        }
        if (id == MENU_FILTER_RESET_ID) {
            FilterStore.clear(this, scope)
            loadData()
            Toast.makeText(this, "Фильтры сброшены", Toast.LENGTH_SHORT).show()
            return true
        }
        if (id == R.id.action_export || id == R.id.action_export_date_range || id == R.id.action_import_data) {
            if (isAnyOperationInProgress) {
                Toast.makeText(this, R.string.status_operation_in_progress, Toast.LENGTH_SHORT).show()
                return true
            }
        }
        when (id) {
            R.id.action_export -> {
                showExportFileNameDialog()
                return true
            }
            R.id.action_export_date_range -> {
                startActivity(Intent(this, ExportDateRangeActivity::class.java))
                return true
            }
            R.id.action_import_data -> {
                showImportWarningDialog()
                return true
            }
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
                try { show() } catch (e: Exception) { Log.w(TAG, "show import progress failed", e) }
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
        progressDialog = null
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val KEY_EXPORTING_GROUP_ID = "exporting_group_id"
        private const val KEY_EXPORTING_MACHINE_ID = "exporting_machine_id"
        private const val SHARE_FILE_LIFETIME_MS = 5L * 60 * 1000
        private const val MENU_FILTER_ID = 9101
        private const val MENU_FILTER_RESET_ID = 9102
    }
}