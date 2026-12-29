package com.eratverbum.steplookup.sharing

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.eratverbum.steplookup.model.TargetId
import com.eratverbum.steplookup.settings.SettingsStore

/** Maps the fixed share-sheet and Process text activity aliases to their lookup targets (D3, D4). */
object ShareAliases {

    fun shareComponentName(context: Context, id: TargetId): ComponentName =
        componentName(context, id.shareAliasSuffix)

    fun processTextComponentName(context: Context, id: TargetId): ComponentName =
        componentName(context, id.processAliasSuffix)

    fun componentNames(context: Context, id: TargetId): List<ComponentName> =
        listOf(shareComponentName(context, id), processTextComponentName(context, id))

    private fun componentName(context: Context, suffix: String): ComponentName =
        ComponentName(context.packageName, context.packageName + suffix)

    fun targetFor(context: Context, className: String?): TargetId? {
        val packageName = context.packageName
        return TargetId.entries.firstOrNull { id ->
            className == packageName + id.shareAliasSuffix ||
                className == packageName + id.processAliasSuffix
        }
    }

    /** Persist first (callers save settings before calling this), then update the components. */
    fun sync(context: Context, store: SettingsStore) {
        val packageManager = context.packageManager
        for (id in TargetId.entries) {
            val state = if (store.target(id).enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            for (component in componentNames(context, id)) {
                packageManager.setComponentEnabledSetting(
                    component,
                    state,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
