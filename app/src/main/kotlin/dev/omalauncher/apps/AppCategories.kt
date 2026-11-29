package dev.omalauncher.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock

/**
 * The drawer's tab for each Android app, sorted automatically: [CONTACT], [WORK], [MEDIA], [OUTINGS], [GAMES] or
 * [TOOLS]. Apps that open a number, a text or an email are contact apps; then the category the app declares to
 * Android; then a few words in its package name; the rest are tools. Read once per package and kept.
 */
class AppCategories(
    private val context: Context,
) {
    private val cache = HashMap<String, String>()
    private var talkers: Set<String> = emptySet()
    private var talkersRead = 0L

    /** [pkg]'s tab. Main thread or not, one at a time: the drawer's list is built on one thread. */
    @Synchronized
    fun of(pkg: String): String {
        cache[pkg]?.let { return it }
        // A package not seen yet may be a new install that opens numbers too: read who does again, at most every few seconds.
        if (SystemClock.elapsedRealtime() - talkersRead > TALKERS_EVERY_MS) {
            talkers = readTalkers()
            talkersRead = SystemClock.elapsedRealtime()
        }
        val declared =
            runCatching { context.packageManager.getApplicationInfo(pkg, 0).category }.getOrDefault(ApplicationInfo.CATEGORY_UNDEFINED)
        return categoryOf(pkg, declared, pkg in talkers).also { cache[pkg] = it }
    }

    /** The packages that open tel:, smsto: or mailto:: dialers, messengers and mail apps. */
    private fun readTalkers(): Set<String> =
        listOf(Intent(Intent.ACTION_DIAL, Uri.parse("tel:0")), Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:0")), Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:a@b.c")))
            .flatMap { intent ->
                runCatching { context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL) }.getOrDefault(emptyList())
            }.mapTo(HashSet()) { it.activityInfo.packageName }

    companion object {
        const val CONTACT = "contact"
        const val WORK = "work"
        const val MEDIA = "media"
        const val OUTINGS = "outings"
        const val GAMES = "games"
        const val TOOLS = "tools"

        private const val TALKERS_EVERY_MS = 5_000L

        /** Words in package names, for the many apps that declare no category; the first list with a match wins. */
        private val WORDS =
            listOf(
                CONTACT to listOf("whatsapp", "telegram", "signal", "messag", "messenger", "chat", "mail", "dialer", "contacts", "sms", "simplex", "linkedin", "instagram", "facebook", "twitter", "threads", "discord", "viber", "skype"),
                WORK to listOf("docs", "sheets", "slides", "drive", "office", "calendar", "teams", "zoom", "slack", "notion", "keep", "obsidian", "termux", "github", "trello", "todo", "tasks", "pdf", "scanner", "bank", "revolut", "twint"),
                MEDIA to listOf("music", "spotify", "youtube", "photos", "camera", "gallery", "video", "netflix", "podcast", "radio", "player", "deezer", "tidal", "news", "reader", "kindle", "twitch"),
                OUTINGS to listOf("maps", "uber", "sbb", "cff", "booking", "airbnb", "waze", "transit", "citymapper", "trip", "travel", "flight", "airline", "taxi", "bolt", "weather", "meteo", "restaurant", "eat"),
                GAMES to listOf("game", "chess", "puzzle"),
            )

        /** The tab for an app: [talks] (opens numbers, texts or mail) first, then [declared] (ApplicationInfo.category), then [pkg]'s words. */
        fun categoryOf(
            pkg: String,
            declared: Int,
            talks: Boolean,
        ): String {
            if (talks) return CONTACT
            when (declared) {
                ApplicationInfo.CATEGORY_GAME -> return GAMES
                ApplicationInfo.CATEGORY_SOCIAL -> return CONTACT
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> return WORK
                ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE, ApplicationInfo.CATEGORY_NEWS -> return MEDIA
                ApplicationInfo.CATEGORY_MAPS -> return OUTINGS
            }
            val name = pkg.lowercase()
            return WORDS.firstOrNull { (_, words) -> words.any { it in name } }?.first ?: TOOLS
        }
    }
}
