package de.gymtracker.data.nutrition

import android.content.Context
import androidx.room.Room
import java.io.File

/** Liegt außerhalb der Google-Sicherung: Die hat ein Limit von 25 MB, das diese Datei fast allein füllen würde. */
fun FoodDatabase.Companion.open(context: Context): FoodDatabase =
    Room.databaseBuilder(context, FoodDatabase::class.java, File(context.noBackupFilesDir, "foods.db").path)
        .createFromAsset("foods.db")
        .fallbackToDestructiveMigration()
        .build()
