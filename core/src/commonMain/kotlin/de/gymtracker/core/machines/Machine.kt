package de.gymtracker.core.machines

import de.gymtracker.core.i18n.tr

/** Ein Trainingsgerät aus dem Gerätekatalog (Hersteller, Linie, optional Modellnummer). */
data class Machine(
    val id: String,
    val brand: String,
    val line: String,
    val type: MachineType,
    val model: String?,
    val name: String,
    val demoRef: String,
) {
    /** `externalId` der zugehörigen Übung in der Übungsdatenbank. */
    val externalId: String get() = EXTERNAL_PREFIX + id

    /** Anzeigename der Übung, z. B. "Hoist · Chest Press (RS-2301)". */
    val exerciseName: String get() = de.gymtracker.core.seed.SeedNames.machineName(brand, name, model)

    companion object {
        const val EXTERNAL_PREFIX = "machine:"
    }
}

enum class MachineType(val label: String) {
    STACK(tr("Gewichtsstapel", "Weight stack")),
    PLATE(tr("Plate-Loaded", "Plate-loaded")),
}

/** Filter über den Gerätekatalog (rein, ohne Android). */
class MachineCatalogIndex(val machines: List<Machine>) {
    private val byExternalId = machines.associateBy { it.externalId }

    val brands: List<String> = machines.map { it.brand }.distinct()

    fun lines(brand: String?): List<String> =
        machines.filter { brand == null || it.brand == brand }.map { it.line }.distinct()

    fun forExternalId(externalId: String?): Machine? = externalId?.let { byExternalId[de.gymtracker.core.catalog.VariantId.source(it)] }

    /** Passt die Übung (per `externalId`) zu Hersteller/Linie? Ohne Filter passt alles. */
    fun matches(externalId: String?, brand: String?, line: String?): Boolean {
        if (brand == null && line == null) return true
        val m = forExternalId(externalId) ?: return false
        return (brand == null || m.brand == brand) && (line == null || m.line == line)
    }
}
