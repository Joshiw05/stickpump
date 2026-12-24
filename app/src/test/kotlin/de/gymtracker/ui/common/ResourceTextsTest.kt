package de.gymtracker.ui.common

import de.gymtracker.core.i18n.AppLanguage
import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.shared.resources.Res
import de.gymtracker.shared.resources.nav_more
import de.gymtracker.shared.resources.training_started_at
import de.gymtracker.shared.resources.workout_finish
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Die Texte aus strings.xml folgen der gewählten App-Sprache, nicht der Sprache des Geräts. Das Gerät läuft hier auf Deutsch
 * (robolectric.properties), die App wird umgestellt, und umgekehrt. Dazu: Jeder Eintrag hat beide Sprachen, die Tabelle
 * `ResourceTexts` stimmt mit den XML-Dateien überein (sonst `python3 scripts/gen_resource_texts.py` ausführen).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "de")
class ResourceTextsTest {
    @After fun reset() {
        AppLocale.language = AppLanguage.DE
        Locale.setDefault(Locale.GERMAN)
    }

    @Test fun englishAppOnGermanDeviceShowsEnglishResources() {
        Locale.setDefault(Locale.GERMAN)
        AppLocale.language = AppLanguage.EN
        assertEquals("More", stringResource(Res.string.nav_more))
        assertEquals("Finish", stringResource(Res.string.workout_finish))
        assertEquals("Started at 07:30", stringResource(Res.string.training_started_at, "07:30"))
    }

    @Test fun germanAppOnEnglishDeviceShowsGermanResources() {
        Locale.setDefault(Locale.ENGLISH)
        AppLocale.language = AppLanguage.DE
        assertEquals("Mehr", stringResource(Res.string.nav_more))
        assertEquals("Beenden", stringResource(Res.string.workout_finish))
        assertEquals("Gestartet um 07:30", stringResource(Res.string.training_started_at, "07:30"))
    }

    private fun strings(path: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).associate { nodes.item(it).attributes.getNamedItem("name").nodeValue to nodes.item(it).textContent }
    }

    private val shared = "../shared/src/commonMain/composeResources"

    @Test fun sharedTextsExistInBothLanguagesAndMatchTheTable() {
        val de = strings("$shared/values/strings.xml")
        val en = strings("$shared/values-en/strings.xml")
        assertEquals(de.keys, en.keys, "Einträge nur in einer Sprache")
        assertEquals(de.keys, ResourceTexts.table.keys, "ResourceTexts ist veraltet: python3 scripts/gen_resource_texts.py")
        val placeholder = Regex("""%\d+\$[sd]""")
        de.keys.forEach { k ->
            assertEquals(de[k], ResourceTexts.table.getValue(k).first, "$k (de)")
            assertEquals(en[k], ResourceTexts.table.getValue(k).second, "$k (en)")
            assertEquals(placeholder.findAll(de.getValue(k)).map { it.value }.sorted().toList(), placeholder.findAll(en.getValue(k)).map { it.value }.sorted().toList(), "Platzhalter in $k")
            assertTrue(en.getValue(k).isNotBlank(), k)
        }
    }

    @Test fun androidAndWatchTextsExistInBothLanguages() {
        listOf("src/main/res", "../wear/src/main/res").forEach { res ->
            val de = strings("$res/values/strings.xml")
            val en = strings("$res/values-en/strings.xml")
            assertEquals(de.keys, en.keys, res)
        }
    }
}
