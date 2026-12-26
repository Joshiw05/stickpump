package de.gymtracker.core.backup

import de.gymtracker.core.i18n.tr
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.format.char


/** Wie oft die automatische Sicherung laufen soll. */
enum class BackupInterval(val label: String, val hours: Long) {
    DAILY(tr("Täglich", "Daily"), 24),
    WEEKLY(tr("Wöchentlich", "Weekly"), 168),
}

/**
 * Reine Regeln der automatischen Ordner-Sicherung: Dateinamen, Aufbewahrung und Fälligkeit.
 * Es werden nur Dateien mit dem Präfix [PREFIX] angefasst, andere Dateien im Ordner bleiben unberührt.
 */
object AutoBackupPlanner {
    const val PREFIX = "stickpump-auto-"

    /** Name vor der Umbenennung (bis 4.x): wird weiter erkannt, aufgeräumt und wiederhergestellt, aber nicht mehr neu geschrieben. */
    const val LEGACY_PREFIX = "gymtracker-auto-"
    const val EXTENSION = ".zip"
    const val DEFAULT_KEEP = 7
    val KEEP_RANGE = 1..30

    /** Toleranz, weil periodische Arbeit vom System nicht auf die Minute genau startet. */
    private const val DUE_TOLERANCE_MS = 15L * 60_000

    private val STAMP = LocalDateTime.Format {
        year(); monthNumber(); day(); char('-'); hour(); minute(); second()
    }
    private val NAME = Regex("^(?:" + Regex.escape(PREFIX) + "|" + Regex.escape(LEGACY_PREFIX) + ")(\\d{8}-\\d{6})" + Regex.escape(EXTENSION) + "$")

    /** Von Hand erstellte Sicherung („Stickpump-Sicherung-2026-12-26.zip“, auch „GymTracker-…“ und Zusätze wie „ (1)“). Nur zum Wiederherstellen, nie zum Aufräumen. */
    private val MANUAL = Regex("^(?:stickpump|gymtracker)-sicherung-(\\d{4})-(\\d{2})-(\\d{2}).*" + Regex.escape(EXTENSION) + "$", RegexOption.IGNORE_CASE)

    fun fileName(time: LocalDateTime): String = PREFIX + STAMP.format(time) + EXTENSION

    fun isAutoBackup(name: String): Boolean = NAME.matches(name)

    fun parseTimestamp(name: String): LocalDateTime? =
        NAME.find(name)?.groupValues?.get(1)?.let { runCatching { LocalDateTime.parse(it, STAMP) }.getOrNull() }

    /** Eigene Sicherungen, neueste zuerst (der Zeitstempel im Namen sortiert chronologisch). */
    fun newestFirst(names: List<String>): List<String> =
        names.filter(::isAutoBackup).sortedByDescending(::stampOf)

    private fun stampOf(name: String): String = NAME.find(name)?.groupValues?.get(1).orEmpty()

    fun isManualBackup(name: String): Boolean = MANUAL.matches(name)

    /** Automatische und von Hand erstellte Sicherungen, neueste zuerst (von Hand: Tag ohne Uhrzeit). Für die Wiederherstellung im Onboarding. */
    fun restorableNewestFirst(names: List<String>): List<String> =
        names.filter { isAutoBackup(it) || isManualBackup(it) }.sortedByDescending(::restoreKey)

    private fun restoreKey(name: String): String =
        NAME.find(name)?.groupValues?.get(1)
            ?: MANUAL.find(name)?.groupValues?.let { it[1] + it[2] + it[3] + "-000000" }.orEmpty()

    /** Namen, die nach dem Behalten der [keep] neuesten gelöscht werden. Fremde Dateien nie. */
    fun filesToDelete(names: List<String>, keep: Int): List<String> =
        newestFirst(names).drop(keep.coerceIn(KEEP_RANGE))

    fun isDue(lastSuccessMs: Long?, nowMs: Long, interval: BackupInterval): Boolean =
        lastSuccessMs == null || nowMs - lastSuccessMs >= interval.hours * 3_600_000 - DUE_TOLERANCE_MS
}

