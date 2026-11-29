package dev.omalauncher.system

import org.junit.Assert.assertEquals
import org.junit.Test

class ContactUsageTest {
    private val day = 24 * 3600L
    private val now = 1_800_000_000L

    @Test
    fun picksReadBackAsWritten() {
        val p = mapOf("p:12" to listOf(now - 2, now - 1), "s:4" to listOf(now))
        assertEquals(p, ContactUsage.picks(ContactUsage.write(p)))
        assertEquals(emptyMap<String, List<Long>>(), ContactUsage.picks(null))
        assertEquals(mapOf("s:4" to listOf(5L)), ContactUsage.picks("broken;s:4=5;=2;p:1=x"))
    }

    @Test
    fun onlyTheLast30DaysCount() {
        val p = mapOf("p:1" to listOf(now - 40 * day, now - 29 * day, now - day), "p:2" to listOf(now - 31 * day))
        val recent = ContactUsage.recent(p, now)
        assertEquals(mapOf("p:1" to listOf(now - 29 * day, now - day)), recent)
    }

    @Test
    fun theMostPickedPeopleAreKept() {
        val many = (1..12).associate { n -> "p:$n" to List(n) { now - it } }
        val kept = ContactUsage.picks(ContactUsage.write(many))
        assertEquals(8, kept.size)
        assertEquals((5..12).toSet(), kept.values.map { it.size }.toSet())
    }

    @Test
    fun textIsFoldedLikeTheBarsSearch() {
        assertEquals("leila", ContactUsage.fold("  Leïla "))
    }
}
