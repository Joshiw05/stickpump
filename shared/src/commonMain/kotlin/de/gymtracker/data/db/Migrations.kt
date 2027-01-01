package de.gymtracker.data.db

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** 1 -> 2: Tabelle `body_metric` für Gewicht und Körperfett (Health Connect / manuell). */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `body_metric` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`timestampMs` INTEGER NOT NULL, `weightKg` REAL, `bodyFatPercent` REAL, " +
                "`source` TEXT NOT NULL, `externalId` TEXT)",
        )
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_body_metric_externalId` ON `body_metric` (`externalId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_body_metric_timestampMs` ON `body_metric` (`timestampMs`)")
    }
}

/** 2 -> 3: englischer Originalname je Übung; die Namen selbst werden beim nächsten Seed-Lauf eingedeutscht. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `exercise` ADD COLUMN `nameEn` TEXT NOT NULL DEFAULT ''")
    }
}

/** 3 -> 4: Hantelbank ist jetzt eigenes Gym-Equipment; bestehende Gyms haben sie (wie bisher stillschweigend angenommen). */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "UPDATE `gym_profile` SET `equipment` = CASE WHEN `equipment` = '' THEN 'BENCH' " +
                "ELSE `equipment` || char(31) || 'BENCH' END WHERE instr(`equipment`, 'BENCH') = 0",
        )
    }
}

/** 4 -> 5: optionale Spindnummer je Training. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `workout_session` ADD COLUMN `lockerNumber` TEXT")
    }
}

/** 5 -> 6: Ernährung (Tagebuch, eigene Lebensmittel, Tagesziele). */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(connection: SQLiteConnection) {
        val nutrients = "`kcal` REAL NOT NULL, `proteinG` REAL NOT NULL, `carbsG` REAL NOT NULL, `fatG` REAL NOT NULL"
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `food_entry` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `day` INTEGER NOT NULL, " +
                "`meal` TEXT NOT NULL, `name` TEXT NOT NULL, `amountG` REAL NOT NULL, `foodId` INTEGER, `customFoodId` INTEGER, $nutrients)",
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_food_entry_day` ON `food_entry` (`day`)")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `custom_food` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`portionG` REAL, `barcode` TEXT, $nutrients)",
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_custom_food_barcode` ON `custom_food` (`barcode`)")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `calorie_target` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `day` INTEGER NOT NULL, " +
                "`goal` TEXT NOT NULL, `goalSinceDay` INTEGER NOT NULL, `kcal` INTEGER NOT NULL, `proteinG` INTEGER NOT NULL, " +
                "`carbsG` INTEGER NOT NULL, `fatG` INTEGER NOT NULL, `maintenanceKcal` INTEGER NOT NULL, `source` TEXT NOT NULL)",
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_calorie_target_day` ON `calorie_target` (`day`)")
    }
}

/** 6 -> 7: Puls und Kalorien je Training (von der Uhr). */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `session_vitals` (`sessionId` INTEGER NOT NULL, `stepSeconds` INTEGER NOT NULL, " +
                "`bpm` TEXT NOT NULL, `kcal` REAL, PRIMARY KEY(`sessionId`), " +
                "FOREIGN KEY(`sessionId`) REFERENCES `workout_session`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
    }
}

/** 7 -> 8: Körperzusammensetzung von der Waage (Magermasse, Knochenmasse, Körperwasser, Grundumsatz). */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(connection: SQLiteConnection) {
        for (column in listOf("leanMassKg", "boneMassKg", "bodyWaterKg", "bmrKcal")) {
            connection.execSQL("ALTER TABLE `body_metric` ADD COLUMN `$column` REAL")
        }
    }
}

/** 8 -> 9: eigene Lebensmittel mit Hersteller und Teilen-Status. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `custom_food` ADD COLUMN `brand` TEXT")
        connection.execSQL("ALTER TABLE `custom_food` ADD COLUMN `shareStatus` TEXT")
        connection.execSQL("ALTER TABLE `custom_food` ADD COLUMN `sharedDay` INTEGER")
    }
}

/** 9 -> 10: Vorlagen für Mahlzeiten. */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("CREATE TABLE IF NOT EXISTS `meal_template` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `meal_template_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `templateId` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, `amountG` REAL NOT NULL, `kcal` REAL NOT NULL, `proteinG` REAL NOT NULL, `carbsG` REAL NOT NULL, " +
                "`fatG` REAL NOT NULL, `foodId` INTEGER, `customFoodId` INTEGER, " +
                "FOREIGN KEY(`templateId`) REFERENCES `meal_template`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_meal_template_item_templateId` ON `meal_template_item` (`templateId`)")
    }
}

/** 10 -> 11: Papierkorb. */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("CREATE TABLE IF NOT EXISTS `trash` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `deletedAtMillis` INTEGER NOT NULL, `payload` TEXT NOT NULL)")
    }
}

/** 11 -> 12: Steigung und Kalorien am Cardio-Log, Zieldauer für Cardio im Plan. */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `cardio_log` ADD COLUMN `inclinePercent` REAL")
        connection.execSQL("ALTER TABLE `cardio_log` ADD COLUMN `kcal` INTEGER")
        connection.execSQL("ALTER TABLE `planned_exercise` ADD COLUMN `cardioMinutes` INTEGER")
    }
}

/** 12 -> 13: vorhandene Geräte je Gym. */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `gym_profile` ADD COLUMN `machines` TEXT")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13)
