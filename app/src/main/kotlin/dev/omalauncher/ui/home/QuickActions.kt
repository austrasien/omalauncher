package dev.omalauncher.ui.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.omalauncher.R
import dev.omalauncher.Runtime
import dev.omalauncher.ui.EdgeGap
import dev.omalauncher.ui.HomeGap
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.Palette
import dev.omalauncher.ui.TextSize
import dev.omalauncher.ui.tile

/**
 * A line of actions above the drawer for what's typed: a number to call, text or add to contacts; an email to write
 * to; a web address to open; anything else to search the web or Maps for. Enter keeps doing what it did.
 */
@Composable
internal fun QuickActions(
    runtime: Runtime,
    query: String,
    modifier: Modifier = Modifier,
) {
    val actions = remember(query) { QuickAction.forText(query) }
    if (actions.isEmpty()) return
    val context = LocalContext.current
    val call = rememberCaller(runtime)
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = EdgeGap, end = EdgeGap, top = HomeGap)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(HomeGap),
    ) {
        for (a in actions) {
            BasicText(
                "[${stringResource(a.label)}]",
                Modifier
                    .tile()
                    .clickable { if (a.kind == QuickAction.Kind.Call) call(a.target) else a.open(context) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                style = Mono.copy(color = Palette.accent, fontSize = TextSize.Body),
                maxLines = 1,
            )
        }
    }
}

/** One action for what's typed: [kind] on [target] (the number, address or text). */
internal class QuickAction(
    val kind: Kind,
    val target: String,
) {
    enum class Kind(
        @param:StringRes val label: Int,
    ) {
        Call(R.string.action_call),
        Sms(R.string.action_sms),
        AddContact(R.string.action_add_contact),
        Mail(R.string.action_mail),
        Site(R.string.action_site),
        Web(R.string.action_web),
        Maps(R.string.action_maps),
    }

    val label get() = kind.label

    fun open(context: Context) {
        val intent =
            when (kind) {
                // Its own, through rememberCaller: it may ask for the permission first.
                Kind.Call -> Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", target, null))
                Kind.Sms -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", target, null))
                Kind.AddContact ->
                    Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                        .putExtra(ContactsContract.Intents.Insert.PHONE, target)
                Kind.Mail -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", target, null))
                Kind.Site -> Intent(Intent.ACTION_VIEW, Uri.parse(siteUrl(target)))
                Kind.Web -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(target)))
                Kind.Maps -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(target)))
            }
        // No app for it mustn't crash the launcher.
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    companion object {
        private val PHONE = Regex("""^\+?[0-9][0-9 .\-/()]*$""")
        private val MAIL = Regex("""^[^@\s]+@[^@\s]+\.[A-Za-z]{2,}$""")
        private val SITE = Regex("""^(https?://)?([A-Za-z0-9-]+\.)+[A-Za-z]{2,}(/\S*)?$""")

        /** The actions for [text], in the order they show. */
        fun forText(text: String): List<QuickAction> {
            val t = text.trim()
            if (t.isEmpty() || '\n' in t) return emptyList()
            // At least six digits, so a year or a small calculation isn't a number to call.
            if (PHONE.matches(t) && t.count(Char::isDigit) >= 6) {
                val number = t.filter { it.isDigit() || it == '+' }
                return listOf(Kind.Call, Kind.Sms, Kind.AddContact).map { QuickAction(it, number) }
            }
            if (MAIL.matches(t)) return listOf(QuickAction(Kind.Mail, t))
            if (SITE.matches(t)) return listOf(QuickAction(Kind.Site, t), QuickAction(Kind.Web, t))
            return listOf(QuickAction(Kind.Web, t), QuickAction(Kind.Maps, t))
        }

        /** A typed address as a URL: https:// unless it says otherwise. */
        fun siteUrl(text: String) = if (text.startsWith("http://") || text.startsWith("https://")) text else "https://$text"
    }
}
