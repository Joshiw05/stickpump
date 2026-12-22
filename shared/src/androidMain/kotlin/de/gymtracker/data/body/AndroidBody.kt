package de.gymtracker.data.body

import android.content.Context
import de.gymtracker.data.keyValueStore

fun BodyAnalysisStore(context: Context) = BodyAnalysisStore(context.keyValueStore(BodyAnalysisStore.PREFS))
