package dev.omalauncher.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.omalauncher.widgets.lang.rankMatches
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The phone's contacts that have a number, the Google account's synced ones among them, for the two closest to what's
 * typed in the bar ([dev.omalauncher.ui.home.ContactHits]). Read only (READ_CONTACTS), asked for from a tap there and
 * never by typing. Read once and kept until the address book changes.
 */
class PhoneContacts(
    private val context: Context,
) {
    /** A person, with the one number a tap on call dials. */
    class Contact(
        val id: Long,
        val name: String,
        val number: String,
    )

    /** One phone number row of the contacts provider. */
    class Row(
        val contactId: Long,
        val name: String,
        val number: String,
        val primary: Boolean,
        val mobile: Boolean,
    )

    /** State, so the rows appear the moment it's granted. */
    var granted by mutableStateOf(check())
        private set

    @Volatile
    private var cache: List<Contact>? = null
    private var observer: ContentObserver? = null

    private fun check() = context.hasPermission(Manifest.permission.READ_CONTACTS)

    /** Granted or taken back in Android's settings while away: checked as home resumes. */
    fun recheck() {
        granted = check()
        if (!granted) cache = null
    }

    /** The [max] people whose names match [query] best, as the bar ranks apps; none without the permission. */
    suspend fun closest(
        query: String,
        max: Int = 2,
    ): List<Contact> {
        if (!granted || query.isBlank()) return emptyList()
        return try {
            val people = cache ?: withContext(Dispatchers.IO) { people(load()) }.also { cache = it; observe() }
            withContext(Dispatchers.Default) { closest(people, query, max) }
        } catch (_: SecurityException) {
            // Taken back while the launcher ran.
            recheck()
            emptyList()
        }
    }

    /** Calls [number] straight away when [direct] (CALL_PHONE granted), otherwise opens the dialer on it. */
    fun call(
        number: String,
        direct: Boolean,
    ) {
        val intent = Intent(if (direct) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // A permission taken back just now, or a phone without a dialer, mustn't crash the launcher.
        runCatching { context.startActivity(intent) }.onFailure { if (direct) call(number, direct = false) }
    }

    /** Forgets the people read once the address book changes, so the next keystroke reads them again. */
    private fun observe() {
        if (observer != null) return
        val o = changeObserver(Handler(Looper.getMainLooper())) { cache = null }
        runCatching { context.contentResolver.registerContentObserver(Phone.CONTENT_URI, true, o) }.onSuccess { observer = o }
    }

    private fun load(): List<Row> {
        val projection = arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER, Phone.IS_SUPER_PRIMARY, Phone.TYPE)
        val rows = ArrayList<Row>()
        context.contentResolver.query(Phone.CONTENT_URI, projection, null, null, "${Phone.DISPLAY_NAME_PRIMARY} ASC")?.use { c ->
            while (c.moveToNext()) {
                rows +=
                    Row(
                        contactId = c.getLong(0),
                        name = c.getString(1).orEmpty(),
                        number = c.getString(2).orEmpty(),
                        primary = c.getInt(3) != 0,
                        mobile = c.getInt(4) == Phone.TYPE_MOBILE,
                    )
            }
        }
        return rows
    }

    companion object {
        /**
         * One [Contact] per person, in the rows' order: a person synced from several accounts is several rows with one
         * contact id. Their number is the one marked default, else a mobile, else the first.
         */
        fun people(rows: List<Row>): List<Contact> =
            rows
                .filter { it.name.isNotBlank() && it.number.isNotBlank() }
                .groupBy { it.contactId }
                .map { (id, own) ->
                    val best = own.firstOrNull { it.primary } ?: own.firstOrNull { it.mobile } ?: own.first()
                    Contact(id, best.name, best.number)
                }

        /** The [max] of [people] that match [query] best, by the bar's own ranking: accents and case don't matter. */
        fun closest(
            people: List<Contact>,
            query: String,
            max: Int,
        ): List<Contact> = rankMatches(people, query, name = { it.name }).take(max).map { it.first }
    }
}
