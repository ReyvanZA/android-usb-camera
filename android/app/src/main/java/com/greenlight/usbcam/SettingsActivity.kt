package com.greenlight.usbcam

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUpToolbarScreen(getString(R.string.settings))
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().replace(R.id.content, SettingsFragment()).commit()
        }
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    class SettingsFragment : PreferenceFragmentCompat() {
        private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
            if (answers.values.any { it }) findPreference<SwitchPreferenceCompat>("tag_location")?.isChecked = true
            else Toast.makeText(requireContext(), R.string.location_refused, Toast.LENGTH_LONG).show()
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            val prefs = Prefs(requireContext())
            setPreferencesFromResource(R.xml.preferences, rootKey)

            listOf("resolution", "fps").forEach { key ->
                findPreference<ListPreference>(key)?.let { p ->
                    p.preferenceDataStore = prefs.cameraModeStore
                    p.value = prefs.cameraModeStore.getString(key, if (key == "fps") "max" else "auto")
                }
            }

            val sizes = prefs.cameraSizes()
            findPreference<ListPreference>("resolution")?.apply {
                entries = (listOf(getString(R.string.highest_native)) + sizes.map { Prefs.sizeLabel(it, requireContext().texts) }).toTypedArray()
                entryValues = (listOf("auto") + sizes.map(Prefs::sizeKey)).toTypedArray()
                if (value !in entryValues) value = "auto"
                if (sizes.isEmpty()) {
                    summaryProvider = null
                    summary = getString(R.string.resolution_no_camera)
                }
            }
            prefs.cameraName.takeIf { it.isNotBlank() }?.let { name ->
                findPreference<PreferenceCategory>("camera_cat")?.title = getString(R.string.pref_camera_named, name)
            }

            findPreference<SwitchPreferenceCompat>("tag_location")?.setOnPreferenceChangeListener { _, on ->
                if (on == true && !LocationTagger.allowed(requireContext())) { locationPermission.launch(LocationTagger.PERMISSIONS); false } else true
            }

            val ctx = requireContext()
            val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()
            findPreference<Preference>("about")?.summary = getString(R.string.version, version ?: "?")
            findPreference<Preference>("log")?.setOnPreferenceClickListener { startActivity(Intent(requireContext(), LogActivity::class.java)); true }
            openLinkOnClick("credits", R.string.credits_url)
            openLinkOnClick("license", R.string.license_url)
            findPreference<Preference>("camera_report")?.summary = prefs.cameraReport(ctx.texts).ifBlank { getString(R.string.last_camera_none) }
        }

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)
            val side = ((resources.displayMetrics.widthPixels - requireContext().dp(720)) / 2).coerceAtLeast(0)
            listView.clipToPadding = false
            listView.setPadding(side, 0, side, requireContext().dp(16))
        }

        private fun openLinkOnClick(key: String, urlRes: Int) {
            findPreference<Preference>(key)?.setOnPreferenceClickListener {
                val url = getString(urlRes)
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    .onFailure { Toast.makeText(requireContext(), url, Toast.LENGTH_LONG).show() }
                true
            }
        }
    }
}
