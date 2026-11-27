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
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.appic.R
import com.example.appic.adapters.MachinesAdapter
import com.example.appic.database.models.Machine
import com.example.appic.database.repository.MachineGroupRepository
import com.example.appic.database.repository.MachineRepository
import com.example.appic.utils.ExportImportHelper
import com.example.appic.utils.MaterialProgressDialog
import com.example.appic.utils.TextCapitalizer
import com.example.appic.utils.ThemeHelper
import com.example.appic.viewmodels.ExportViewModel
import com.example.appic.viewmodels.ImportViewModel
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.util.Collections
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class MachineGroupActivity : BaseActivity(), MachinesAdapter.OnStartDragListener {

    private var groupId = 0
    private var groupName: String? = null
    private var recycler: RecyclerView? = null
    private var btnAdd: FloatingActionButton? = null
    private var adapter: MachinesAdapter? = null
    private var machineRepository: MachineRepository? = null
    private var machineGroupRepository: MachineGroupRepository? = null
    private val machines: MutableList<Machine> = mutableListOf()
    private var itemTouchHelper: ItemTouchHelper? = null
    private val lightExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var exportViewModel: ExportViewModel? = null
    private var importViewModel: ImportViewModel? = null
    private var progressDialog: MaterialProgressDialog? = null
    private var importProgressDialog: MaterialProgressDialog? = null
    private var exportingMachineId = -1

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val uri = result.data?.data
            if (uri != null) exportViewModel?.exportAll(uri)
        }
    }

    private val machineSaveLauncher = registerForActivityResult(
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
        setContentView(R.layout.activity_machine_group)

        groupId = intent.getIntExtra("machine_group_id", -1)
        groupName = intent.getStringExtra("machine_group_name")

        if (savedInstanceState != null) {
            val savedName = savedInstanceState.getString(KEY_GROUP_NAME_SAVED)
            if (savedName != null) groupName = savedName
            exportingMachineId = savedInstanceState.getInt(KEY_EXPORTING_MACHINE_ID, -1)
        }

        if (groupId == -1) {
            Toast.makeText(this, R.string.error_group_not_found, Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)

        supportActionBar?.apply {
            title = groupName ?: getString(R.string.type_group)
            setDisplayHomeAsUpEnabled(true)
        }

        toolbar.post {
            for (i in 0 until toolbar.childCount) {
                if (toolbar.getChildAt(i) is TextView) {
                    // ✅ Trailing lambda вместо冗余 SAM-конструктора OnLongClickListener
                    toolbar.getChildAt(i).setOnLongClickListener {
                        showGroupOptionsDialog()
                        true
                    }
                    break
                }
            }
        }

        machineRepository = MachineRepository(this)
        machineGroupRepository = MachineGroupRepository(this)

        recycler = findViewById(R.id.recycler_group_machines)
        recycler?.layoutManager = LinearLayoutManager(this)
        btnAdd = findViewById(R.id.btn_add_machine)

        adapter = MachinesAdapter(
            machines,
            object : MachinesAdapter.OnItemClickListener {
                override fun onItemClick(machine: Machine?) {
                    machine?.let { startActivity(MachineDetailsActivity.newIntent(this@MachineGroupActivity, it.id)) }
                }
            },
            object : MachinesAdapter.OnItemLongClickListener {
                override fun onItemLongClick(machine: Machine?, position: Int) {
                    machine?.let { showMachineOptionsDialog(it) }
                }
            },
            this
        )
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
                val fromPos = viewHolder.absoluteAdapterPosition
                val toPos = target.absoluteAdapterPosition
                if (fromPos == RecyclerView.NO_POSITION || toPos == RecyclerView.NO_POSITION) return false
                if (fromPos < toPos) {
                    for (i in fromPos until toPos) Collections.swap(machines, i, i + 1)
                } else {
                    for (i in fromPos downTo toPos + 1) Collections.swap(machines, i, i - 1)
                }
                adapter?.notifyItemMoved(fromPos, toPos)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                saveOrder()
            }
        }
        itemTouchHelper = ItemTouchHelper(callback)
        itemTouchHelper?.attachToRecyclerView(recycler)

        btnAdd?.setOnClickListener {
            startActivity(AddMachineActivity.newIntentInGroup(this, groupId))
        }

        exportViewModel = ViewModelProvider(this)[ExportViewModel::class.java]
        importViewModel = ViewModelProvider(this)[ImportViewModel::class.java]
        observeExportState()
        observeImportState()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_GROUP_NAME_SAVED, groupName)
        outState.putInt(KEY_EXPORTING_MACHINE_ID, exportingMachineId)
    }

    private fun showGroupOptionsDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_action_group_title)
            .setItems(arrayOf(getString(R.string.rename), getString(R.string.delete))) { _, which ->
                when (which) {
                    0 -> showRenameDialog()
                    1 -> confirmDeleteGroup()
                }
            }
            .show()
    }

    private fun saveOrder() {
        // ✅ MachineRepository.updateOrder принимает MutableList<Machine?>
        val snapshot: MutableList<Machine?> = ArrayList(machines)
        try {
            lightExecutor.execute { machineRepository?.updateOrder(snapshot) }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "saveOrder rejected", e)
        }
    }

    override fun onStartDrag(viewHolder: MachinesAdapter.ViewHolder?) {
        if (viewHolder != null) itemTouchHelper?.startDrag(viewHolder)
    }

    // Полная перезагрузка списка из БД (clear + addAll): количество и состав
    // элементов меняются произвольно, поэтому notifyDataSetChanged здесь оправдан.
    @Suppress("NotifyDataSetChanged")
    private fun loadMachines() {
        try {
            lightExecutor.execute {
                val list = machineRepository?.getByGroupId(groupId)?.filterNotNull() ?: mutableListOf()
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    machines.clear()
                    machines.addAll(list)
                    adapter?.notifyDataSetChanged()
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "loadMachines rejected", e)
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
                    getString(R.string.save),
                    getString(R.string.action_move_to_group)
                )
            ) { _, which ->
                when (which) {
                    0 -> startActivity(AddMachineActivity.newIntent(this, machine.id, machine.name))
                    1 -> {
                        AlertDialog.Builder(this)
                            .setTitle(R.string.delete_confirm)
                            .setMessage(getString(R.string.dialog_delete_machine_message, machine.name ?: ""))
                            .setPositiveButton(R.string.yes) { _, _ ->
                                try {
                                    lightExecutor.execute {
                                        machineRepository?.delete(machine.id)
                                        mainHandler.post { loadMachines() }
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
                        exportViewModel?.shareMachine(machine.id, machine.name)
                    }
                    3 -> {
                        if (exportViewModel?.isOperationInProgress == true) {
                            Toast.makeText(this, R.string.status_operation_in_progress_short, Toast.LENGTH_SHORT).show()
                            return@setItems
                        }
                        exportingMachineId = machine.id
                        ExportImportHelper.exportMachineToUri(this, machineSaveLauncher, machine.id, machine.name)
                    }
                    4 -> showMoveToOtherGroupDialog(machine)
                }
            }
            .show()
    }

    private fun showMoveToOtherGroupDialog(machine: Machine) {
        try {
            lightExecutor.execute {
                val allGroups = machineGroupRepository?.all?.filterNotNull() ?: mutableListOf()
                val otherGroups = allGroups.filter { it.id != groupId }
                mainHandler.post {
                    if (isFinishing || isDestroyed) return@post
                    val names = arrayOfNulls<String>(otherGroups.size + 1)
                    names[0] = if (getString(R.string.ungrouped_machines).trim().isEmpty()) "Без группы" else getString(R.string.ungrouped_machines)
                    for (i in otherGroups.indices) names[i + 1] = otherGroups[i].name
                    AlertDialog.Builder(this)
                        .setTitle(R.string.dialog_move_machine_title)
                        .setItems(names) { _, idx ->
                            val targetGroupId = if (idx == 0) 0 else otherGroups[idx - 1].id
                            try {
                                lightExecutor.execute {
                                    machineRepository?.moveToGroup(machine.id, targetGroupId)
                                    mainHandler.post { loadMachines() }
                                }
                            } catch (e: RejectedExecutionException) {
                                Log.w(TAG, "move rejected", e)
                            }
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "load groups rejected", e)
        }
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

    override fun onResume() {
        super.onResume()
        loadMachines()
        findViewById<Toolbar>(R.id.toolbar)?.let { ThemeHelper.applyToToolbar(it) }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val result = super.onCreateOptionsMenu(menu)
        menuInflater.inflate(R.menu.menu_main, menu)
        return result
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val id = item.itemId
        if (id == android.R.id.home) {
            finish()
            return true
        }
        if (id == R.id.action_settings) return super.onOptionsItemSelected(item)

        if (id == R.id.action_export || id == R.id.action_export_date_range || id == R.id.action_import_data) {
            if (isAnyOperationInProgress) {
                Toast.makeText(this, R.string.status_operation_in_progress, Toast.LENGTH_SHORT).show()
                return true
            }
        }

        // ✅ Cascade 'if' заменён на 'when'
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
                ExportViewModel.OperationType.EXPORT_MACHINE_TO_URI -> {
                    Toast.makeText(this, if (result.success) R.string.archive_export_completed else R.string.archive_export_error, Toast.LENGTH_SHORT).show()
                }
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
                loadMachines()
            } else {
                Toast.makeText(this, R.string.status_import_error, Toast.LENGTH_LONG).show()
            }
        }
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
    }

    private fun showRenameDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle(R.string.dialog_rename_group_title)
        val input = EditText(this)
        ThemeHelper.applyToEditText(input)
        TextCapitalizer.apply(input)
        input.setText(groupName)
        builder.setView(input)
        builder.setPositiveButton(R.string.save) { _, _ ->
            // ✅ capitalizeSentences() возвращает String? — isNullOrEmpty() вместо isNotEmpty()
            val newName = TextCapitalizer.capitalizeSentences(input.text.toString().trim())
            if (!newName.isNullOrEmpty()) {
                try {
                    lightExecutor.execute {
                        val g = machineGroupRepository?.getById(groupId) ?: return@execute
                        g.name = newName
                        machineGroupRepository?.update(g)
                        mainHandler.post {
                            if (isFinishing || isDestroyed) return@post
                            groupName = newName
                            supportActionBar?.title = newName
                        }
                    }
                } catch (e: RejectedExecutionException) {
                    Log.w(TAG, "rename rejected", e)
                }
            } else {
                Toast.makeText(this, R.string.dialog_group_name_empty, Toast.LENGTH_SHORT).show()
            }
        }
        builder.setNegativeButton(R.string.cancel, null)
        builder.show()
    }

    private fun confirmDeleteGroup() {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_confirm)
            .setMessage(getString(R.string.dialog_delete_group_message, groupName))
            .setPositiveButton(R.string.yes) { _, _ ->
                try {
                    lightExecutor.execute {
                        machineGroupRepository?.delete(groupId)
                        mainHandler.post {
                            if (isFinishing || isDestroyed) return@post
                            setResult(RESULT_OK)
                            finish()
                        }
                    }
                } catch (e: RejectedExecutionException) {
                    Log.w(TAG, "delete rejected", e)
                }
            }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
        lightExecutor.shutdownNow()
        dismissProgressDialog()
        dismissImportProgressDialog()
    }

    companion object {
        private const val TAG = "MachineGroupActivity"
        // ✅ Might be 'const'
        private const val SHARE_FILE_LIFETIME_MS = 5L * 60 * 1000
        private const val KEY_GROUP_NAME_SAVED = "machine_group_name_saved"
        private const val KEY_EXPORTING_MACHINE_ID = "exporting_machine_id"

        fun newIntent(context: Context?, groupId: Int, groupName: String?): Intent {
            val i = Intent(context, MachineGroupActivity::class.java)
            i.putExtra("machine_group_id", groupId)
            i.putExtra("machine_group_name", groupName)
            return i
        }
    }
}