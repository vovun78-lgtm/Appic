package com.example.appic.activities

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import com.example.appic.BuildConfig
import com.example.appic.R
import com.example.appic.utils.ThemeHelper

class AboutActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        ThemeHelper.applyToToolbar(toolbar)
        supportActionBar?.let {
            it.title = "О приложении"
            it.setDisplayHomeAsUpEnabled(true)
        }

        val tvVersion = findViewById<TextView>(R.id.tv_version)
        tvVersion?.text = "Версия " + BuildConfig.VERSION_NAME

        val privacyLink = findViewById<TextView>(R.id.tv_privacy_link)
        privacyLink?.paintFlags = privacyLink.paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
        privacyLink?.setOnClickListener {
            try {
                startActivity(
                    android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://vovun78-lgtm.github.io/Appic/")
                    )
                )
            } catch (e: Exception) {
                android.widget.Toast.makeText(
                    this,
                    "Не удалось открыть браузер",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }

    }

    /** На информационном экране меню не нужно — только стрелка «назад». */
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}