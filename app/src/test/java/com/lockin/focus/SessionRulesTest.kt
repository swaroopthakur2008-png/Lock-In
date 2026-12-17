package com.lockin.focus

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRulesTest {
    @Test
    fun supportsCustomDurationsWithinFourHours() {
        assertTrue(SessionRules.isDurationAllowed(1))
        assertTrue(SessionRules.isDurationAllowed(240))
        assertFalse(SessionRules.isDurationAllowed(0))
        assertFalse(SessionRules.isDurationAllowed(241))
    }

    @Test
    fun remainingTimeIsFormattedAsMinutesAndSeconds() {
        assertTrue(formatRemaining(65_000) == "01:05")
        assertTrue(formatRemaining(-1) == "00:00")
    }
}
