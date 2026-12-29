package com.eratverbum.steplookup.sharing

import com.eratverbum.steplookup.clearSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.eratverbum.steplookup.R
import com.eratverbum.steplookup.model.TargetId
import com.eratverbum.steplookup.model.defaultTarget
import com.eratverbum.steplookup.settings.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareAliasesTest {

    private lateinit var context: Context
    private lateinit var store: SettingsStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clearSettings(context)
        store = SettingsStore.from(context)
    }

    @Test
    fun resolvesDeclaredShareAndProcessTextAliases() {
        val prefix = context.packageName
        assertEquals(
            TargetId.STANDARD,
            ShareAliases.targetFor(context, "$prefix.ShareLookupStandard"),
        )
        assertEquals(
            TargetId.ORIGINAL,
            ShareAliases.targetFor(context, "$prefix.ShareLookupOriginal"),
        )
        assertEquals(
            TargetId.STANDARD,
            ShareAliases.targetFor(context, "$prefix.ProcessLookupStandard"),
        )
        assertEquals(
            TargetId.ORIGINAL,
            ShareAliases.targetFor(context, "$prefix.ProcessLookupOriginal"),
        )
        assertNull(ShareAliases.targetFor(context, "$prefix.sharing.ShareActivity"))
        assertNull(ShareAliases.targetFor(context, "com.example.ShareLookupStandard"))
        assertNull(ShareAliases.targetFor(context, "com.example.ProcessLookupStandard"))
        assertNull(ShareAliases.targetFor(context, null))
    }

    @Test
    fun launcherOpensSettingsActivity() {
        val launcher = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(context.packageName)

        val resolved = context.packageManager
            .queryIntentActivities(launcher, 0)
            .map { it.activityInfo.name }

        assertEquals(listOf("com.eratverbum.steplookup.settings.SettingsActivity"), resolved)
    }

    @Test
    fun manifestDeclaresTwoExportedFixedShareEntries() {
        val packageManager = context.packageManager
        val standard = packageManager.getActivityInfo(
            ShareAliases.shareComponentName(context, TargetId.STANDARD),
            0,
        )
        val original = packageManager.getActivityInfo(
            ShareAliases.shareComponentName(context, TargetId.ORIGINAL),
            0,
        )

        assertEquals(R.string.lookup_standard, standard.labelRes)
        assertEquals(R.string.lookup_original, original.labelRes)
        assertEquals("Lookup", context.getString(standard.labelRes))
        assertEquals("Lookup in Original Languages", context.getString(original.labelRes))
        assertTrue(standard.exported)
        assertTrue(original.exported)
        assertEquals("${context.packageName}.sharing.ShareActivity", standard.targetActivity)
        assertEquals("${context.packageName}.sharing.ShareActivity", original.targetActivity)

        val sendIntent = Intent(Intent.ACTION_SEND).setType("text/plain")
        val resolved = packageManager.queryIntentActivities(sendIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.name }
            .filter { it.startsWith(context.packageName) }
        assertEquals(
            listOf(
                "${context.packageName}.ShareLookupStandard",
                "${context.packageName}.ShareLookupOriginal",
            ).sorted(),
            resolved.sorted(),
        )
    }

    @Test
    fun manifestDeclaresTwoExportedFixedProcessTextEntries() {
        val packageManager = context.packageManager
        val standard = packageManager.getActivityInfo(
            ShareAliases.processTextComponentName(context, TargetId.STANDARD),
            0,
        )
        val original = packageManager.getActivityInfo(
            ShareAliases.processTextComponentName(context, TargetId.ORIGINAL),
            0,
        )

        assertEquals(R.string.lookup_standard, standard.labelRes)
        assertEquals(R.string.lookup_original_short, original.labelRes)
        assertEquals("Lookup", context.getString(standard.labelRes))
        assertEquals("Lookup OL", context.getString(original.labelRes))
        assertTrue(standard.exported)
        assertTrue(original.exported)
        assertEquals("${context.packageName}.sharing.ShareActivity", standard.targetActivity)
        assertEquals("${context.packageName}.sharing.ShareActivity", original.targetActivity)

        val processIntent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
        val resolved = packageManager.queryIntentActivities(processIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.name }
            .filter { it.startsWith(context.packageName) }
        assertEquals(
            listOf(
                "${context.packageName}.ProcessLookupStandard",
                "${context.packageName}.ProcessLookupOriginal",
            ).sorted(),
            resolved.sorted(),
        )
    }

    @Test
    fun syncDisablesAndReenablesShareAndProcessTextAliasComponents() {
        val packageManager = context.packageManager
        val standardShare = ShareAliases.shareComponentName(context, TargetId.STANDARD)
        val standardProcess = ShareAliases.processTextComponentName(context, TargetId.STANDARD)
        val originalShare = ShareAliases.shareComponentName(context, TargetId.ORIGINAL)
        val originalProcess = ShareAliases.processTextComponentName(context, TargetId.ORIGINAL)

        store.saveTarget(TargetId.STANDARD, store.target(TargetId.STANDARD).copy(enabled = false))
        ShareAliases.sync(context, store)

        for (component in listOf(standardShare, standardProcess)) {
            assertEquals(
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                packageManager.getComponentEnabledSetting(component),
            )
        }
        for (component in listOf(originalShare, originalProcess)) {
            assertEquals(
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                packageManager.getComponentEnabledSetting(component),
            )
        }

        store.saveTarget(TargetId.STANDARD, store.target(TargetId.STANDARD).copy(enabled = true))
        ShareAliases.sync(context, store)

        for (component in listOf(standardShare, standardProcess)) {
            assertEquals(
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                packageManager.getComponentEnabledSetting(component),
            )
        }
    }

    @Test
    fun disabledEntryIsRemovedFromShareAndProcessTextQueries() {
        val packageManager = context.packageManager

        store.saveTarget(TargetId.ORIGINAL, TargetId.ORIGINAL.defaultTarget().copy(enabled = false))
        ShareAliases.sync(context, store)

        val sendIntent = Intent(Intent.ACTION_SEND).setType("text/plain")
        val resolvedShare = packageManager.queryIntentActivities(sendIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.name }
            .filter { it.startsWith(context.packageName) }
        assertTrue("${context.packageName}.ShareLookupStandard" in resolvedShare)
        assertFalse("${context.packageName}.ShareLookupOriginal" in resolvedShare)

        val processIntent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
        val resolvedProcess = packageManager.queryIntentActivities(processIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.name }
            .filter { it.startsWith(context.packageName) }
        assertTrue("${context.packageName}.ProcessLookupStandard" in resolvedProcess)
        assertFalse("${context.packageName}.ProcessLookupOriginal" in resolvedProcess)
    }
}
