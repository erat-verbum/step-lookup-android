package com.eratverbum.steplookup.e2e

import android.content.ComponentName
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.eratverbum.steplookup.settings.SettingsActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Share-sheet alias end-to-end tests on a real device/emulator. The default browser must be
 * Chrome (as on the standard Google APIs emulator image).
 */
@RunWith(AndroidJUnit4::class)
class ShareE2ETest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = appContext()
    private val device = UiDevice.getInstance(instrumentation)

    @Before
    fun setUp() {
        instrumentation.waitForIdleSync()
        clearAppState(context)
        device.pressHome()
    }

    @After
    fun tearDown() {
        clearAppState(context)
    }

    private fun shareFromSettings(
        alias: String,
        text: String,
    ): ActivityScenario<SettingsActivity> {
        val scenario = ActivityScenario.launch(SettingsActivity::class.java)
        scenario.onActivity { activity ->
            val intent = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text)
                .setComponent(ComponentName(context.packageName, "${context.packageName}.$alias"))
            activity.startActivity(intent)
        }
        return scenario
    }

    private fun processTextFromSettings(
        alias: String,
        text: String,
    ): ActivityScenario<SettingsActivity> {
        val scenario = ActivityScenario.launch(SettingsActivity::class.java)
        scenario.onActivity { activity ->
            val intent = Intent(Intent.ACTION_PROCESS_TEXT)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_PROCESS_TEXT, text)
                .setComponent(ComponentName(context.packageName, "${context.packageName}.$alias"))
            activity.startActivity(intent)
        }
        return scenario
    }

    private fun dismissChromeFirstRunIfNeeded() {
        assertTrue(
            "Default browser (Chrome) did not come to the foreground",
            device.wait(Until.hasObject(By.pkg("com.android.chrome")), 15_000),
        )
        val deadline = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < deadline) {
            if (device.hasObject(By.res("com.android.chrome", "url_bar"))) return
            val skipAccount = device.findObject(By.res("com.android.chrome", "signin_fre_dismiss_button"))
            if (skipAccount != null) {
                skipAccount.click()
                device.waitForIdle(500)
                continue
            }
            val decline = device.findObject(By.res("com.android.chrome", "negative_button"))
            if (decline != null) {
                decline.click()
                device.waitForIdle(500)
                continue
            }
            device.waitForIdle(500)
        }
        assertTrue("Chrome did not reach its main UI", device.hasObject(By.res("com.android.chrome", "url_bar")))
    }

    @Test
    fun standardShareOpensLiveStepPageInDefaultBrowser() {
        val scenario = shareFromSettings("ShareLookupStandard", "John 3:16")
        try {
            dismissChromeFirstRunIfNeeded()

            val urlBar = device.wait(
                Until.findObject(
                    By.res("com.android.chrome", "url_bar").textContains("reference=John%203%3A16"),
                ),
                30_000,
            )
            assertNotNull("Browser URL bar should show the lookup URL", urlBar)
            val shown = urlBar.text.orEmpty()
            assertTrue(
                shown,
                shown.contains("stepbible.org/?q=version=ESV@reference=John%203%3A16"),
            )
            assertTrue(shown, shown.contains("options=HVUG&display=INTERLEAVED"))
            assertNotNull(
                "Expected the live STEP Bible page to render",
                device.wait(Until.findObject(By.textContains("For God so loved the world")), 30_000),
            )
        } finally {
            scenario.close()
        }
    }

    @Test
    fun processTextStandardOpensLiveStepPageInDefaultBrowser() {
        val scenario = processTextFromSettings("ProcessLookupStandard", "John 3:16")
        try {
            dismissChromeFirstRunIfNeeded()

            val urlBar = device.wait(
                Until.findObject(
                    By.res("com.android.chrome", "url_bar").textContains("reference=John%203%3A16"),
                ),
                30_000,
            )
            assertNotNull("Browser URL bar should show the lookup URL", urlBar)
            val shown = urlBar.text.orEmpty()
            assertTrue(
                shown,
                shown.contains("stepbible.org/?q=version=ESV@reference=John%203%3A16"),
            )
            assertTrue(shown, shown.contains("options=HVUG&display=INTERLEAVED"))
            assertNotNull(
                "Expected the live STEP Bible page to render",
                device.wait(Until.findObject(By.textContains("For God so loved the world")), 30_000),
            )
        } finally {
            scenario.close()
        }
    }

    @Test
    fun originalLanguagesShareOpensUrlWithAllVersions() {
        val scenario = shareFromSettings("ShareLookupOriginal", "john 3:16")
        try {
            dismissChromeFirstRunIfNeeded()

            val urlBar = device.wait(
                Until.findObject(
                    By.res("com.android.chrome", "url_bar").textContains("version=SBLG"),
                ),
                30_000,
            )
            assertNotNull("Browser URL bar should show the original-languages lookup URL", urlBar)
            val shown = urlBar.text.orEmpty()
            assertTrue(shown, shown.contains("stepbible.org/?q="))
            assertTrue(shown, shown.contains("version=ESV@version=SBLG@version=THOT@reference=john%203%3A16"))
            assertTrue(shown, shown.contains("options=HVUG&display=INTERLEAVED"))
        } finally {
            scenario.close()
        }
    }

    @Test
    fun noReferenceKeepsTheAppInTheForeground() {
        val scenario = shareFromSettings("ShareLookupStandard", "Just a sentence without a reference.")
        try {
            val appPackage = context.packageName
            assertTrue(
                "App should remain in the foreground",
                device.wait(Until.hasObject(By.pkg(appPackage)), 5_000),
            )
            assertFalse(
                "Default browser should not open when no reference is found",
                device.wait(Until.hasObject(By.pkg("com.android.chrome")), 2_000),
            )
            assertEquals(appPackage, device.currentPackageName)
        } finally {
            scenario.close()
        }
    }
}
