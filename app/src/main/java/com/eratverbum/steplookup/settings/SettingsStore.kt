package com.eratverbum.steplookup.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import com.eratverbum.steplookup.model.DisplayMode
import com.eratverbum.steplookup.model.LookupTarget
import com.eratverbum.steplookup.model.TargetId
import com.eratverbum.steplookup.model.defaultTarget
import com.eratverbum.steplookup.model.parseOptions
import com.eratverbum.steplookup.model.parseVersions
import com.eratverbum.steplookup.model.serializeOptions
import com.eratverbum.steplookup.model.serializeVersions
import com.eratverbum.steplookup.net.DEFAULT_HOSTED_URL

/**
 * Persisted app settings: hosted base URL and the two lookup targets (D3, D7).
 * Writes use commit() because D3 requires settings to be durable before alias components change.
 */
@SuppressLint("ApplySharedPref")
class SettingsStore private constructor(private val prefs: SharedPreferences) {

    fun hostedUrl(): String =
        prefs.getString(KEY_HOSTED_URL, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_HOSTED_URL

    fun setHostedUrl(url: String) {
        prefs.edit().putString(KEY_HOSTED_URL, url).commit()
    }

    fun target(id: TargetId): LookupTarget {
        val defaults = id.defaultTarget()
        val enabled = prefs.getBoolean(targetKey(id, KEY_ENABLED), defaults.enabled)
        val versions = parseVersions(prefs.getString(targetKey(id, KEY_VERSIONS), null).orEmpty())
            ?: defaults.versions
        val optionsRaw = prefs.getString(targetKey(id, KEY_OPTIONS), null)
        val options = if (optionsRaw == null) defaults.options else parseOptions(optionsRaw)
        val displayMode = DisplayMode.fromCode(prefs.getString(targetKey(id, KEY_DISPLAY), null))
            ?: defaults.displayMode
        return LookupTarget(enabled, versions, options, displayMode)
    }

    fun saveTarget(id: TargetId, target: LookupTarget) {
        prefs.edit()
            .putBoolean(targetKey(id, KEY_ENABLED), target.enabled)
            .putString(targetKey(id, KEY_VERSIONS), serializeVersions(target.versions))
            .putString(targetKey(id, KEY_OPTIONS), serializeOptions(target.options))
            .putString(targetKey(id, KEY_DISPLAY), target.displayMode.code)
            .commit()
    }

    private fun targetKey(id: TargetId, suffix: String) = "target_${id.prefKey}_$suffix"

    fun resetToDefaults() {
        prefs.edit().clear().commit()
    }

    companion object {
        const val PREFS_NAME = "settings"
        private const val KEY_HOSTED_URL = "hosted_url"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_VERSIONS = "versions"
        private const val KEY_OPTIONS = "options"
        private const val KEY_DISPLAY = "display"

        fun from(context: Context): SettingsStore =
            SettingsStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
    }
}
