package com.example.appic.activities

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.WindowCompat
import com.example.appic.R
import com.example.appic.utils.ThemeHelper

abstract class BaseActivity : AppCompatActivity() {

    private var currentThemeId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        currentThemeId = ThemeHelper.getThemeResId(this)
        setTheme(currentThemeId)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(getWindow(), true)
    }

    override fun onResume() {
        super.onResume()
        val newThemeId = ThemeHelper.getThemeResId(this)
        if (currentThemeId != newThemeId) {
            recreate()
            return
        }
        val toolbar = findViewById<Toolbar?>(R.id.toolbar)
        if (toolbar != null) ThemeHelper.applyToToolbar(toolbar)
    }

    protected open fun shouldAddGlobalSearch(): Boolean {
        return true
    }

    protected open fun shouldAddHelp(): Boolean {
        return true
    }

    protected open fun shouldAddSettings(): Boolean {
        return true
    }

    // НОВОЕ: можно отключить пункт «Календарь» на отдельных экранах
    protected open fun shouldAddCalendar(): Boolean {
        return true
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        var result = super.onCreateOptionsMenu(menu)

        if (shouldAddGlobalSearch() && this !is GlobalSearchActivity) {
            val searchItem = menu.add(Menu.NONE, R.id.action_search, 0, R.string.global_search)
            searchItem.setIcon(R.drawable.ic_search)
            searchItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            result = true
        }

        // НОВОЕ: пункт «Календарь»
        if (shouldAddCalendar() && this !is CalendarActivity) {
            val calendarItem =
                menu.add(Menu.NONE, MENU_CALENDAR_ID, 50, "Календарь")
            calendarItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            result = true
        }

        if (shouldAddHelp() && this !is HelpActivity) {
            val helpItem = menu.add(Menu.NONE, R.id.action_help, 100, R.string.action_help_title)
            helpItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            result = true
        }

        if (shouldAddSettings() && this !is SettingsActivity) {
            val settingsItem =
                menu.add(Menu.NONE, R.id.action_settings, 200, R.string.action_settings_title)
            settingsItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            result = true
        }

        return result
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val id = item.getItemId()

        if (id == R.id.action_search) {
            if (this !is GlobalSearchActivity) {
                startActivity(Intent(this, GlobalSearchActivity::class.java))
            }
            return true
        }

        // НОВОЕ: открытие календаря
        if (id == MENU_CALENDAR_ID) {
            if (this !is CalendarActivity) {
                startActivity(Intent(this, CalendarActivity::class.java))
            }
            return true
        }

        if (id == R.id.action_help) {
            startActivity(Intent(this, HelpActivity::class.java))
            return true
        }

        if (id == R.id.action_settings) {
            if (this !is SettingsActivity) {
                startActivity(Intent(this, SettingsActivity::class.java))
            }
            return true
        }

        if (id == R.id.action_statistics) {
            startActivity(Intent(this, StatisticsActivity::class.java))
            return true
        }

        return super.onOptionsItemSelected(item)
    }

    companion object {
        // Числовой id — не требует правки res/values/ids.xml
        private const val MENU_CALENDAR_ID = 9002
    }
}