package dev.omalauncher.system

import android.content.Context
import androidx.core.content.edit
import dev.omalauncher.widgets.lang.foldAccents

/**
 * Which contacts the bar's rows were used for (a call or a conversation opened), by what was typed then, so the one
 * picked most for a given text comes first the next time it's typed. Each pick is kept with its time, and only those of
 * the last 30 days count. A pick after typing "mat" counts for "m", "ma" and "mat", as those were typed on the way.
 * Kept on the phone only.
 */
class ContactUsage(
    context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** How often [key] was picked in the last 30 days after typing [query] exactly. */
    fun count(
        query: String,
        key: String,
        now: Long = System.currentTimeMillis() / 1000,
    ): Int = recent(picks(prefs.getString(QUERY + fold(query), null)), now)[key]?.size ?: 0

    /** [key] picked now after typing [query]: counts for each start of it. Picks older than 30 days go as it's saved. */
    fun picked(
        query: String,
        key: String,
        now: Long = System.currentTimeMillis() / 1000,
    ) {
        val q = fold(query)
        if (q.isEmpty()) return
        prefs.edit {
            for (n in 1..minOf(q.length, MAX_QUERY)) {
                val name = QUERY + q.substring(0, n)
                val all = recent(picks(prefs.getString(name, null)), now).toMutableMap()
                all[key] = all[key].orEmpty() + now
                putString(name, write(all))
            }
        }
    }

    companion object {
        private const val PREFS = "contact_usage"

        /** Not "q:", which held plain counts before the picks had times: those are left unread. */
        private const val QUERY = "t:"

        /** How long a pick counts, in seconds. */
        const val WINDOW = 30L * 24 * 3600

        /** Longer texts are counted as their first 24 letters. */
        private const val MAX_QUERY = 24

        /** At most this many people remembered for one text, the most picked. */
        private const val MAX_PER_QUERY = 8

        /** At most this many picks kept for one person and one text, the latest. */
        private const val MAX_PICKS = 60

        fun fold(query: String) = foldAccents(query.trim()).take(MAX_QUERY)

        /** "p:12=1795900000,1795990000;s:4=1795000000": each person's picks, in Unix seconds. */
        fun picks(text: String?): Map<String, List<Long>> =
            text.orEmpty().split(';').mapNotNull { part ->
                val key = part.substringBeforeLast('=', "")
                val times = part.substringAfterLast('=').split(',').mapNotNull { it.toLongOrNull() }
                if (key.isEmpty() || times.isEmpty()) null else key to times
            }.toMap()

        /** Only the picks of the last 30 days before [now], and only the people who still have some. */
        fun recent(
            picks: Map<String, List<Long>>,
            now: Long,
        ): Map<String, List<Long>> = picks.mapValues { (_, t) -> t.filter { now - it < WINDOW } }.filterValues { it.isNotEmpty() }

        fun write(picks: Map<String, List<Long>>): String =
            picks.entries
                .sortedByDescending { it.value.size }
                .take(MAX_PER_QUERY)
                .joinToString(";") { (key, t) -> key + "=" + t.sorted().takeLast(MAX_PICKS).joinToString(",") }
    }
}
