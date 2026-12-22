package de.gymtracker.data.db

import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
import java.io.File

/** Baut eine Datenbank im Stand einer älteren [version] aus dem exportierten Schema (für Migrations- und Backup-Tests). */
class OldSchema(private val version: Int) {
    private val schemaFile = File("../shared/schemas/de.gymtracker.data.db.GymDatabase/$version.json")

    val identityHash: String get() = JSONObject(schemaFile.readText()).getJSONObject("database").getString("identityHash")

    fun create(file: File, exerciseName: String? = null) {
        file.delete()
        val db = JSONObject(schemaFile.readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { d ->
            val entities = db.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                val table = e.getString("tableName")
                d.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                val idx = e.optJSONArray("indices")
                if (idx != null) for (j in 0 until idx.length()) {
                    d.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = db.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) d.execSQL(setup.getString(i))
            d.execSQL("UPDATE room_master_table SET identity_hash = '$identityHash' WHERE id = 42")
            if (exerciseName != null) {
                d.execSQL(
                    "INSERT INTO exercise (name, equipment, category, instructions, imagePaths, notes, isCustom, isArchived${if (version >= 3) ", nameEn" else ""}) " +
                        "VALUES ('$exerciseName', 'BARBELL', 'STRENGTH', '', '', '', 1, 0${if (version >= 3) ", ''" else ""})",
                )
            }
            // Gym mit Equipment im alten Format (ohne Hantelbank), für die Migration 3 -> 4
            d.execSQL("INSERT INTO gym_profile (name, equipment, isDefault, barWeightKg, ezBarWeightKg, platesKg, dumbbellMinKg, dumbbellMaxKg, dumbbellStepKg, cableStepKg) VALUES ('Alt', 'BARBELL' || char(31) || 'DUMBBELL', 1, 20, 10, '', 2, 40, 2, 5)")
            d.execSQL("PRAGMA user_version = $version")
        }
    }
}
