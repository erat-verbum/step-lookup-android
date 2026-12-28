package com.eratverbum.steplookup

import android.content.Context
import com.eratverbum.steplookup.settings.SettingsStore

internal fun clearSettings(context: Context) {
    context.getSharedPreferences(SettingsStore.PREFS_NAME, Context.MODE_PRIVATE)
        .edit().clear().commit()
}
