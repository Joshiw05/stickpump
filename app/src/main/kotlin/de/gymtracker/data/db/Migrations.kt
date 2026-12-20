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

/** 2 -> 3: englischer Originalname je Übung; die Namen selbst werden beim nächsten Seed-Lauf eingedeutscht. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `nameEn` TEXT NOT NULL DEFAULT ''")
    }
}

/** 3 -> 4: Hantelbank ist jetzt eigenes Gym-Equipment; bestehende Gyms haben sie (wie bisher stillschweigend angenommen). */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "UPDATE `gym_profile` SET `equipment` = CASE WHEN `equipment` = '' THEN 'BENCH' " +
                "ELSE `equipment` || char(31) || 'BENCH' END WHERE instr(`equipment`, 'BENCH') = 0",
        )
    }
}

/** 4 -> 5: optionale Spindnummer je Training. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `lockerNumber` TEXT")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
