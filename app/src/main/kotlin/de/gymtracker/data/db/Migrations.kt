package de.gymtracker.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** 1 -> 2: Tabelle `body_metric` für Gewicht und Körperfett (Health Connect / manuell). */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `body_metric` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`timestampMs` INTEGER NOT NULL, `weightKg` REAL, `bodyFatPercent` REAL, " +
                "`source` TEXT NOT NULL, `externalId` TEXT)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_body_metric_externalId` ON `body_metric` (`externalId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_metric_timestampMs` ON `body_metric` (`timestampMs`)")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2)
