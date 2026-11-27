package com.example.appic.activities

import android.os.Bundle
import androidx.appcompat.widget.Toolbar
import com.example.appic.R
import com.example.appic.fragments.SettingsFragment
import com.example.appic.utils.ThemeHelper

class SettingsActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val toolbar = findViewById<Toolbar?>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        if (getSupportActionBar() != null) {
            getSupportActionBar()!!.setDisplayHomeAsUpEnabled(true)
            getSupportActionBar()!!.setTitle("Настройки")
        }

        if (savedInstanceState == null) {
            getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.settings_container, SettingsFragment())
                .commit()
        }
    }

    override fun onResume() {
        super.onResume()
        val toolbar = findViewById<Toolbar?>(R.id.toolbar)
        if (toolbar != null) {
            ThemeHelper.applyToToolbar(toolbar)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}