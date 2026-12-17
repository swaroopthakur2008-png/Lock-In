package com.lockin.blocking

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockingRulesTest {
    @Test
    fun domainRulesIncludeSubdomainsButNotLookalikes() {
        val blocked = setOf("example.com")

        assertTrue(BlockingRules.domainMatches("example.com", blocked))
        assertTrue(BlockingRules.domainMatches("video.example.com.", blocked))
        assertFalse(BlockingRules.domainMatches("notexample.com", blocked))
        assertFalse(BlockingRules.domainMatches("example.com.attacker.test", blocked))
    }

    @Test
    fun domainNormalizationRejectsMalformedNames() {
        assertTrue(BlockingRules.normalizeDomain("  Example.COM. ") == "example.com")
        assertTrue(BlockingRules.normalizeDomain("bücher.de") == "xn--bcher-kva.de")
        assertNull(BlockingRules.normalizeDomain("https://example.com"))
        assertNull(BlockingRules.normalizeDomain("one-label"))
    }

    @Test
    fun shortFormCheckRequiresExactLabelAndSelectedState() {
        assertTrue(BlockingRules.isSelectedShortFormLabel(
            BlockingRules.YOUTUBE_PACKAGE, "Shorts", true, true, false
        ))
        assertFalse(BlockingRules.isSelectedShortFormLabel(
            BlockingRules.YOUTUBE_PACKAGE, "Shorts", false, true, false
        ))
        assertFalse(BlockingRules.isSelectedShortFormLabel(
            BlockingRules.YOUTUBE_PACKAGE, "Shorts is great", true, true, false
        ))
        assertFalse(BlockingRules.isSelectedShortFormLabel(
            BlockingRules.INSTAGRAM_PACKAGE, "Reels", true, true, false
        ))
    }
}
