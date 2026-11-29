package dev.omalauncher.system

import dev.omalauncher.system.PhoneContacts.Row
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneContactsTest {
    private fun row(
        id: Long,
        name: String,
        number: String,
        primary: Boolean = false,
        mobile: Boolean = false,
    ) = Row(id, name, number, primary, mobile)

    @Test
    fun onePersonPerContactEvenFromSeveralAccounts() {
        val people = PhoneContacts.people(listOf(row(1, "Ada Example", "+41 11"), row(1, "Ada Example", "+41 22"), row(2, "Bob Sample", "+41 33")))
        assertEquals(listOf("Ada Example", "Bob Sample"), people.map { it.name })
    }

    @Test
    fun theDefaultNumberThenAMobileThenTheFirst() {
        val primary = PhoneContacts.people(listOf(row(1, "A", "home", mobile = false), row(1, "A", "mobile", mobile = true), row(1, "A", "default", primary = true)))
        assertEquals("default", primary.single().number)
        val mobile = PhoneContacts.people(listOf(row(1, "A", "home"), row(1, "A", "mobile", mobile = true)))
        assertEquals("mobile", mobile.single().number)
        val first = PhoneContacts.people(listOf(row(1, "A", "home"), row(1, "A", "work")))
        assertEquals("home", first.single().number)
    }

    @Test
    fun rowsWithoutANameOrNumberAreLeftOut() {
        assertEquals(emptyList<String>(), PhoneContacts.people(listOf(row(1, "", "+41 11"), row(2, "Ada", " "))).map { it.name })
    }

    @Test
    fun theTwoClosestIgnoringAccentsAndCase() {
        val people = PhoneContacts.people(listOf(row(1, "Zoë Fictive", "1"), row(2, "Zoltan Placeholder", "2"), row(3, "Ezra Zoom", "3"), row(4, "Mara Test", "4")))
        // A first name's prefix beats a last name's, which beats letters inside a word.
        assertEquals(listOf("Zoë Fictive", "Zoltan Placeholder"), PhoneContacts.closest(people, "zo", 2).map { it.name })
        // Zoltan Placeholder has z, o and e in that order: a weak match, after the exact first name.
        assertEquals("Zoë Fictive", PhoneContacts.closest(people, "ZOE", 2).first().name)
        assertEquals(listOf("Ezra Zoom"), PhoneContacts.closest(people, "zoom", 2).map { it.name })
        assertEquals(emptyList<String>(), PhoneContacts.closest(people, "quentin", 2).map { it.name })
    }
}
