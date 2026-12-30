package de.gymtracker.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class TrashKind { PROGRAM, SESSION }

/** Gelöschter Plan bzw. gelöschtes Training als JSON-Abbild; die Zeilen selbst sind weg. */
@Entity(tableName = "trash")
data class TrashEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: TrashKind,
    val title: String,
    val deletedAtMillis: Long,
    val payload: String,
)
