package dev.omalauncher.ui.home

import dev.omalauncher.ui.home.QuickAction.Kind
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickActionTest {
    private fun kinds(s: String) = QuickAction.forText(s).map { it.kind }

    @Test
    fun aNumberCanBeCalledTextedOrAdded() {
        assertEquals(listOf(Kind.Call, Kind.Sms, Kind.AddContact), kinds("079 123 45 67"))
        assertEquals("+41791234567", QuickAction.forText("+41 79 123 45 67").first().target)
        assertEquals("0791234567", QuickAction.forText("079-123-45-67").first().target)
    }

    @Test
    fun aMailOrASite() {
        assertEquals(listOf(Kind.Mail), kinds("someone@example.org"))
        assertEquals(listOf(Kind.Site, Kind.Web), kinds("example.org"))
        assertEquals(listOf(Kind.Site, Kind.Web), kinds("https://example.org/a/b"))
        assertEquals("https://example.org", QuickAction.siteUrl("example.org"))
    }

    @Test
    fun anythingElseIsSearched() {
        assertEquals(listOf(Kind.Web, Kind.Maps), kinds("pizzeria near me"))
        // A year, or a sum, is too short to be a number to call.
        assertEquals(listOf(Kind.Web, Kind.Maps), kinds("2026"))
        assertEquals(emptyList<Kind>(), kinds("  "))
        assertEquals(emptyList<Kind>(), kinds("two\nlines"))
    }
}
