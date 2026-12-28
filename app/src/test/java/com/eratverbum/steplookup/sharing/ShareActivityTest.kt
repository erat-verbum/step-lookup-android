package com.eratverbum.steplookup.sharing

import com.eratverbum.steplookup.R
import com.eratverbum.steplookup.clearSettings
import android.app.Application
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.SpannedString
import androidx.test.core.app.ApplicationProvider
import com.eratverbum.steplookup.model.DisplayMode
import com.eratverbum.steplookup.model.OptionFlag
import com.eratverbum.steplookup.model.TargetId
import com.eratverbum.steplookup.settings.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareActivityTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clearSettings(context)
        ShadowToast.reset()
    }

    private fun shareIntent(
        alias: String?,
        text: String? = "John 3:16",
        type: String? = "text/plain",
        action: String = Intent.ACTION_SEND,
    ): Intent {
        val intent = Intent(action)
        if (type != null) intent.type = type
        if (text != null) intent.putExtra(Intent.EXTRA_TEXT, text)
        if (alias != null) {
            intent.component = ComponentName(context.packageName, "${context.packageName}.$alias")
        }
        return intent
    }

    private fun launch(intent: Intent): ShareActivity =
        Robolectric.buildActivity(ShareActivity::class.java, intent).setup().get()

    @Test
    fun standardEntryUsesDefaultTargetAndHostedUrl() {
        val activity = launch(shareIntent("ShareLookupStandard"))

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=John%203%3A16&options=HVUG&display=INTERLEAVED",
            started.dataString,
        )
        assertTrue(activity.isFinishing)
    }

    @Test
    fun originalLanguagesEntryUsesAllDefaultVersions() {
        val activity = launch(shareIntent("ShareLookupOriginal"))

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@version=SBLG@version=THOT@reference=John%203%3A16&options=HVUG&display=INTERLEAVED",
            started.dataString,
        )
    }

    @Test
    fun usesConfiguredHostedUrlAndTargetSettings() {
        val store = SettingsStore.from(context)
        store.setHostedUrl("https://bible.example.org/step/")
        store.saveTarget(
            TargetId.STANDARD,
            store.target(TargetId.STANDARD).copy(
                versions = listOf("KJV", "ESV"),
                options = setOf(OptionFlag.H, OptionFlag.X),
                displayMode = DisplayMode.COLUMN_COMPARE,
            ),
        )

        val activity = launch(shareIntent("ShareLookupStandard", text = "Genesis 1:1-3"))

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(
            "https://bible.example.org/step/?q=version=KJV@version=ESV@reference=Genesis%201%3A1-3&options=HX&display=COLUMN_COMPARE",
            started.dataString,
        )
    }

    @Test
    fun reducesHtmlAndCombinesMultipleReferences() {
        val activity = launch(
            shareIntent("ShareLookupStandard", text = "<b>John 3:16</b> and Romans 8:28"),
        )

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=John%203%3A16%2CRomans%208%3A28&options=HVUG&display=INTERLEAVED",
            started.dataString,
        )
    }

    @Test
    fun readsTextFromClipDataWhenExtraTextIsAbsent() {
        val intent = shareIntent("ShareLookupStandard", text = null)
        intent.clipData = ClipData.newPlainText("text", "Psalm 23:1-6")

        val activity = launch(intent)

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=Psalm%2023%3A1-6&options=HVUG&display=INTERLEAVED",
            started.dataString,
        )
    }

    @Test
    fun noReferenceShowsMessageAndDoesNotOpenBrowser() {
        val activity = launch(shareIntent("ShareLookupStandard", text = "Just a regular sentence."))

        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(context.getString(R.string.no_reference), ShadowToast.getTextOfLatestToast())
        assertTrue(activity.isFinishing)
    }

    @Test
    fun missingTextFinishesSilently() {
        val activity = launch(shareIntent("ShareLookupStandard", text = null))

        assertNull(shadowOf(activity).nextStartedActivity)
        assertNull(ShadowToast.getTextOfLatestToast())
        assertTrue(activity.isFinishing)
    }

    @Test
    fun unknownOrMissingComponentFinishesSilently() {
        val unknown = launch(shareIntent("ShareLookupESV"))
        assertNull(shadowOf(unknown).nextStartedActivity)
        assertNull(ShadowToast.getTextOfLatestToast())

        val missing = launch(shareIntent(alias = null))
        assertNull(shadowOf(missing).nextStartedActivity)
        assertNull(ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun nonSendOrNonTextIntentsAreIgnored() {
        val wrongAction = launch(shareIntent("ShareLookupStandard", action = Intent.ACTION_VIEW))
        assertNull(shadowOf(wrongAction).nextStartedActivity)
        assertNull(ShadowToast.getTextOfLatestToast())

        val wrongType = launch(shareIntent("ShareLookupStandard", type = "image/png"))
        assertNull(shadowOf(wrongType).nextStartedActivity)

        val noType = launch(shareIntent("ShareLookupStandard", type = null))
        assertNull(shadowOf(noType).nextStartedActivity)
    }

    @Test
    fun missingBrowserShowsMessage() {
        val application = context as Application
        shadowOf(application).checkActivities(true)

        val activity = launch(shareIntent("ShareLookupStandard"))

        assertEquals(context.getString(R.string.no_browser), ShadowToast.getTextOfLatestToast())
        assertTrue(activity.isFinishing)
    }

    @Test
    fun readsCharSequenceExtraText() {
        val intent = shareIntent("ShareLookupStandard", text = null)
        intent.putExtra(Intent.EXTRA_TEXT, SpannedString("John 3:16"))

        val activity = launch(intent)

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=John%203%3A16&options=HVUG&display=INTERLEAVED",
            started.dataString,
        )
    }

    @Test
    fun lowercaseReferenceIsLookedUp() {
        val activity = launch(shareIntent("ShareLookupStandard", text = "read john 3:16 today"))

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=john%203%3A16&options=HVUG&display=INTERLEAVED",
            started.dataString,
        )
    }

    @Test
    fun normalisesNonBreakingSpacesFromHtml() {
        val activity = launch(shareIntent("ShareLookupStandard", text = "<b>John&nbsp;3:16</b>"))

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=John%203%3A16&options=HVUG&display=INTERLEAVED",
            started.dataString,
        )
    }

    @Test
    fun readsHtmlTextFromClipDataWhenTextIsAbsent() {
        val intent = shareIntent("ShareLookupStandard", text = null)
        val item = ClipData.Item(null as CharSequence?, "<b>John&nbsp;3:16</b>")
        intent.clipData = ClipData("html", arrayOf("text/html"), item)

        val activity = launch(intent)

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=John%203%3A16&options=HVUG&display=INTERLEAVED",
            started.dataString,
        )
    }

    @Test
    fun readsHtmlExtraWhenPlainExtraIsAbsent() {
        val intent = shareIntent("ShareLookupStandard", text = null)
        intent.putExtra(Intent.EXTRA_HTML_TEXT, "<b>John&nbsp;3:16</b>")

        val activity = launch(intent)

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=John%203%3A16&options=HVUG&display=INTERLEAVED",
            started.dataString,
        )
    }

    @Test
    fun emptyExtraTextFallsBackToClipData() {
        val intent = shareIntent("ShareLookupStandard", text = "")
        intent.clipData = ClipData.newPlainText("text", "Psalm 23:1-6")

        val activity = launch(intent)

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(
            "https://www.stepbible.org/?q=version=ESV@reference=Psalm%2023%3A1-6&options=HVUG&display=INTERLEAVED",
            started.dataString,
        )
    }

    @Test
    fun emptyExtraTextWithoutClipDataShowsNoReference() {
        val activity = launch(shareIntent("ShareLookupStandard", text = ""))

        assertNull(shadowOf(activity).nextStartedActivity)
        assertEquals(context.getString(R.string.no_reference), ShadowToast.getTextOfLatestToast())
    }
}
