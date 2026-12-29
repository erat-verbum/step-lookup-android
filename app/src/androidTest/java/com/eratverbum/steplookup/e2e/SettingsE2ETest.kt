package com.eratverbum.steplookup.e2e

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isChecked
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.isNotChecked
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.eratverbum.steplookup.R
import com.eratverbum.steplookup.model.DisplayMode
import com.eratverbum.steplookup.model.OptionFlag
import com.eratverbum.steplookup.model.TargetId
import com.eratverbum.steplookup.net.DEFAULT_HOSTED_URL
import com.eratverbum.steplookup.settings.SettingsActivity
import com.eratverbum.steplookup.settings.SettingsStore
import com.eratverbum.steplookup.sharing.ShareAliases
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.textfield.TextInputLayout
import java.util.concurrent.atomic.AtomicReference
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.containsString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the real Settings screen on a device/emulator, including live network validation. */
@RunWith(AndroidJUnit4::class)
class SettingsE2ETest {

    private val context = appContext()

    @Before
    fun setUp() {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        clearAppState(context)
    }

    @After
    fun tearDown() {
        clearAppState(context)
    }

    private fun inTarget(id: Int): org.hamcrest.Matcher<View> =
        allOf(withId(id), isDescendantOfA(withId(R.id.target_standard)))

    private fun inOriginal(id: Int): org.hamcrest.Matcher<View> =
        allOf(withId(id), isDescendantOfA(withId(R.id.target_original)))

    private fun <T> withActivity(
        scenario: ActivityScenario<SettingsActivity>,
        block: (SettingsActivity) -> T,
    ): T {
        val result = AtomicReference<T>()
        scenario.onActivity { result.set(block(it)) }
        return result.get()
    }

    private fun waitUntil(timeoutMs: Long = 30_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(100)
        }
        throw AssertionError("Timed out after ${timeoutMs}ms")
    }

    @Test
    fun settingsShowsDefaultsInsetsNoticesAndDisclaimer() {
        val scenario = ActivityScenario.launch(SettingsActivity::class.java)
        try {
            onView(withId(R.id.hosted_url_input)).check(matches(withText(DEFAULT_HOSTED_URL)))
            onView(inTarget(R.id.target_title)).check(matches(withText("Lookup")))
            onView(inOriginal(R.id.target_title)).check(matches(withText("Lookup in Original Languages")))
            onView(inTarget(R.id.target_versions_input)).check(matches(withText("ESV")))
            onView(inOriginal(R.id.target_versions_input)).check(matches(withText("ESV, SBLG, THOT")))
            onView(inTarget(R.id.target_enabled)).check(matches(isChecked()))
            onView(inOriginal(R.id.target_enabled)).check(matches(isChecked()))

            // System bars are applied as insets by the activity.
            waitUntil(5_000) {
                withActivity(scenario) { activity ->
                    val content = activity.findViewById<View>(R.id.settings_content)
                    val base = (16 * activity.resources.displayMetrics.density).toInt()
                    content.paddingTop > base
                }
            }

            onView(withId(R.id.open_notices)).perform(scrollTo(), click())
            onView(withText(containsString("BSD 3-Clause"))).check(matches(isDisplayed()))
            onView(withText(containsString("Apache License"))).check(matches(isDisplayed()))
            pressBack()
            onView(withId(R.id.disclaimer)).perform(scrollTo())
                .check(matches(withText(containsString("Not affiliated"))))
        } finally {
            scenario.close()
        }
    }

    @Test
    fun editsPersistAcrossRelaunchAndToggleRealShareAlias() {
        val shareOriginal = ShareAliases.shareComponentName(context, TargetId.ORIGINAL)
        val processOriginal = ShareAliases.processTextComponentName(context, TargetId.ORIGINAL)
        val shareStandard = ShareAliases.shareComponentName(context, TargetId.STANDARD)
        val processStandard = ShareAliases.processTextComponentName(context, TargetId.STANDARD)

        val scenario = ActivityScenario.launch(SettingsActivity::class.java)
        try {
            onView(inTarget(R.id.target_versions_input))
                .perform(scrollTo(), replaceText("KJV, ESV"), closeSoftKeyboard())
            onView(inTarget(R.id.target_versions_save)).perform(scrollTo(), click())
            onView(inTarget(R.id.target_versions_input)).check(matches(withText("KJV, ESV")))
            onView(inTarget(R.id.mode_column)).perform(scrollTo(), click())
            onView(allOf(withText("Headings"), isDescendantOfA(withId(R.id.target_standard))))
                .perform(scrollTo(), click())
            onView(inOriginal(R.id.target_enabled)).perform(scrollTo(), click())

            waitUntil(5_000) {
                context.packageManager.getComponentEnabledSetting(shareOriginal) ==
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED &&
                    context.packageManager.getComponentEnabledSetting(processOriginal) ==
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            assertFalse(resolvedShareAliases().contains(shareOriginal.className))
            assertFalse(resolvedProcessTextAliases().contains(processOriginal.className))
            assertTrue(resolvedShareAliases().contains(shareStandard.className))
            assertTrue(resolvedProcessTextAliases().contains(processStandard.className))
        } finally {
            scenario.close()
        }

        val store = SettingsStore.from(context)
        assertEquals(listOf("KJV", "ESV"), store.target(TargetId.STANDARD).versions)
        assertEquals(DisplayMode.COLUMN, store.target(TargetId.STANDARD).displayMode)
        assertFalse(OptionFlag.H in store.target(TargetId.STANDARD).options)
        assertFalse(store.target(TargetId.ORIGINAL).enabled)

        val relaunched = ActivityScenario.launch(SettingsActivity::class.java)
        try {
            onView(inTarget(R.id.target_versions_input)).check(matches(withText("KJV, ESV")))
            onView(inTarget(R.id.mode_column)).perform(scrollTo()).check(matches(isChecked()))
            onView(allOf(withText("Headings"), isDescendantOfA(withId(R.id.target_standard))))
                .perform(scrollTo()).check(matches(isNotChecked()))
            onView(inOriginal(R.id.target_enabled)).perform(scrollTo()).check(matches(isNotChecked()))
            assertFalse(resolvedShareAliases().contains(shareOriginal.className))
            assertFalse(resolvedProcessTextAliases().contains(processOriginal.className))
        } finally {
            relaunched.close()
        }
    }

    @Test
    fun liveHostedValidationAndReset() {
        val scenario = ActivityScenario.launch(SettingsActivity::class.java)
        try {
            onView(withId(R.id.hosted_url_input))
                .perform(scrollTo(), replaceText("http://example.org/"), closeSoftKeyboard())
            onView(withId(R.id.save_hosted_url)).perform(scrollTo(), click())
            onView(withText(R.string.error_not_https)).check(matches(isDisplayed()))
            assertEquals(DEFAULT_HOSTED_URL, SettingsStore.from(context).hostedUrl())

            // Live HTTPS validation against the default hosted STEP server.
            onView(withId(R.id.hosted_url_input))
                .perform(scrollTo(), replaceText("https://www.stepbible.org"), closeSoftKeyboard())
            onView(withId(R.id.save_hosted_url)).perform(scrollTo(), click())
            waitUntil(30_000) {
                withActivity(scenario) { activity ->
                    !activity.findViewById<CircularProgressIndicator>(R.id.validation_progress).isVisible &&
                        activity.findViewById<MaterialButton>(R.id.save_hosted_url).isEnabled
                }
            }
            onView(withId(R.id.hosted_url_input)).check(matches(withText(DEFAULT_HOSTED_URL)))
            assertNull(withActivity(scenario) {
                it.findViewById<TextInputLayout>(R.id.hosted_url_layout).error
            })
            assertEquals(DEFAULT_HOSTED_URL, SettingsStore.from(context).hostedUrl())

            onView(inTarget(R.id.target_versions_input))
                .perform(scrollTo(), replaceText("KJV"), closeSoftKeyboard())
            onView(inTarget(R.id.target_versions_save)).perform(scrollTo(), click())
            onView(withId(R.id.reset_defaults)).perform(scrollTo(), click())
            onView(withId(R.id.hosted_url_input)).check(matches(withText(DEFAULT_HOSTED_URL)))
            onView(inTarget(R.id.target_versions_input)).check(matches(withText("ESV")))
            assertEquals(listOf("ESV"), SettingsStore.from(context).target(TargetId.STANDARD).versions)
        } finally {
            scenario.close()
        }
    }

    private fun resolvedShareAliases(): List<String> {
        val sendIntent = Intent(Intent.ACTION_SEND).setType("text/plain")
        return context.packageManager
            .queryIntentActivities(sendIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.name }
            .filter { it.startsWith(context.packageName) }
    }

    private fun resolvedProcessTextAliases(): List<String> {
        val processIntent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
        return context.packageManager
            .queryIntentActivities(processIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.name }
            .filter { it.startsWith(context.packageName) }
    }
}
