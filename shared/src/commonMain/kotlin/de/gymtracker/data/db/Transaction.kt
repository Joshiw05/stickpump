package de.gymtracker.data.db

import androidx.room.RoomDatabase

/** Führt [block] in einer Schreibtransaktion aus. Ein Fehler macht alles rückgängig, verschachtelte Aufrufe gehören zur äußeren Transaktion. */
expect suspend fun <R> RoomDatabase.withTransaction(block: suspend () -> R): R
