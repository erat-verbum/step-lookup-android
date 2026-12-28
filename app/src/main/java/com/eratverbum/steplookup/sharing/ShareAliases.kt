package com.eratverbum.steplookup.sharing

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.eratverbum.steplookup.model.TargetId
import com.eratverbum.steplookup.settings.SettingsStore

/** Maps the two fixed share-sheet activity aliases to their lookup targets (D3, D4). */
object ShareAliases {

    fun componentName(context: Context, id: TargetId): ComponentName =
        ComponentName(context.packageName, context.packageName + id.aliasSuffix)

    fun targetFor(context: Context, className: String?): TargetId? =
        TargetId.entries.firstOrNull { className == context.packageName + it.aliasSuffix }

    /** Persist first (callers save settings before calling this), then update the components. */
    fun sync(context: Context, store: SettingsStore) {
        val packageManager = context.packageManager
        for (id in TargetId.entries) {
            val state = if (store.target(id).enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            packageManager.setComponentEnabledSetting(
                componentName(context, id),
                state,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
