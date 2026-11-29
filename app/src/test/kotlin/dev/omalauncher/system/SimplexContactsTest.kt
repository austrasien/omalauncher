package dev.omalauncher.system

import org.junit.Assert.assertEquals
import org.junit.Test

class SimplexContactsTest {
    @Test
    fun readsMessagesXsExport() {
        val people =
            SimplexContacts.parse(
                """{"v":1,"token":"t0k","contacts":[{"id":4,"name":"Ada","photo":"c4.png","fav":true,"unread":2},{"id":7,"name":"Bob"},{"name":"no id"},{"id":9,"name":" "}]}""",
            )
        assertEquals(listOf("Ada", "Bob"), people.map { it.name })
        assertEquals(2, people[0].unread)
        assertEquals(0, people[1].unread)
        assertEquals("messagesx://chat/4?t=t0k", people[0].chatUrl)
        assertEquals("messagesx://call/7?t=t0k", people[1].callUrl)
    }

    @Test
    fun anythingElseIsNoContacts() {
        assertEquals(0, SimplexContacts.parse("not json").size)
        assertEquals(0, SimplexContacts.parse("""{"contacts":[{"id":1,"name":"Ada"}]}""").size)
    }
}
