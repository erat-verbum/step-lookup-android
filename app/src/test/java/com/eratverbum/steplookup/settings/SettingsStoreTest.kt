package com.eratverbum.steplookup.settings

import com.eratverbum.steplookup.clearSettings
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.eratverbum.steplookup.model.DisplayMode
import com.eratverbum.steplookup.model.OptionFlag
import com.eratverbum.steplookup.model.TargetId
import com.eratverbum.steplookup.model.defaultTarget
import com.eratverbum.steplookup.net.DEFAULT_HOSTED_URL
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsStoreTest {

    private lateinit var context: Context
    private lateinit var store: SettingsStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clearSettings(context)
        store = SettingsStore.from(context)
    }

    @Test
    fun missingPreferencesFallBackToDefaults() {
        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())
        assertEquals(TargetId.STANDARD.defaultTarget(), store.target(TargetId.STANDARD))
        assertEquals(TargetId.ORIGINAL.defaultTarget(), store.target(TargetId.ORIGINAL))
    }

    @Test
    fun hostedUrlPersists() {
        store.setHostedUrl("https://bible.example.org/step/")
        assertEquals("https://bible.example.org/step/", SettingsStore.from(context).hostedUrl())
    }

    @Test
    fun targetPersistsAllFields() {
        val updated = TargetId.STANDARD.defaultTarget().copy(
            enabled = false,
            versions = listOf("KJV", "ESV"),
            options = setOf(OptionFlag.N, OptionFlag.H),
            displayMode = DisplayMode.COLUMN,
        )
        store.saveTarget(TargetId.STANDARD, updated)

        assertEquals(updated, SettingsStore.from(context).target(TargetId.STANDARD))
        assertEquals(TargetId.ORIGINAL.defaultTarget(), store.target(TargetId.ORIGINAL))
    }

    @Test
    fun emptyOptionsArePersistedAndNotReplacedByDefaults() {
        val updated = TargetId.ORIGINAL.defaultTarget().copy(options = emptySet())
        store.saveTarget(TargetId.ORIGINAL, updated)

        assertEquals(emptySet<OptionFlag>(), SettingsStore.from(context).target(TargetId.ORIGINAL).options)
    }

    @Test
    fun corruptStoredValuesFallBackToDefaults() {
        context.getSharedPreferences(SettingsStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("target_standard_versions", "ESV@@")
            .putString("target_standard_display", "BOGUS")
            .commit()

        assertEquals(TargetId.STANDARD.defaultTarget(), store.target(TargetId.STANDARD))
    }

    @Test
    fun resetRestoresHostedUrlAndBothTargets() {
        store.setHostedUrl("https://bible.example.org/")
        store.saveTarget(TargetId.STANDARD, TargetId.STANDARD.defaultTarget().copy(enabled = false))
        store.saveTarget(
            TargetId.ORIGINAL,
            TargetId.ORIGINAL.defaultTarget().copy(
                versions = listOf("KJV"),
                options = emptySet(),
                displayMode = DisplayMode.INTERLINEAR,
            ),
        )

        store.resetToDefaults()

        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())
        assertEquals(TargetId.STANDARD.defaultTarget(), store.target(TargetId.STANDARD))
        assertEquals(TargetId.ORIGINAL.defaultTarget(), store.target(TargetId.ORIGINAL))
    }
}
