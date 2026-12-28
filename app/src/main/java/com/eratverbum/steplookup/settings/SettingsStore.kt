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
        val prefix = "target_${id.prefKey}_"
        val enabled = prefs.getBoolean(prefix + "enabled", defaults.enabled)
        val versions = parseVersions(prefs.getString(prefix + "versions", null).orEmpty())
            ?: defaults.versions
        val optionsRaw = prefs.getString(prefix + "options", null)
        val options = if (optionsRaw == null) defaults.options else parseOptions(optionsRaw)
        val displayMode = DisplayMode.fromCode(prefs.getString(prefix + "display", null))
            ?: defaults.displayMode
        return LookupTarget(enabled, versions, options, displayMode)
    }

    fun saveTarget(id: TargetId, target: LookupTarget) {
        val prefix = "target_${id.prefKey}_"
        prefs.edit()
            .putBoolean(prefix + "enabled", target.enabled)
            .putString(prefix + "versions", serializeVersions(target.versions))
            .putString(prefix + "options", serializeOptions(target.options))
            .putString(prefix + "display", target.displayMode.code)
            .commit()
    }

    fun resetToDefaults() {
        prefs.edit().clear().commit()
    }

    companion object {
        const val PREFS_NAME = "settings"
        private const val KEY_HOSTED_URL = "hosted_url"

        fun from(context: Context): SettingsStore =
            SettingsStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
    }
}
