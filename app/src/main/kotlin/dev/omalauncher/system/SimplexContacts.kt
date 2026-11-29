package dev.omalauncher.system

import android.content.Context
import android.os.SystemClock
import dev.omalauncher.storage.PhoneFolders
import dev.omalauncher.widgets.lang.Json
import dev.omalauncher.widgets.lang.Lst
import dev.omalauncher.widgets.lang.Num
import dev.omalauncher.widgets.lang.Obj
import dev.omalauncher.widgets.lang.Str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The SimpleX contacts MessagesX exports to Documents/MessagesX/contacts.json, for the bar's contact rows: a tap opens
 * the conversation, the call button starts an audio call, both through MessagesX's own links. Read through the phone
 * folders the user gave the launcher (settings › permissions › folders: MessagesX, or Documents above it), the way the
 * messagesx widget reads them; without one, there are none.
 */
class SimplexContacts(
    private val context: Context,
    private val folders: PhoneFolders,
) {
    class Contact(
        val id: Long,
        val name: String,
        val unread: Int,
        /** The export's token, which MessagesX's links must carry. */
        val token: String,
    ) {
        val chatUrl get() = "messagesx://chat/$id?t=$token"
        val callUrl get() = "messagesx://call/$id?t=$token"
    }

    private var cached: List<Contact> = emptyList()
    private var cachedModified = -1L
    private var lookedAt = 0L

    /** Every contact, read again at most every few seconds, and parsed again only once the export changed. */
    suspend fun all(): List<Contact> =
        withContext(Dispatchers.IO) {
            synchronized(this@SimplexContacts) {
                if (SystemClock.elapsedRealtime() - lookedAt < LOOK_EVERY_MS) return@synchronized cached
                lookedAt = SystemClock.elapsedRealtime()
                val doc =
                    runCatching {
                        val granted = folders.folders()
                        PATHS.firstNotNullOfOrNull { folders.find(it, granted) }
                    }.getOrNull()
                if (doc == null) {
                    cached = emptyList()
                    cachedModified = -1L
                } else if (doc.modified != cachedModified) {
                    val text = runCatching { context.contentResolver.openInputStream(doc.uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
                    cached = text?.let(::parse).orEmpty()
                    cachedModified = doc.modified
                }
                cached
            }
        }

    /** Opens [url], one of a contact's links, in MessagesX. */
    fun open(url: String) {
        context.openUrl(url)
    }

    companion object {
        /** Where contacts.json is, by the folder granted: MessagesX itself, or Documents above it. */
        private val PATHS = listOf("MessagesX/contacts.json", "Documents/MessagesX/contacts.json")

        private const val LOOK_EVERY_MS = 5_000L

        /** contacts.json's `{token, contacts: [{id, name, unread, …}]}`; what isn't that, none. */
        fun parse(text: String): List<Contact> {
            val root = runCatching { Json.parse(text) }.getOrNull() as? Obj ?: return emptyList()
            val token = (root.fields["token"] as? Str)?.toString() ?: return emptyList()
            val list = root.fields["contacts"] as? Lst ?: return emptyList()
            return list.items.mapNotNull { v ->
                val c = v as? Obj ?: return@mapNotNull null
                val id = (c.fields["id"] as? Num)?.v?.toLong() ?: return@mapNotNull null
                val name = (c.fields["name"] as? Str)?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                Contact(id, name, (c.fields["unread"] as? Num)?.v?.toInt() ?: 0, token)
            }
        }
    }
}
