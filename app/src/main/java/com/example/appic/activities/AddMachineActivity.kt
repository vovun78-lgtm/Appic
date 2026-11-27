package com.example.appic.activities

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.ViewModelProvider
import com.example.appic.R
import com.example.appic.utils.Event
import com.example.appic.utils.MaterialProgressDialog
import com.example.appic.utils.TermsHelper
import com.example.appic.utils.TextCapitalizer
import com.example.appic.utils.ThemeHelper
import com.example.appic.viewmodels.AddMachineViewModel
import java.util.Locale

class AddMachineActivity : BaseActivity() {

    private var etName: EditText? = null
    private var btnSave: Button? = null
    private var machineId = -1
    private var groupId = 0
    private var progressDialog: MaterialProgressDialog? = null
    private var viewModel: AddMachineViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_machine)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)

        etName = findViewById(R.id.et_machine_name)
        btnSave = findViewById(R.id.btn_save)
        ThemeHelper.applyToEditText(etName)
        TextCapitalizer.apply(etName)

        machineId = intent.getIntExtra("machine_id", -1)
        groupId = intent.getIntExtra("machine_group_id", 0)
        val currentName = intent.getStringExtra("machine_name")
        if (machineId != -1 && currentName != null) {
            etName?.setText(currentName)
        }

        supportActionBar?.let { ab ->
            val machineSingle = TermsHelper.getMachineSingle(this).lowercase(Locale.getDefault())
            ab.setTitle(
                if (machineId == -1)
                    getString(R.string.title_add_machine) + " " + machineSingle
                else
                    getString(R.string.title_edit_machine) + " " + machineSingle
            )
            ab.setDisplayHomeAsUpEnabled(true)
        }

        viewModel = ViewModelProvider(this)[AddMachineViewModel::class.java]

        viewModel?.getState()?.observe(this) { s ->
            if (s == null) return@observe
            if (s.inProgress) {
                btnSave?.isEnabled = false
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
                showProgress(getString(R.string.progress_saving))
            } else if (s.finished) {
                btnSave?.isEnabled = true
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                dismissProgress()
                if (s.success) {
                    setResult(RESULT_OK)
                    finish()
                }
            }
        }

        // ✅ Исправлено: используем peekContent() вместо getContentIfNotHandled()
        // Если в вашем Event.kt есть метод getContentIfNotHandled(), замените peekContent() на него
        viewModel?.getErrorEvent()?.observe(this) { event ->
            if (event == null) return@observe
            val msg = event.peekContent()?.toString()
            if (msg != null) {
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        }

        // ✅ Исправлено: добавлена метка label@ для return
        btnSave?.setOnClickListener label@{
            var name: String? = etName?.text?.toString()?.trim()
            if (name.isNullOrEmpty()) {
                Toast.makeText(
                    this,
                    getString(
                        R.string.validation_fill_title,
                        TermsHelper.getMachineSingle(this).lowercase(Locale.getDefault())
                    ),
                    Toast.LENGTH_SHORT
                ).show()
                return@label  // ✅ Теперь метка резолвится
            }
            name = TextCapitalizer.capitalizeSentences(name)
            viewModel?.save(machineId, name, groupId)
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onResume() {
        super.onResume()
        findViewById<Toolbar>(R.id.toolbar)?.let { ThemeHelper.applyToToolbar(it) }
        ThemeHelper.applyToEditText(etName)
    }

    override fun onDestroy() {
        dismissProgress()
        super.onDestroy()
    }

    private fun showProgress(message: String?) {
        if (isFinishing || isDestroyed) return
        // ✅ Исправлено: isShowing — это свойство, а не метод
        if (progressDialog?.isShowing == true) progressDialog?.dismiss()
        progressDialog = MaterialProgressDialog(this).apply {
            setMessage(message)
            setCancelable(false)
            try {
                show()
            } catch (ignored: Exception) {
            }
        }
    }

    private fun dismissProgress() {
        // ✅ Исправлено: isShowing — это свойство, а не метод
        if (progressDialog?.isShowing == true) {
            try {
                progressDialog?.dismiss()
            } catch (ignored: Exception) {
            }
        }
        progressDialog = null
    }

    companion object {
        fun newIntent(context: Context?, machineId: Int, machineName: String?): Intent {
            val i = Intent(context, AddMachineActivity::class.java)
            i.putExtra("machine_id", machineId)
            i.putExtra("machine_name", machineName)
            i.putExtra("machine_group_id", 0)
            return i
        }

        fun newIntentInGroup(context: Context?, machineGroupId: Int): Intent {
            val i = Intent(context, AddMachineActivity::class.java)
            i.putExtra("machine_id", -1)
            i.putExtra("machine_name", "")
            i.putExtra("machine_group_id", machineGroupId)
            return i
        }
    }
}