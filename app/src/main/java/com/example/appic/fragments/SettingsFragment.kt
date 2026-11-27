package com.example.appic.fragments

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.bumptech.glide.Glide
import com.example.appic.R
import com.example.appic.activities.AboutActivity
import com.example.appic.activities.CloudSettingsActivity
import com.example.appic.activities.OnboardingActivity
import com.example.appic.utils.MediaHelper
import com.example.appic.utils.ThemeHelper
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class SettingsFragment : PreferenceFragmentCompat() {

    private var darkModePref: ListPreference? = null
    private var colorThemePref: ListPreference? = null
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val splashImagePicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val uri = result.data?.data
            if (uri != null) saveCustomSplash(uri)
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        ThemeHelper.migrateLegacyPrefs(requireContext())
        setPreferencesFromResource(R.xml.preferences, rootKey)

        darkModePref = findPreference(ThemeHelper.KEY_DARK_MODE)
        setupDarkModePreference()

        colorThemePref = findPreference(ThemeHelper.KEY_COLOR_THEME)
        setupColorThemePreference()

        val editTermsPref = findPreference<Preference>("edit_terms")
        editTermsPref?.setOnPreferenceClickListener {
            startActivity(Intent(requireContext(), OnboardingActivity::class.java))
            true
        }

        val customSplashPref = findPreference<Preference>("custom_splash")
        customSplashPref?.setOnPreferenceClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            splashImagePicker.launch(intent)
            true
        }

        val resetSplashPref = findPreference<Preference>("reset_splash")
        resetSplashPref?.setOnPreferenceClickListener {
            val customSplash = File(requireContext().filesDir, "custom_splash.png")
            if (customSplash.exists()) {
                customSplash.delete()
                Glide.get(requireContext()).clearMemory()
                Toast.makeText(context, R.string.splash_reset, Toast.LENGTH_SHORT).show()
                refreshPreferenceList()
            } else {
                Toast.makeText(context, R.string.splash_default_active, Toast.LENGTH_SHORT).show()
            }
            true
        }

        val resetPref = findPreference<Preference>("reset_defaults")
        resetPref?.setOnPreferenceClickListener {
            ThemeHelper.resetToDefaults(requireContext())
            Toast.makeText(context, R.string.settings_reset_done, Toast.LENGTH_SHORT).show()
            requireActivity().recreate()
            true
        }

        // ===== ОБЛАКО И СИНХРОНИЗАЦИЯ =====
        val cloudPref = findPreference<Preference>("cloud_sync")
        cloudPref?.setOnPreferenceClickListener {
            startActivity(Intent(requireContext(), CloudSettingsActivity::class.java))
            true
        }

        // ===== О ПРИЛОЖЕНИИ =====
        val aboutPref = findPreference<Preference>("about_app")
        aboutPref?.setOnPreferenceClickListener {
            startActivity(Intent(requireContext(), AboutActivity::class.java))
            true
        }
    }

    private fun saveCustomSplash(uri: Uri?) {
        if (uri == null) return
        Toast.makeText(context, R.string.splash_saving, Toast.LENGTH_SHORT).show()
        executor.execute {
            try {
                val destFile = File(requireContext().filesDir, "custom_splash.png")
                MediaHelper.copyUriToFile(
                    requireContext().contentResolver,
                    uri,
                    destFile
                )
                mainHandler.post {
                    if (isAdded && context != null) {
                        Glide.get(requireContext()).clearMemory()
                        Toast.makeText(context, R.string.splash_saved, Toast.LENGTH_SHORT).show()
                        refreshPreferenceList()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                mainHandler.post {
                    if (isAdded && context != null) {
                        Toast.makeText(context, R.string.splash_save_error, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun refreshPreferenceList() {
        listView?.adapter?.notifyDataSetChanged()
    }

    private fun setupDarkModePreference() {
        if (darkModePref == null) return
        val mode = ThemeHelper.getDarkMode(requireContext())
        darkModePref?.setValue(mode.toString())
        updateDarkModeSummary(mode)
        darkModePref?.setOnPreferenceChangeListener { _, newValue ->
            try {
                val newMode = newValue.toString().toInt()
                ThemeHelper.setDarkMode(requireContext(), newMode)
                updateDarkModeSummary(newMode)
                true
            } catch (e: NumberFormatException) {
                false
            }
        }
    }

    private fun updateDarkModeSummary(mode: Int) {
        if (darkModePref == null) return
        val summary: String = when (mode) {
            ThemeHelper.DARK_MODE_LIGHT -> getString(R.string.dark_mode_light)
            ThemeHelper.DARK_MODE_DARK -> getString(R.string.dark_mode_dark)
            ThemeHelper.DARK_MODE_SYSTEM -> getString(R.string.dark_mode_system)
            else -> getString(R.string.dark_mode_unknown)
        }
        darkModePref?.summary = summary
    }

    private fun setupColorThemePreference() {
        if (colorThemePref == null) return
        val currentTheme = ThemeHelper.getColorTheme(requireContext())
        colorThemePref?.setValue(currentTheme)
        updateColorThemeSummary(currentTheme)
        colorThemePref?.setOnPreferenceChangeListener { _, newValue ->
            val newTheme = newValue.toString()
            ThemeHelper.setColorTheme(requireContext(), newTheme)
            updateColorThemeSummary(newTheme)
            requireActivity().recreate()
            true
        }
    }

    private fun updateColorThemeSummary(themeValue: String?) {
        if (colorThemePref == null) return
        val entries = colorThemePref?.entries ?: return
        val values = colorThemePref?.entryValues ?: return
        var summary = getString(R.string.color_theme_default_summary)
        for (i in values.indices) {
            if (values[i].toString() == themeValue) {
                summary = entries[i].toString()
                break
            }
        }
        colorThemePref?.summary = summary
    }
}