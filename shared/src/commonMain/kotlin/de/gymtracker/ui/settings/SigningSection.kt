package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.core.release.SigningExpiry
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.data.update.SigningStore
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.OutlinedButton
import de.gymtracker.ui.common.rememberOpenLink
import de.gymtracker.ui.theme.LocalAppColors
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

private const val ALTSTORE = "altstore://"

/** "heute um 18:00 Uhr", "morgen um 18:00 Uhr", sonst "am Dienstag, 29. Dezember, um 18:00 Uhr". */
fun expiryText(at: Instant, now: Instant, zone: TimeZone): String {
    val end = at.toLocalDateTime(zone)
    val day = when (now.toLocalDateTime(zone).date.daysUntil(end.date)) {
        0 -> tr("heute", "today")
        1 -> tr("morgen", "tomorrow")
        else -> tr("am ${end.date.format(LocalizedDate.weekdayLong)},", "on ${end.date.format(LocalizedDate.weekdayLong)},")
    }
    return tr("$day um ${end.format(LocalizedDate.time)} Uhr", "$day at ${end.format(LocalizedDate.time)}")
}

/** Karte im Dashboard, ab zwei Tagen vor dem Ablauf. */
@Composable
fun SigningCard(store: SigningStore) {
    val expiry by store.expiry.collectAsState()
    val now = Clock.System.now()
    if (!expiry.isSoon(now)) return
    AppCard(Modifier.fillMaxWidth().border(BorderStroke(1.dp, LocalAppColors.current.coral), MaterialTheme.shapes.large)) {
        Text(tr("Signierung", "Signing"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            tr("Läuft ${if (expiry.estimated) "spätestens " else ""}${expiryText(expiry.at, now, TimeZone.currentSystemDefault())} ab", "Expires ${if (expiry.estimated) "by " else ""}${expiryText(expiry.at, now, TimeZone.currentSystemDefault())}"),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        Text(
            tr("Erneuere Stickpump in AltStore mit „Refresh“, sonst startet die App danach nicht mehr. Lösche sie nicht, sonst sind deine Daten weg.", "Renew Stickpump in AltStore with “Refresh”, otherwise the app will no longer start. Do not delete it, or your data is gone."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val openLink = rememberOpenLink()
        Button(onClick = { openLink(ALTSTORE) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(tr("AltStore öffnen", "Open AltStore")) }
        OutlinedButton(onClick = store::markRenewed, modifier = Modifier.fillMaxWidth()) { Text(tr("Schon erneuert", "Already renewed")) }
    }
}

/** Abschnitt auf der Seite "Version und Patchnotes", immer sichtbar. */
@Composable
fun SigningSection(store: SigningStore) {
    val expiry by store.expiry.collectAsState()
    HorizontalDivider()
    Text(tr("Signierung", "Signing"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
    Text(validityText(expiry, Clock.System.now(), TimeZone.currentSystemDefault()))
    Text(
        tr("Die App merkt eine Erneuerung in AltStore eventuell nicht selbst. Dann hier „Schon erneuert“ antippen.", "The app may not notice a renewal in AltStore by itself. Then tap “Already renewed” here."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val openLink = rememberOpenLink()
    OutlinedButton(onClick = { openLink(ALTSTORE) }, modifier = Modifier.fillMaxWidth()) { Text(tr("AltStore öffnen", "Open AltStore")) }
    OutlinedButton(onClick = store::markRenewed, modifier = Modifier.fillMaxWidth()) { Text(tr("Schon erneuert", "Already renewed")) }
}

fun validityText(expiry: SigningExpiry, now: Instant, zone: TimeZone): String {
    val end = expiry.at.toLocalDateTime(zone)
    val left = when (val days = (expiry.at - now).inWholeDays) {
        0L -> tr("noch weniger als ein Tag", "less than a day left")
        1L -> tr("noch 1 Tag", "1 day left")
        else -> tr("noch $days Tage", "$days days left")
    }
    return tr("Gültig bis ${if (expiry.estimated) "spätestens " else ""}${end.date.format(LocalizedDate.weekdayLong)}, ${end.format(LocalizedDate.time)} Uhr ($left)", "Valid until ${if (expiry.estimated) "at the latest " else ""}${end.date.format(LocalizedDate.weekdayLong)}, ${end.format(LocalizedDate.time)} ($left)")
}
