package de.gymtracker.core.backup

/** Wie deutlich die Web-App an eine Sicherung erinnert. */
enum class BackupNagLevel {
    NONE,

    /** Sicherung fällig, wie bisher. */
    DUE,

    /** Seit mindestens [BackupNag.URGENT_DAYS] Tagen nicht gesichert, oder nie trotz mehrerer Trainings. */
    URGENT,

    /** Der Browser darf die Daten selbst löschen. */
    UNPROTECTED,
}

/** Reine Regeln für die Erinnerung der Web-App (keine automatische Sicherung möglich, die Datei muss von Hand gespeichert werden). */
object BackupNag {
    const val URGENT_DAYS = 14L
    const val URGENT_MIN_WORKOUTS = 3
    const val SNOOZE_MS = 24L * 3_600_000

    private const val DAY_MS = 24L * 3_600_000

    /**
     * Stufe für Dashboard und Menü-Punkt. Ohne Training keine Erinnerung. Zurückgestellt ([snoozedUntilMs]) wird nur
     * die Stufe [BackupNagLevel.DUE] und [BackupNagLevel.UNPROTECTED], nie [BackupNagLevel.URGENT].
     */
    fun level(
        lastSuccessMs: Long?,
        nowMs: Long,
        interval: BackupInterval,
        workouts: Int,
        storageProtected: Boolean?,
        snoozedUntilMs: Long?,
    ): BackupNagLevel {
        if (workouts < 1 || !AutoBackupPlanner.isDue(lastSuccessMs, nowMs, interval)) return BackupNagLevel.NONE
        val urgent = if (lastSuccessMs == null) workouts >= URGENT_MIN_WORKOUTS else nowMs - lastSuccessMs >= URGENT_DAYS * DAY_MS
        val level = when {
            storageProtected == false -> BackupNagLevel.UNPROTECTED
            urgent -> BackupNagLevel.URGENT
            else -> BackupNagLevel.DUE
        }
        val snoozed = snoozedUntilMs != null && nowMs < snoozedUntilMs
        return if (snoozed && level != BackupNagLevel.URGENT) BackupNagLevel.NONE else level
    }

    /** Tage seit der letzten Sicherung, null wenn es noch keine gibt. */
    fun daysSince(lastSuccessMs: Long?, nowMs: Long): Long? = lastSuccessMs?.let { ((nowMs - it) / DAY_MS).coerceAtLeast(0) }

    /** Menü-Punkt: nur ab Stufe URGENT, damit er nicht wegen jeder fälligen Sicherung leuchtet. */
    fun showsDot(level: BackupNagLevel): Boolean = level == BackupNagLevel.URGENT || level == BackupNagLevel.UNPROTECTED
}
