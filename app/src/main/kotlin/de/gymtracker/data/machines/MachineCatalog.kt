package de.gymtracker.data.machines

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.machines.Machine
import de.gymtracker.core.machines.MachineCatalogIndex
import de.gymtracker.core.machines.MachineType
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton

/** Roh-Eintrag aus `assets/machines.json` inklusive Übungsdaten fürs Seeding. */
data class MachineSeed(
    val machine: Machine,
    val primary: List<String>,
    val secondary: List<String>,
    val mechanic: String,
    val force: String,
    val instructions: List<String>,
    val images: List<String>,
)

@Singleton
class MachineCatalog @Inject constructor(@ApplicationContext private val context: Context) {
    val seeds: List<MachineSeed> by lazy {
        parse(context.assets.open(ASSET_FILE).bufferedReader().use { it.readText() })
    }
    val index: MachineCatalogIndex by lazy { MachineCatalogIndex(seeds.map { it.machine }) }

    companion object {
        const val ASSET_FILE = "machines.json"

        fun parse(json: String): List<MachineSeed> {
            val arr = JSONArray(json)
            return List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                fun strings(key: String): List<String> {
                    val a = o.optJSONArray(key) ?: return emptyList()
                    return List(a.length()) { a.getString(it) }
                }
                MachineSeed(
                    machine = Machine(
                        id = o.getString("id"),
                        brand = o.getString("brand"),
                        line = o.getString("line"),
                        type = MachineType.valueOf(o.getString("type")),
                        model = o.optString("model").takeIf { it.isNotEmpty() && it != "null" },
                        name = o.getString("name"),
                        demoRef = o.getString("demoRef"),
                    ),
                    primary = strings("primary"),
                    secondary = strings("secondary"),
                    mechanic = o.getString("mechanic"),
                    force = o.getString("force"),
                    instructions = strings("instructions"),
                    images = strings("images"),
                )
            }
        }
    }
}
