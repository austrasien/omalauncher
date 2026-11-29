package dev.omalauncher.ui.home

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.omalauncher.R
import dev.omalauncher.Runtime
import dev.omalauncher.system.PhoneContacts
import dev.omalauncher.system.SimplexContacts
import dev.omalauncher.widgets.lang.rankMatches
import dev.omalauncher.system.hasPermission
import dev.omalauncher.ui.EdgeGap
import dev.omalauncher.ui.HomeGap
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.Palette
import dev.omalauncher.ui.TextSize
import dev.omalauncher.ui.rememberAskPermission
import dev.omalauncher.ui.tile

/**
 * Above the drawer while something is typed in the bar: the people whose names match it best, from the phone's
 * contacts and MessagesX's SimpleX ones, each with a call button: a phone one dials at once, a SimpleX one starts a
 * MessagesX audio call, and a tap on its row opens the conversation. Without the contacts permission, one line offers
 * it; a tap asks, and a refusal hides the offer for good (Android's settings can still grant it).
 */
@Composable
internal fun ContactHits(
    runtime: Runtime,
    query: String,
    modifier: Modifier = Modifier,
) {
    val contacts = runtime.contacts
    val context = LocalContext.current
    LifecycleResumeEffect(contacts) {
        contacts.recheck()
        onPauseOrDispose {}
    }
    val prefs = remember(context) { context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE) }
    var offerHidden by remember { mutableStateOf(prefs.getBoolean(OFFER_HIDDEN, false)) }
    val askContacts =
        rememberAskPermission(Manifest.permission.READ_CONTACTS) { granted ->
            contacts.recheck()
            if (!granted) {
                offerHidden = true
                prefs.edit { putBoolean(OFFER_HIDDEN, true) }
            }
        }
    val call = rememberCaller(runtime)
    val typed = query.trim()
    var hits by remember { mutableStateOf(emptyList<ContactHit>()) }
    LaunchedEffect(typed, contacts.granted) {
        if (typed.isEmpty()) {
            hits = emptyList()
            return@LaunchedEffect
        }
        // Enough phone ones that a much-picked one isn't cut before it's ranked.
        val phone = contacts.closest(typed, 50).map { ContactHit.Phone(it) }
        val simplex = runtime.simplex.all().map { ContactHit.Simplex(it) }
        val usage = runtime.contactUsage
        // The one picked most for this text first, whatever its match; the rest as names match.
        hits =
            rankMatches(phone + simplex, typed, name = { it.name })
                .map { it.first }
                .sortedByDescending { usage.count(typed, it.key) }
                .take(MAX_HITS)
    }
    if (typed.isEmpty()) return

    Column(
        modifier.fillMaxWidth().padding(start = EdgeGap, end = EdgeGap, top = HomeGap),
        verticalArrangement = Arrangement.spacedBy(HomeGap),
    ) {
        for (h in hits) {
            when (h) {
                is ContactHit.Phone ->
                    ContactRow(h.name, h.contact.number, onTap = null) {
                        runtime.contactUsage.picked(typed, h.key)
                        call(h.contact.number)
                    }
                is ContactHit.Simplex -> {
                    val c = h.contact
                    val detail = if (c.unread > 0) stringResource(R.string.contacts_simplex_unread, c.unread) else stringResource(R.string.contacts_simplex)
                    ContactRow(
                        c.name,
                        detail,
                        onTap = {
                            runtime.contactUsage.picked(typed, h.key)
                            runtime.simplex.open(c.chatUrl)
                        },
                    ) {
                        runtime.contactUsage.picked(typed, h.key)
                        runtime.simplex.open(c.callUrl)
                    }
                }
            }
        }
        // SimpleX contacts show without it; the phone's need it.
        if (!contacts.granted && !offerHidden) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .tile()
                    .clickable(onClickLabel = stringResource(R.string.contacts_allow)) { askContacts() }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                BasicText(stringResource(R.string.contacts_allow), style = Mono.copy(color = Palette.accent, fontSize = TextSize.Body))
            }
        }
    }
}

/** A row's person: from the phone's contacts, or MessagesX's SimpleX ones. */
private sealed interface ContactHit {
    val name: String

    /** Who it is for [ContactUsage]: "p:" and the phone's contact id, or "s:" and the SimpleX one. */
    val key: String

    class Phone(
        val contact: PhoneContacts.Contact,
    ) : ContactHit {
        override val name get() = contact.name
        override val key get() = "p:" + contact.id
    }

    class Simplex(
        val contact: SimplexContacts.Contact,
    ) : ContactHit {
        override val name get() = contact.name
        override val key get() = "s:" + contact.id
    }
}

/** At most this many people above the drawer, phone and SimpleX ones ranked together. */
private const val MAX_HITS = 3

/**
 * Calls a number at once: with the call permission straight away, without it asking first (from the tap that wants
 * the call); refused, the dialer opens on the number instead.
 */
@Composable
internal fun rememberCaller(runtime: Runtime): (String) -> Unit {
    val contacts = runtime.contacts
    val context = LocalContext.current
    // The number waiting for the permission's answer.
    var pending by remember { mutableStateOf<String?>(null) }
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            pending?.let { contacts.call(it, direct = granted) }
            pending = null
        }
    return { number ->
        if (context.hasPermission(Manifest.permission.CALL_PHONE)) {
            contacts.call(number, direct = true)
        } else {
            pending = number
            ask.launch(Manifest.permission.CALL_PHONE)
        }
    }
}

/** A contact's name and [detail] (its number, or SimpleX), [onTap] on the row if any, and at the end the call button. */
@Composable
private fun ContactRow(
    name: String,
    detail: String,
    onTap: (() -> Unit)?,
    onCall: () -> Unit,
) {
    val callLabel = stringResource(R.string.contacts_call, name)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).tile().then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            BasicText(name, style = Mono.copy(fontSize = TextSize.Item), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(detail, style = Mono.copy(color = Palette.muted, fontSize = TextSize.Small), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier
                .size(52.dp)
                .clickable(role = Role.Button, onClick = onCall)
                .semantics { contentDescription = callLabel },
            contentAlignment = Alignment.Center,
        ) { CallIcon(Palette.accent) }
    }
}

/** A phone handset drawn on a 24-unit grid, like [MicIcon]: earpiece at the top left, mouthpiece at the bottom right. */
@Composable
internal fun CallIcon(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val u = size.width / 24f
        drawPath(
            Path().apply {
                moveTo(6f * u, 5f * u)
                quadraticTo(5f * u, 19f * u, 19f * u, 18f * u)
            },
            color,
            style = Stroke(3f * u, cap = StrokeCap.Round),
        )
        drawLine(color, Offset(3.5f * u, 4.5f * u), Offset(9.5f * u, 4.5f * u), 3f * u, StrokeCap.Round)
        drawLine(color, Offset(19.5f * u, 14.5f * u), Offset(19.5f * u, 20.5f * u), 3f * u, StrokeCap.Round)
    }
}

private const val PREFS = "contacts"
private const val OFFER_HIDDEN = "offer_hidden"
