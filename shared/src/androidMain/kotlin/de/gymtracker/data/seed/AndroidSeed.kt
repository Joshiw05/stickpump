package de.gymtracker.data.seed

import android.content.Context
import de.gymtracker.data.assetSource
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.machines.MachineCatalog

fun ExerciseSeeder(context: Context, db: GymDatabase, machines: MachineCatalog) =
    ExerciseSeeder(context.assetSource(), context.keyValueStore(ExerciseSeeder.PREFS), db, machines)
