package com.eratverbum.steplookup.settings

import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.eratverbum.steplookup.BuildConfig
import com.eratverbum.steplookup.R
import com.eratverbum.steplookup.model.DisplayMode
import com.eratverbum.steplookup.model.OptionFlag
import com.eratverbum.steplookup.model.TargetId
import com.eratverbum.steplookup.model.parseVersions
import com.eratverbum.steplookup.net.BaseUrlResult
import com.eratverbum.steplookup.net.HostedServerError
import com.eratverbum.steplookup.net.ServerCheckResult
import com.eratverbum.steplookup.net.ServerValidator
import com.eratverbum.steplookup.net.StepServerValidator
import com.eratverbum.steplookup.net.normalizeBaseUrl
import com.eratverbum.steplookup.sharing.ShareAliases
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Launcher activity and the app's only screen (R1, D3): hosted server, both lookup targets,
 * reset to defaults, and the app version.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var store: SettingsStore
    private lateinit var hostedLayout: TextInputLayout
    private lateinit var hostedInput: TextInputEditText
    private lateinit var saveHostedButton: MaterialButton
    private lateinit var progress: CircularProgressIndicator
    private lateinit var status: TextView
    private lateinit var validationExecutor: Executor

    private val targetViews = mutableMapOf<TargetId, TargetViews>()
    private var binding = false
    private var validating = false
    private var pendingValidationUrl: String? = null
    private var validationToken = 0
    private var validator: ServerValidator? = null
    private var noticesDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SettingsStore.from(this)
        ShareAliases.sync(this, store)
        validationExecutor = createExecutor()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_settings)
        applyWindowInsets()

        hostedLayout = findViewById(R.id.hosted_url_layout)
        hostedInput = findViewById(R.id.hosted_url_input)
        saveHostedButton = findViewById(R.id.save_hosted_url)
        val resetButton = findViewById<MaterialButton>(R.id.reset_defaults)
        progress = findViewById(R.id.validation_progress)
        status = findViewById(R.id.validation_status)

        saveHostedButton.setOnClickListener { saveHostedUrl() }
        resetButton.setOnClickListener { resetToDefaults() }
        findViewById<MaterialButton>(R.id.open_notices).setOnClickListener { showNotices() }
        hostedInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveHostedUrl()
                true
            } else {
                false
            }
        }

        bindTarget(TargetId.STANDARD, findViewById(R.id.target_standard))
        bindTarget(TargetId.ORIGINAL, findViewById(R.id.target_original))
        findViewById<TextView>(R.id.app_version).text =
            getString(R.string.app_version, BuildConfig.VERSION_NAME)

        renderAll()
    }

    override fun onPause() {
        super.onPause()
        for (id in TargetId.entries) saveVersions(id)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (validating) pendingValidationUrl?.let {
            outState.putString(KEY_PENDING_VALIDATION_URL, it)
        }
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        val pending = savedInstanceState.getString(KEY_PENDING_VALIDATION_URL) ?: return
        if (!validating) {
            hostedInput.setText(pending)
            startValidation(pending)
        }
    }

    override fun onDestroy() {
        noticesDialog?.dismiss()
        noticesDialog = null
        validationToken++
        pendingValidationUrl = null
        validator?.cancel()
        validator = null
        if (::validationExecutor.isInitialized) (validationExecutor as? ExecutorService)?.shutdownNow()
        super.onDestroy()
    }

    private fun applyWindowInsets() {
        val root = findViewById<View>(R.id.settings_root)
        val content = findViewById<View>(R.id.settings_content)
        val initialLeft = content.paddingLeft
        val initialTop = content.paddingTop
        val initialRight = content.paddingRight
        val initialBottom = content.paddingBottom
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, root).apply {
            // The status bar uses the dark teal primary variant in both modes, so keep light icons.
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = !dark
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            content.setPadding(
                initialLeft + bars.left,
                initialTop + bars.top,
                initialRight + bars.right,
                initialBottom + maxOf(bars.bottom, ime.bottom),
            )
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun bindTarget(id: TargetId, root: View) {
        // Both cards come from the same layout, so child IDs repeat. Block view-state
        // save/restore for the card; renderAll() restores everything from SettingsStore.
        root.setSaveFromParentEnabled(false)
        val targetLabel = getString(id.labelRes)
        root.findViewById<TextView>(R.id.target_title).text = targetLabel
        val enabled = root.findViewById<SwitchMaterial>(R.id.target_enabled)
        val versionsLayout = root.findViewById<TextInputLayout>(R.id.target_versions_layout)
        val versionsInput = root.findViewById<TextInputEditText>(R.id.target_versions_input)
        val versionsSave = root.findViewById<MaterialButton>(R.id.target_versions_save)
        val displayGroup = root.findViewById<RadioGroup>(R.id.target_display_modes)
        val optionsContainer = root.findViewById<LinearLayout>(R.id.target_options)

        enabled.contentDescription = describe(targetLabel, R.string.target_enabled)
        versionsInput.contentDescription = describe(targetLabel, R.string.versions_hint)
        versionsSave.contentDescription = describe(targetLabel, R.string.save_versions)
        for (option in displayModeRadios) {
            val radio = displayGroup.findViewById<RadioButton>(option.radioId)
            radio.contentDescription = describe(targetLabel, option.labelRes)
        }

        enabled.setOnCheckedChangeListener { _, isChecked ->
            if (binding) return@setOnCheckedChangeListener
            val current = store.target(id)
            if (current.enabled != isChecked) {
                store.saveTarget(id, current.copy(enabled = isChecked))
                ShareAliases.sync(this, store)
            }
        }
        versionsSave.setOnClickListener { saveVersions(id) }
        versionsInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveVersions(id)
                true
            } else {
                false
            }
        }
        versionsInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus && !binding) saveVersions(id)
        }
        displayGroup.setOnCheckedChangeListener { _, checkedId ->
            if (binding) return@setOnCheckedChangeListener
            val mode = displayModeForRadio(checkedId) ?: return@setOnCheckedChangeListener
            val current = store.target(id)
            if (current.displayMode != mode) {
                store.saveTarget(id, current.copy(displayMode = mode))
            }
        }

        val optionBoxes = OptionFlag.entries.map { flag -> flag to MaterialCheckBox(this) }
        for ((flag, box) in optionBoxes) {
            box.text = getString(flag.labelRes)
            box.contentDescription = describe(targetLabel, flag.labelRes)
            box.minimumHeight = dp(48)
            box.setOnCheckedChangeListener { _, _ ->
                if (binding) return@setOnCheckedChangeListener
                val selected = optionBoxes
                    .filter { (_, checkBox) -> checkBox.isChecked }
                    .map { (option, _) -> option }
                    .toSet()
                val current = store.target(id)
                if (current.options != selected) {
                    store.saveTarget(id, current.copy(options = selected))
                }
            }
            optionsContainer.addView(
                box,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }

        targetViews[id] = TargetViews(
            enabled = enabled,
            versionsLayout = versionsLayout,
            versionsInput = versionsInput,
            displayGroup = displayGroup,
            options = optionBoxes,
        )
    }

    private fun renderAll() {
        // Suppress listeners while writing store values into the controls (setting option
        // checkboxes one by one would otherwise look like intermediate user edits).
        binding = true
        try {
            hostedInput.setText(store.hostedUrl())
            hostedLayout.error = null
            for ((id, views) in targetViews) {
                val target = store.target(id)
                views.enabled.isChecked = target.enabled
                views.versionsInput.setText(target.versions.joinToString(", "))
                views.versionsLayout.error = null
                views.displayGroup.check(radioForDisplayMode(target.displayMode))
                for ((flag, box) in views.options) {
                    box.isChecked = flag in target.options
                }
            }
        } finally {
            binding = false
        }
    }

    private fun saveVersions(id: TargetId) {
        if (binding) return
        val views = targetViews.getValue(id)
        val raw = views.versionsInput.text?.toString().orEmpty()
        val versions = parseVersions(raw)
        if (versions == null) {
            views.versionsLayout.error = getString(R.string.error_invalid_versions)
            return
        }
        views.versionsLayout.error = null
        val current = store.target(id)
        if (current.versions != versions) {
            store.saveTarget(id, current.copy(versions = versions))
        }
        val canonical = versions.joinToString(", ")
        if (raw != canonical) views.versionsInput.setText(canonical)
    }

    private fun saveHostedUrl() {
        if (validating) return
        val raw = hostedInput.text?.toString().orEmpty()
        val normalized = when (val result = normalizeBaseUrl(raw)) {
            is BaseUrlResult.Valid -> result.url
            is BaseUrlResult.Invalid -> {
                hostedLayout.error = getString(errorMessage(result.error))
                return
            }
        }
        startValidation(normalized)
    }

    private fun startValidation(normalizedUrl: String) {
        pendingValidationUrl = normalizedUrl
        val token = ++validationToken
        hostedLayout.error = null
        setValidatingUi(true)
        val activeValidator = createValidator()
        validator = activeValidator
        validationExecutor.execute {
            val result = runCatching { activeValidator.check(normalizedUrl) }
                .getOrElse { ServerCheckResult.Failure(HostedServerError.UNREACHABLE) }
            runOnUiThread {
                if (token != validationToken || isDestroyed) return@runOnUiThread
                validator = null
                pendingValidationUrl = null
                setValidatingUi(false)
                when (result) {
                    is ServerCheckResult.Success -> {
                        store.setHostedUrl(result.url)
                        hostedInput.setText(result.url)
                        hostedLayout.error = null
                    }
                    is ServerCheckResult.Failure -> {
                        hostedLayout.error = getString(errorMessage(result.error))
                    }
                    ServerCheckResult.Cancelled -> Unit
                }
            }
        }
    }

    private fun setValidatingUi(running: Boolean) {
        validating = running
        saveHostedButton.isEnabled = !running
        hostedInput.isEnabled = !running
        progress.isVisible = running
        status.isVisible = running
        if (running) status.text = getString(R.string.checking_server)
    }

    private fun resetToDefaults() {
        cancelPendingValidation()
        store.resetToDefaults()
        ShareAliases.sync(this, store)
        renderAll()
    }

    private fun cancelPendingValidation() {
        if (!validating) return
        validationToken++
        pendingValidationUrl = null
        validator?.cancel()
        validator = null
        setValidatingUi(false)
    }

    private fun showNotices() {
        if (noticesDialog?.isShowing == true) return
        val text = resources.openRawResource(R.raw.notices).bufferedReader().use { it.readText() }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.notices_title)
            .setMessage(text)
            .setPositiveButton(android.R.string.ok, null)
            .create()
        dialog.setOnDismissListener { noticesDialog = null }
        noticesDialog = dialog
        dialog.show()
    }

    private fun createValidator(): ServerValidator =
        if (BuildConfig.DEBUG) validatorFactory() else StepServerValidator()

    private fun createExecutor(): Executor =
        if (BuildConfig.DEBUG) validationExecutorFactory() else Executors.newSingleThreadExecutor()

    private fun describe(targetLabel: String, @StringRes labelRes: Int): String =
        getString(R.string.control_description, targetLabel, getString(labelRes))

    private fun displayModeForRadio(checkedId: Int): DisplayMode? =
        displayModeRadios.firstOrNull { it.radioId == checkedId }?.mode

    private fun radioForDisplayMode(mode: DisplayMode): Int =
        displayModeRadios.first { it.mode == mode }.radioId

    @StringRes
    private fun errorMessage(error: HostedServerError): Int = when (error) {
        HostedServerError.INVALID_URL -> R.string.error_invalid_url
        HostedServerError.NOT_HTTPS -> R.string.error_not_https
        HostedServerError.HAS_QUERY -> R.string.error_has_query
        HostedServerError.HAS_FRAGMENT -> R.string.error_has_fragment
        HostedServerError.HAS_USER_INFO -> R.string.error_has_user_info
        HostedServerError.UNREACHABLE -> R.string.error_unreachable
        HostedServerError.INSECURE_REDIRECT -> R.string.error_insecure_redirect
        HostedServerError.TOO_MANY_REDIRECTS -> R.string.error_too_many_redirects
        HostedServerError.HTTP_ERROR -> R.string.error_http
        HostedServerError.NOT_STEP_SERVER -> R.string.error_not_step_server
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class TargetViews(
        val enabled: SwitchMaterial,
        val versionsLayout: TextInputLayout,
        val versionsInput: TextInputEditText,
        val displayGroup: RadioGroup,
        val options: List<Pair<OptionFlag, MaterialCheckBox>>,
    )

    private data class DisplayModeRadio(
        val radioId: Int,
        val mode: DisplayMode,
        @StringRes val labelRes: Int,
    )

    companion object {
        private const val KEY_PENDING_VALIDATION_URL = "pending_validation_url"

        private val displayModeRadios = listOf(
            DisplayModeRadio(R.id.mode_interleaved, DisplayMode.INTERLEAVED, R.string.display_interleaved),
            DisplayModeRadio(
                R.id.mode_interleaved_compare,
                DisplayMode.INTERLEAVED_COMPARE,
                R.string.display_interleaved_compare,
            ),
            DisplayModeRadio(R.id.mode_interlinear, DisplayMode.INTERLINEAR, R.string.display_interlinear),
            DisplayModeRadio(R.id.mode_column, DisplayMode.COLUMN, R.string.display_column),
            DisplayModeRadio(
                R.id.mode_column_compare,
                DisplayMode.COLUMN_COMPARE,
                R.string.display_column_compare,
            ),
        )

        // Test seams; only consulted in debug builds (see createValidator/createExecutor).
        @Volatile
        internal var validatorFactory: () -> ServerValidator = { StepServerValidator() }

        @Volatile
        internal var validationExecutorFactory: () -> Executor = {
            Executors.newSingleThreadExecutor()
        }
    }
}
