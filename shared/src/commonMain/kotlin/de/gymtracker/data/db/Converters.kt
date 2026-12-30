package de.gymtracker.data.db

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import androidx.room.TypeConverter
import de.gymtracker.core.model.Equipment
import kotlin.time.Instant

/**
 * Room-Konverter. Enums speichert Room selbst als Namen.
 * Listen werden mit dem Unit-Separator (U+001F) getrennt, damit Kommas in Pfaden erlaubt sind.
 */
class Converters {
    @TypeConverter
    fun instantToLong(value: Instant?): Long? = value?.toEpochMilliseconds()

    @TypeConverter
    fun longToInstant(value: Long?): Instant? = value?.let(Instant::fromEpochMilliseconds)

    @TypeConverter
    fun stringListToString(value: List<String>): String = value.joinToString(SEP)

    @TypeConverter
    fun stringToStringList(value: String): List<String> =
        if (value.isEmpty()) emptyList() else value.split(SEP)

    @TypeConverter
    fun doubleListToString(value: List<Double>): String = value.joinToString(SEP)

    @TypeConverter
    fun stringToDoubleList(value: String): List<Double> =
        if (value.isEmpty()) emptyList() else value.split(SEP).map(String::toDouble)

    @TypeConverter
    fun equipmentSetToString(value: Set<Equipment>): String =
        value.map { it.name }.sorted().joinToString(SEP)

    @TypeConverter
    fun stringToEquipmentSet(value: String): Set<Equipment> =
        if (value.isEmpty()) emptySet()
        else value.split(SEP).mapNotNull { n -> Equipment.entries.firstOrNull { it.name == n } }.toSet()

    private companion object {
        const val SEP = "\u001F"
    }
}

/** Zeitpunkte im Papierkorb als Millisekunden, wie in der Datenbank. */
object InstantMillis : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("InstantMillis", PrimitiveKind.LONG)
    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeLong(value.toEpochMilliseconds())
    override fun deserialize(decoder: Decoder) = Instant.fromEpochMilliseconds(decoder.decodeLong())
}
