package com.eratverbum.steplookup.sharing

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Html
import android.widget.Toast
import androidx.annotation.StringRes
import com.eratverbum.steplookup.R
import com.eratverbum.steplookup.model.buildLookupUrl
import com.eratverbum.steplookup.parser.extractBibleReference
import com.eratverbum.steplookup.parser.parseReference
import com.eratverbum.steplookup.settings.SettingsStore

/**
 * Headless share target behind the two exported activity aliases (D4, D5, D6).
 * Extracts a Bible reference from shared text and opens the hosted page in the default browser.
 */
class ShareActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleShare(intent)
        finish()
    }

    private fun handleShare(intent: Intent) {
        val targetId = ShareAliases.targetFor(this, intent.component?.className) ?: return
        val normalizedText = when (intent.action) {
            Intent.ACTION_SEND -> sharedSendText(intent)?.let(::normalizeSpaces)?.let {
                Html.fromHtml(it, Html.FROM_HTML_MODE_COMPACT).toString().replace(UNICODE_SPACES, " ")
            }
            Intent.ACTION_PROCESS_TEXT ->
                intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.let(::normalizeSpaces)
            else -> null
        } ?: return
        val refs = extractBibleReference(normalizedText)
        if (refs.isEmpty()) {
            toast(R.string.no_reference)
            return
        }
        val parsed = parseReference(refs.joinToString(", "))
        if (parsed.isBlank()) {
            toast(R.string.no_reference)
            return
        }
        val store = SettingsStore.from(this)
        val url = buildLookupUrl(store.hostedUrl(), store.target(targetId), parsed)
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            toast(R.string.no_browser)
        }
    }

    private fun sharedSendText(intent: Intent): String? {
        if (intent.type?.startsWith("text/") != true) return null
        val extraText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        val extraHtml = intent.getCharSequenceExtra(Intent.EXTRA_HTML_TEXT)?.toString()
        val clipItem = intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val clipText = clipItem?.text?.toString()
        val clipHtml = clipItem?.htmlText
        return listOf(extraText, extraHtml, clipText, clipHtml)
            .firstOrNull { !it.isNullOrEmpty() }
            ?: extraText ?: extraHtml ?: clipText ?: clipHtml
    }

    private fun normalizeSpaces(text: String): String = text.replace(UNICODE_SPACES, " ")

    private fun toast(@StringRes res: Int) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
    }

    companion object {
        // Java/Kotlin \s matches ASCII whitespace only; normalize Unicode separators
        // (e.g. &nbsp;, line/paragraph separators) and non-Z whitespace to ASCII space.
        private val UNICODE_SPACES = Regex("[\\p{Z}\\u0085\\u180E]")
    }
}
