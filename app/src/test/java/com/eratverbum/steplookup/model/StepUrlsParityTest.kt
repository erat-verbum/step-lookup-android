package com.eratverbum.steplookup.model

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StepUrlsParityTest {

    @Test
    fun encodeReferenceMatchesAndroidUriEncode() {
        val samples = listOf(
            "John 3:16",
            "Genesis 1:2–3",
            "1 John 3:16,17; 2:1",
            "Deut 10:14,1 Chron 29:11,Job 41:11",
            "A-Z_a.z!~*'()",
            "Psalm 119",
            "Æ ø å 中文",
            "a@b",
            "a+b",
            "a/b?c=d&e=f",
            "",
        )
        for (sample in samples) {
            assertEquals(
                "Mismatch for: $sample",
                Uri.encode(sample).replace("@", "%40"),
                encodeReference(sample),
            )
        }
    }
}
