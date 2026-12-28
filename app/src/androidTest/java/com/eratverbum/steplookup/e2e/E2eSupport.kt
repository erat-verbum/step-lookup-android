package com.eratverbum.steplookup.e2e

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.eratverbum.steplookup.settings.SettingsStore
import com.eratverbum.steplookup.sharing.ShareAliases

internal fun clearAppState(context: Context) {
    context.getSharedPreferences(SettingsStore.PREFS_NAME, Context.MODE_PRIVATE)
        .edit().clear().commit()
    ShareAliases.sync(context, SettingsStore.from(context))
}

internal fun appContext(): Context = ApplicationProvider.getApplicationContext()
