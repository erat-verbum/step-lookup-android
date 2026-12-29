package com.eratverbum.steplookup.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.eratverbum.steplookup.BuildConfig
import com.eratverbum.steplookup.R
import com.eratverbum.steplookup.clearSettings
import com.eratverbum.steplookup.model.DisplayMode
import com.eratverbum.steplookup.model.OptionFlag
import com.eratverbum.steplookup.model.TargetId
import com.eratverbum.steplookup.model.defaultTarget
import com.eratverbum.steplookup.net.DEFAULT_HOSTED_URL
import com.eratverbum.steplookup.net.HostedServerError
import com.eratverbum.steplookup.net.ServerCheckResult
import com.eratverbum.steplookup.net.ServerValidator
import com.eratverbum.steplookup.sharing.ShareAliases
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.concurrent.Executor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsActivityTest {

    private lateinit var context: Context
    private lateinit var store: SettingsStore
    private lateinit var fakeValidator: FakeValidator
    private lateinit var originalValidatorFactory: () -> ServerValidator
    private lateinit var originalExecutorFactory: () -> Executor

    private class FakeValidator : ServerValidator {
        var failure: HostedServerError? = null
        var redirectTo: String? = null
        val checkedUrls = mutableListOf<String>()
        var cancelCount = 0

        override fun check(baseUrl: String): ServerCheckResult {
            checkedUrls.add(baseUrl)
            failure?.let { return ServerCheckResult.Failure(it) }
            return ServerCheckResult.Success(redirectTo ?: baseUrl)
        }

        override fun cancel() {
            cancelCount++
        }
    }

    @Before
    fun setUp() {
        originalValidatorFactory = SettingsActivity.validatorFactory
        originalExecutorFactory = SettingsActivity.validationExecutorFactory
        context = ApplicationProvider.getApplicationContext()
        clearSettings(context)
        store = SettingsStore.from(context)
        fakeValidator = FakeValidator()
        SettingsActivity.validatorFactory = { fakeValidator }
        SettingsActivity.validationExecutorFactory = { Executor { it.run() } }
    }

    @After
    fun tearDown() {
        SettingsActivity.validatorFactory = originalValidatorFactory
        SettingsActivity.validationExecutorFactory = originalExecutorFactory
    }

    private fun launch(): SettingsActivity =
        Robolectric.buildActivity(SettingsActivity::class.java).setup().get()

    private fun targetRoot(activity: SettingsActivity, id: TargetId): View =
        activity.findViewById(
            when (id) {
                TargetId.STANDARD -> R.id.target_standard
                TargetId.ORIGINAL -> R.id.target_original
            },
        )

    private fun enabledSwitch(activity: SettingsActivity, id: TargetId): SwitchMaterial =
        targetRoot(activity, id).findViewById(R.id.target_enabled)

    private fun versionsInput(activity: SettingsActivity, id: TargetId): TextInputEditText =
        targetRoot(activity, id).findViewById(R.id.target_versions_input)

    private fun versionsLayout(activity: SettingsActivity, id: TargetId): TextInputLayout =
        targetRoot(activity, id).findViewById(R.id.target_versions_layout)

    private fun versionsSave(activity: SettingsActivity, id: TargetId): MaterialButton =
        targetRoot(activity, id).findViewById(R.id.target_versions_save)

    private fun displayModes(activity: SettingsActivity, id: TargetId): RadioGroup =
        targetRoot(activity, id).findViewById(R.id.target_display_modes)

    private fun optionBoxes(activity: SettingsActivity, id: TargetId): List<MaterialCheckBox> {
        val container = targetRoot(activity, id).findViewById<android.widget.LinearLayout>(R.id.target_options)
        return (0 until container.childCount).map { container.getChildAt(it) as MaterialCheckBox }
    }

    private fun optionBox(activity: SettingsActivity, id: TargetId, flag: OptionFlag): MaterialCheckBox {
        val boxes = optionBoxes(activity, id)
        assertEquals(OptionFlag.entries.size, boxes.size)
        return boxes[OptionFlag.entries.indexOf(flag)]
    }

    private fun hostedInput(activity: SettingsActivity): TextInputEditText =
        activity.findViewById(R.id.hosted_url_input)

    private fun hostedLayout(activity: SettingsActivity): TextInputLayout =
        activity.findViewById(R.id.hosted_url_layout)

    private fun saveHostedButton(activity: SettingsActivity): MaterialButton =
        activity.findViewById(R.id.save_hosted_url)

    private fun idleMainLooper() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun componentState(id: TargetId): Int {
        val state = context.packageManager.getComponentEnabledSetting(
            ShareAliases.shareComponentName(context, id),
        )
        assertEquals(
            state,
            context.packageManager.getComponentEnabledSetting(
                ShareAliases.processTextComponentName(context, id),
            ),
        )
        return state
    }

    @Test
    fun themeUsesStepBibleTealPalette() {
        val activity = launch()
        val attrs = intArrayOf(
            com.google.android.material.R.attr.colorPrimary,
            com.google.android.material.R.attr.colorSecondary,
            com.google.android.material.R.attr.colorSurface,
            com.google.android.material.R.attr.colorOnSurface,
            android.R.attr.statusBarColor,
        )
        val theme = activity.theme
        val styled = theme.obtainStyledAttributes(attrs)
        try {
            assertEquals(context.getColor(R.color.teal_primary), styled.getColor(0, 0))
            assertEquals(context.getColor(R.color.teal_secondary), styled.getColor(1, 0))
            assertEquals(context.getColor(R.color.neutral_surface), styled.getColor(2, 0))
            assertEquals(context.getColor(R.color.neutral_on_surface), styled.getColor(3, 0))
            assertEquals(context.getColor(R.color.teal_primary_variant), styled.getColor(4, 0))
        } finally {
            styled.recycle()
        }
    }

    @Test
    fun defaultsAreShownWithSpecifiedLabels() {
        val activity = launch()

        assertEquals(
            DEFAULT_HOSTED_URL,
            activity.findViewById<TextInputEditText>(R.id.hosted_url_input).text.toString(),
        )
        assertEquals(
            context.getString(R.string.app_version, BuildConfig.VERSION_NAME),
            activity.findViewById<TextView>(R.id.app_version).text.toString(),
        )

        val expectedTitles = mapOf(
            TargetId.STANDARD to "Lookup",
            TargetId.ORIGINAL to "Lookup in Original Languages",
        )
        val expectedOptionLabels = listOf(
            "Headings",
            "Verse numbers",
            "Extended reference",
            "Separate lines",
            "Red letter",
            "Notes",
            "English vocabulary",
            "Greek vocabulary",
            "Transliteration",
            "Spanish vocabulary",
            "Chinese vocabulary",
            "Grammar",
            "Original-language transliteration",
            "Divide Hebrew",
            "Hebrew vowels",
            "Greek accents/pointing",
            "Include Hebrew pointing",
        )
        val expectedDisplayLabels = listOf(
            "Interleaved",
            "Interleaved with comparison",
            "Interlinear",
            "Column",
            "Column with comparison",
        )

        for (id in TargetId.entries) {
            val root = targetRoot(activity, id)
            val defaults = id.defaultTarget()
            val title = expectedTitles.getValue(id)
            assertEquals(title, context.getString(id.labelRes))
            assertEquals(
                title,
                root.findViewById<TextView>(R.id.target_title).text.toString(),
            )
            assertTrue(enabledSwitch(activity, id).isChecked)
            assertEquals(
                "$title: Show in share and text menus",
                enabledSwitch(activity, id).contentDescription?.toString(),
            )
            assertEquals(defaults.versions.joinToString(", "), versionsInput(activity, id).text.toString())
            assertEquals(
                "$title: Versions (in order)",
                versionsInput(activity, id).contentDescription?.toString(),
            )
            assertEquals(
                "$title: Save versions",
                versionsSave(activity, id).contentDescription?.toString(),
            )

            val group = displayModes(activity, id)
            assertEquals(R.id.mode_interleaved, group.checkedRadioButtonId)
            assertEquals(expectedDisplayLabels.size, group.childCount)
            for ((index, label) in expectedDisplayLabels.withIndex()) {
                val radio = group.getChildAt(index) as RadioButton
                assertEquals(label, radio.text.toString())
                assertEquals("$title: $label", radio.contentDescription?.toString())
            }

            val boxes = optionBoxes(activity, id)
            assertEquals(expectedOptionLabels.size, boxes.size)
            for ((index, flag) in OptionFlag.entries.withIndex()) {
                val label = expectedOptionLabels[index]
                assertEquals(label, boxes[index].text.toString())
                assertEquals("$title: $label", boxes[index].contentDescription?.toString())
                assertEquals(flag in defaults.options, boxes[index].isChecked)
            }
        }
    }

    @Test
    fun appStartSyncsAliasesFromStoredSettings() {
        store.saveTarget(TargetId.STANDARD, store.target(TargetId.STANDARD).copy(enabled = false))

        val activity = launch()

        assertFalse(enabledSwitch(activity, TargetId.STANDARD).isChecked)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, componentState(TargetId.STANDARD))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, componentState(TargetId.ORIGINAL))
    }

    @Test
    fun togglingEntryPersistsAndSyncsAlias() {
        val activity = launch()
        val switch = enabledSwitch(activity, TargetId.STANDARD)

        switch.performClick()

        assertFalse(switch.isChecked)
        assertFalse(store.target(TargetId.STANDARD).enabled)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, componentState(TargetId.STANDARD))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, componentState(TargetId.ORIGINAL))

        switch.performClick()

        assertTrue(switch.isChecked)
        assertTrue(store.target(TargetId.STANDARD).enabled)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, componentState(TargetId.STANDARD))
    }

    @Test
    fun invalidVersionsShowErrorAndAreNotSaved() {
        val activity = launch()
        val input = versionsInput(activity, TargetId.STANDARD)
        val layout = versionsLayout(activity, TargetId.STANDARD)
        val save = versionsSave(activity, TargetId.STANDARD)

        input.setText("ESV,")
        save.performClick()

        assertEquals(context.getString(R.string.error_invalid_versions), layout.error?.toString())
        assertEquals(listOf("ESV"), store.target(TargetId.STANDARD).versions)

        input.setText("ESV SBLG")
        save.performClick()

        assertEquals(context.getString(R.string.error_invalid_versions), layout.error?.toString())
        assertEquals(listOf("ESV"), store.target(TargetId.STANDARD).versions)

        input.setText(" kjv , ESV ")
        save.performClick()

        assertNull(layout.error)
        assertEquals(listOf("kjv", "ESV"), store.target(TargetId.STANDARD).versions)
        assertEquals("kjv, ESV", input.text.toString())
    }

    @Test
    fun imeDoneAndFocusLossSaveValidVersions() {
        val activity = launch()
        val input = versionsInput(activity, TargetId.STANDARD)
        val layout = versionsLayout(activity, TargetId.STANDARD)

        input.setText("KJV, ESV")
        input.onEditorAction(EditorInfo.IME_ACTION_DONE)
        assertEquals(listOf("KJV", "ESV"), store.target(TargetId.STANDARD).versions)
        assertNull(layout.error)

        input.requestFocus()
        input.setText("SBLG")
        activity.findViewById<View>(R.id.hosted_url_input).requestFocus()
        idleMainLooper()
        assertEquals(listOf("SBLG"), store.target(TargetId.STANDARD).versions)
    }

    @Test
    fun pauseFlushesValidVersionEdits() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val activity = controller.get()
        versionsInput(activity, TargetId.STANDARD).setText("KJV, ESV")
        versionsInput(activity, TargetId.ORIGINAL).setText("ESV@@")

        controller.pause()

        assertEquals(listOf("KJV", "ESV"), store.target(TargetId.STANDARD).versions)
        assertEquals(TargetId.ORIGINAL.defaultTarget().versions, store.target(TargetId.ORIGINAL).versions)
        assertEquals(
            context.getString(R.string.error_invalid_versions),
            versionsLayout(activity, TargetId.ORIGINAL).error?.toString(),
        )
    }

    @Test
    fun optionCheckboxesSaveImmediately() {
        val activity = launch()

        optionBox(activity, TargetId.STANDARD, OptionFlag.X).performClick()
        optionBox(activity, TargetId.STANDARD, OptionFlag.H).performClick()

        assertEquals(
            setOf(OptionFlag.V, OptionFlag.U, OptionFlag.G, OptionFlag.X),
            store.target(TargetId.STANDARD).options,
        )
        assertTrue(store.target(TargetId.ORIGINAL).options.contains(OptionFlag.H))

        for (flag in OptionFlag.entries) {
            val box = optionBox(activity, TargetId.STANDARD, flag)
            if (box.isChecked) box.performClick()
        }
        assertEquals(emptySet<OptionFlag>(), store.target(TargetId.STANDARD).options)
        assertEquals(emptySet<OptionFlag>(), SettingsStore.from(context).target(TargetId.STANDARD).options)
    }

    @Test
    fun displayModeSelectionSavesImmediately() {
        val activity = launch()

        targetRoot(activity, TargetId.STANDARD)
            .findViewById<View>(R.id.mode_column_compare).performClick()

        assertEquals(DisplayMode.COLUMN_COMPARE, store.target(TargetId.STANDARD).displayMode)
        assertEquals(DisplayMode.INTERLEAVED, store.target(TargetId.ORIGINAL).displayMode)

        targetRoot(activity, TargetId.ORIGINAL)
            .findViewById<View>(R.id.mode_interlinear).performClick()

        assertEquals(DisplayMode.INTERLINEAR, store.target(TargetId.ORIGINAL).displayMode)
    }

    @Test
    fun invalidHostedUrlShowsInlineErrorWithoutNetworkCheck() {
        val activity = launch()
        val input = activity.findViewById<TextInputEditText>(R.id.hosted_url_input)
        val layout = activity.findViewById<TextInputLayout>(R.id.hosted_url_layout)

        input.setText("http://example.org/")
        activity.findViewById<MaterialButton>(R.id.save_hosted_url).performClick()

        assertEquals(context.getString(R.string.error_not_https), layout.error?.toString())
        assertTrue(fakeValidator.checkedUrls.isEmpty())
        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())
        assertEquals("http://example.org/", input.text.toString())

        input.setText("www.stepbible.org")
        activity.findViewById<MaterialButton>(R.id.save_hosted_url).performClick()

        assertEquals(context.getString(R.string.error_invalid_url), layout.error?.toString())
        assertTrue(fakeValidator.checkedUrls.isEmpty())
        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())
    }

    @Test
    fun successfulValidationSavesNormalisedHostedUrl() {
        val activity = launch()
        val input = activity.findViewById<TextInputEditText>(R.id.hosted_url_input)
        val layout = activity.findViewById<TextInputLayout>(R.id.hosted_url_layout)

        input.setText("  https://bible.example.org/step  ")
        activity.findViewById<MaterialButton>(R.id.save_hosted_url).performClick()
        idleMainLooper()

        assertEquals(listOf("https://bible.example.org/step/"), fakeValidator.checkedUrls)
        assertEquals("https://bible.example.org/step/", store.hostedUrl())
        assertEquals("https://bible.example.org/step/", input.text.toString())
        assertNull(layout.error)
        assertTrue(activity.findViewById<MaterialButton>(R.id.save_hosted_url).isEnabled)
        assertTrue(input.isEnabled)
        assertEquals(View.GONE, activity.findViewById<CircularProgressIndicator>(R.id.validation_progress).visibility)
        assertEquals(View.GONE, activity.findViewById<TextView>(R.id.validation_status).visibility)
    }

    @Test
    fun successfulValidationSavesFinalRedirectedHostedUrl() {
        fakeValidator.redirectTo = "https://bible.example.org/step/"
        val activity = launch()
        val input = activity.findViewById<TextInputEditText>(R.id.hosted_url_input)

        input.setText("https://example.org/")
        activity.findViewById<MaterialButton>(R.id.save_hosted_url).performClick()
        idleMainLooper()

        assertEquals("https://bible.example.org/step/", store.hostedUrl())
        assertEquals("https://bible.example.org/step/", input.text.toString())
    }

    @Test
    fun failedValidationShowsReasonAndKeepsPreviousHostedUrl() {
        fakeValidator.failure = HostedServerError.NOT_STEP_SERVER
        val activity = launch()
        val input = activity.findViewById<TextInputEditText>(R.id.hosted_url_input)
        val layout = activity.findViewById<TextInputLayout>(R.id.hosted_url_layout)

        input.setText("https://example.org/")
        activity.findViewById<MaterialButton>(R.id.save_hosted_url).performClick()
        idleMainLooper()

        assertEquals(context.getString(R.string.error_not_step_server), layout.error?.toString())
        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())
        assertEquals("https://example.org/", input.text.toString())
        assertTrue(activity.findViewById<MaterialButton>(R.id.save_hosted_url).isEnabled)
        assertTrue(input.isEnabled)
    }

    @Test
    fun validatorExceptionShowsUnreachableAndResetsState() {
        SettingsActivity.validatorFactory = {
            object : ServerValidator {
                override fun check(baseUrl: String): ServerCheckResult = error("unexpected")
                override fun cancel() = Unit
            }
        }
        val activity = launch()
        val input = hostedInput(activity)
        val layout = hostedLayout(activity)

        input.setText("https://bible.example.org/")
        saveHostedButton(activity).performClick()
        idleMainLooper()

        assertEquals(context.getString(R.string.error_unreachable), layout.error?.toString())
        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())
        assertEquals("https://bible.example.org/", input.text.toString())
        assertTrue(saveHostedButton(activity).isEnabled)
        assertTrue(input.isEnabled)
        assertEquals(
            View.GONE,
            activity.findViewById<CircularProgressIndicator>(R.id.validation_progress).visibility,
        )
    }

    @Test
    fun checkingStateIsShownWhileValidationRuns() {
        val queued = mutableListOf<Runnable>()
        SettingsActivity.validationExecutorFactory = { Executor { queued.add(it) } }
        val activity = launch()
        val input = activity.findViewById<TextInputEditText>(R.id.hosted_url_input)
        val save = activity.findViewById<MaterialButton>(R.id.save_hosted_url)
        val progress = activity.findViewById<CircularProgressIndicator>(R.id.validation_progress)
        val status = activity.findViewById<TextView>(R.id.validation_status)

        input.setText("https://bible.example.org")
        save.performClick()

        assertEquals(1, queued.size)
        assertEquals(View.VISIBLE, progress.visibility)
        assertEquals(View.VISIBLE, status.visibility)
        assertEquals(context.getString(R.string.checking_server), status.text.toString())
        assertFalse(save.isEnabled)
        assertFalse(input.isEnabled)
        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())

        queued.removeAt(0).run()
        idleMainLooper()

        assertEquals("https://bible.example.org/", store.hostedUrl())
        assertEquals(View.GONE, progress.visibility)
        assertEquals(View.GONE, status.visibility)
        assertTrue(save.isEnabled)
        assertTrue(input.isEnabled)
    }

    @Test
    fun hostedUrlImeDoneTriggersValidation() {
        val queued = mutableListOf<Runnable>()
        SettingsActivity.validationExecutorFactory = { Executor { queued.add(it) } }
        val activity = launch()
        val input = hostedInput(activity)
        val layout = hostedLayout(activity)

        input.setText("https://bible.example.org")
        input.onEditorAction(EditorInfo.IME_ACTION_DONE)

        assertEquals(1, queued.size)
        assertEquals(
            View.VISIBLE,
            activity.findViewById<CircularProgressIndicator>(R.id.validation_progress).visibility,
        )
        assertFalse(saveHostedButton(activity).isEnabled)
        assertFalse(input.isEnabled)

        queued.removeAt(0).run()
        idleMainLooper()

        assertEquals(listOf("https://bible.example.org/"), fakeValidator.checkedUrls)
        assertEquals("https://bible.example.org/", store.hostedUrl())
        assertEquals("https://bible.example.org/", input.text.toString())
        assertNull(layout.error)
        assertTrue(saveHostedButton(activity).isEnabled)
        assertTrue(input.isEnabled)
    }

    @Test
    fun rotationRestartsInFlightValidation() {
        val queued = mutableListOf<Runnable>()
        SettingsActivity.validationExecutorFactory = { Executor { queued.add(it) } }
        val validators = mutableListOf<FakeValidator>()
        SettingsActivity.validatorFactory = { FakeValidator().also { validators.add(it) } }
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val first = controller.get()
        hostedInput(first).setText("https://bible.example.org")
        saveHostedButton(first).performClick()
        assertEquals(1, queued.size)
        assertEquals(
            View.VISIBLE,
            first.findViewById<CircularProgressIndicator>(R.id.validation_progress).visibility,
        )

        controller.recreate()
        val second = controller.get()
        val oldValidator = validators[0]
        val newValidator = validators[1]

        assertEquals(1, oldValidator.cancelCount)
        assertEquals(2, queued.size)
        val input = hostedInput(second)
        val progress = second.findViewById<CircularProgressIndicator>(R.id.validation_progress)
        val status = second.findViewById<TextView>(R.id.validation_status)
        assertEquals(View.VISIBLE, progress.visibility)
        assertEquals(View.VISIBLE, status.visibility)
        assertEquals(context.getString(R.string.checking_server), status.text.toString())
        assertFalse(saveHostedButton(second).isEnabled)
        assertEquals("https://bible.example.org/", input.text.toString())

        queued.removeAt(0).run()
        idleMainLooper()
        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())
        assertEquals("https://bible.example.org/", input.text.toString())
        assertTrue(newValidator.checkedUrls.isEmpty())

        queued.removeAt(0).run()
        idleMainLooper()
        assertEquals(listOf("https://bible.example.org/"), newValidator.checkedUrls)
        assertEquals("https://bible.example.org/", store.hostedUrl())
        assertEquals("https://bible.example.org/", input.text.toString())
        assertEquals(View.GONE, progress.visibility)
    }

    @Test
    fun rotationRestartsValidationOfAlreadyStoredUrl() {
        val queued = mutableListOf<Runnable>()
        SettingsActivity.validationExecutorFactory = { Executor { queued.add(it) } }
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val first = controller.get()
        first.findViewById<TextInputEditText>(R.id.hosted_url_input).setText(DEFAULT_HOSTED_URL)
        first.findViewById<MaterialButton>(R.id.save_hosted_url).performClick()
        assertEquals(1, queued.size)

        controller.recreate()
        val second = controller.get()

        assertEquals(2, queued.size)
        assertEquals(
            View.VISIBLE,
            second.findViewById<CircularProgressIndicator>(R.id.validation_progress).visibility,
        )
        queued.removeAt(1).run()
        idleMainLooper()
        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())
        assertEquals(
            View.GONE,
            second.findViewById<CircularProgressIndicator>(R.id.validation_progress).visibility,
        )
    }

    @Test
    fun recreationKeepsDistinctTargetSettings() {
        val standard = TargetId.STANDARD.defaultTarget().copy(
            enabled = false,
            versions = listOf("KJV"),
            options = emptySet(),
            displayMode = DisplayMode.COLUMN,
        )
        val original = TargetId.ORIGINAL.defaultTarget().copy(
            enabled = true,
            versions = listOf("ESV", "SBLG"),
            options = setOf(OptionFlag.H),
            displayMode = DisplayMode.INTERLINEAR,
        )
        store.saveTarget(TargetId.STANDARD, standard)
        store.saveTarget(TargetId.ORIGINAL, original)
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()

        controller.recreate()
        val activity = controller.get()

        assertEquals(standard, store.target(TargetId.STANDARD))
        assertEquals(original, store.target(TargetId.ORIGINAL))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, componentState(TargetId.STANDARD))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, componentState(TargetId.ORIGINAL))
        assertFalse(enabledSwitch(activity, TargetId.STANDARD).isChecked)
        assertTrue(enabledSwitch(activity, TargetId.ORIGINAL).isChecked)
        assertEquals("KJV", versionsInput(activity, TargetId.STANDARD).text.toString())
        assertEquals("ESV, SBLG", versionsInput(activity, TargetId.ORIGINAL).text.toString())
        assertEquals(R.id.mode_column, displayModes(activity, TargetId.STANDARD).checkedRadioButtonId)
        assertEquals(R.id.mode_interlinear, displayModes(activity, TargetId.ORIGINAL).checkedRadioButtonId)
        assertFalse(optionBox(activity, TargetId.STANDARD, OptionFlag.H).isChecked)
        assertTrue(optionBox(activity, TargetId.ORIGINAL, OptionFlag.H).isChecked)
        assertFalse(optionBox(activity, TargetId.ORIGINAL, OptionFlag.V).isChecked)
    }

    @Test
    fun resetRestoresDefaultsAndReenablesAliases() {
        store.setHostedUrl("https://bible.example.org/")
        store.saveTarget(
            TargetId.STANDARD,
            store.target(TargetId.STANDARD).copy(
                enabled = false,
                versions = listOf("KJV"),
                options = emptySet(),
                displayMode = DisplayMode.COLUMN,
            ),
        )
        store.saveTarget(
            TargetId.ORIGINAL,
            store.target(TargetId.ORIGINAL).copy(versions = listOf("ESV")),
        )
        val activity = launch()
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, componentState(TargetId.STANDARD))

        activity.findViewById<MaterialButton>(R.id.reset_defaults).performClick()

        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())
        assertEquals(TargetId.STANDARD.defaultTarget(), store.target(TargetId.STANDARD))
        assertEquals(TargetId.ORIGINAL.defaultTarget(), store.target(TargetId.ORIGINAL))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, componentState(TargetId.STANDARD))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, componentState(TargetId.ORIGINAL))
        assertEquals(
            DEFAULT_HOSTED_URL,
            activity.findViewById<TextInputEditText>(R.id.hosted_url_input).text.toString(),
        )
        assertTrue(enabledSwitch(activity, TargetId.STANDARD).isChecked)
        assertEquals("ESV", versionsInput(activity, TargetId.STANDARD).text.toString())
        assertEquals("ESV, SBLG, THOT", versionsInput(activity, TargetId.ORIGINAL).text.toString())
        assertTrue(optionBox(activity, TargetId.STANDARD, OptionFlag.H).isChecked)
        assertEquals(R.id.mode_interleaved, displayModes(activity, TargetId.STANDARD).checkedRadioButtonId)
    }

    @Test
    fun noticesDialogShowsLicensesAndDisclaimerIsPresent() {
        val activity = launch()
        val disclaimer = activity.findViewById<TextView>(R.id.disclaimer).text.toString()
        assertTrue(disclaimer.contains("Not affiliated"))

        activity.findViewById<MaterialButton>(R.id.open_notices).performClick()

        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        assertTrue(dialog != null && dialog.isShowing)
        val message = dialog.findViewById<TextView>(android.R.id.message)?.text?.toString().orEmpty()
        assertTrue(message.contains("BSD 3-Clause"))
        assertTrue(message.contains("Apache License"))
        dialog.dismiss()
    }

    @Test
    fun destroyDuringValidationCancelsValidatorAndIgnoresResult() {
        val queued = mutableListOf<Runnable>()
        SettingsActivity.validationExecutorFactory = { Executor { queued.add(it) } }
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val activity = controller.get()
        hostedInput(activity).setText("https://bible.example.org/")
        saveHostedButton(activity).performClick()
        assertEquals(1, queued.size)

        controller.destroy()

        assertEquals(1, fakeValidator.cancelCount)
        queued.removeAt(0).run()
        idleMainLooper()
        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())
    }

    @Test
    fun destroyDismissesNoticesDialog() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val activity = controller.get()
        activity.findViewById<MaterialButton>(R.id.open_notices).performClick()
        val dialog = ShadowDialog.getLatestDialog()
        assertTrue(dialog.isShowing)

        controller.destroy()

        assertFalse(dialog.isShowing)
    }

    @Test
    fun resetDuringValidationCancelsAndIgnoresStaleResult() {
        val queued = mutableListOf<Runnable>()
        SettingsActivity.validationExecutorFactory = { Executor { queued.add(it) } }
        val activity = launch()
        val input = activity.findViewById<TextInputEditText>(R.id.hosted_url_input)

        input.setText("https://bible.example.org/")
        activity.findViewById<MaterialButton>(R.id.save_hosted_url).performClick()
        assertEquals(1, queued.size)

        activity.findViewById<MaterialButton>(R.id.reset_defaults).performClick()
        assertEquals(1, fakeValidator.cancelCount)
        assertEquals(
            View.GONE,
            activity.findViewById<CircularProgressIndicator>(R.id.validation_progress).visibility,
        )
        assertTrue(activity.findViewById<MaterialButton>(R.id.save_hosted_url).isEnabled)

        queued.removeAt(0).run()
        idleMainLooper()

        assertEquals(DEFAULT_HOSTED_URL, store.hostedUrl())
        assertEquals(
            DEFAULT_HOSTED_URL,
            activity.findViewById<TextInputEditText>(R.id.hosted_url_input).text.toString(),
        )
    }
}
