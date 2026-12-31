package de.gymtracker.core.machines

import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

class MotionLibraryTest {

    private fun patternsInCatalog(): Set<String> {
        val f = File("../app/src/main/assets/machines.json")
        if (!f.exists()) return emptySet()
        return Regex("\"pattern\":\\s*\"([a-z_]+)\"").findAll(f.readText()).map { it.groupValues[1] }.toSet()
    }

    @Test fun everyCatalogPatternHasAMotion() {
        val patterns = patternsInCatalog()
        assertTrue(patterns.isNotEmpty(), "machines.json nicht gefunden oder ohne pattern")
        val missing = patterns - MotionLibrary.all.keys
        if (missing.isNotEmpty()) fail("Ohne Animation: $missing")
    }

    @Test fun sideLimbsKeepTheirLengthAndStayInCanvas() {
        // Jedes Muster auch in allen Varianten (einarmig/einbeinig, abwechselnd) prüfen.
        val variants = MotionLibrary.all.values.flatMap { s ->
            listOf(s) + LimbMode.entries.flatMap { m -> listOf(Limb.ARM, Limb.LEG).map { MotionResolver.withLimbMode(s, m, it) } }
        }
        for (spec in variants) {
            for (i in 0..10) {
                val t = i / 10f
                val p = MotionEngine.pose(spec, t)
                if (spec.view == MotionView.SIDE) {
                    fun len(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)
                    assertTrue(abs(len(p.shoulder, p.elbow) - MotionEngine.UPPER_ARM) < 0.05f, spec.id)
                    assertTrue(abs(len(p.hip, p.knee) - MotionEngine.THIGH) < 0.05f, spec.id)
                    assertTrue(abs(len(p.shoulder, p.farElbow) - MotionEngine.UPPER_ARM) < 0.05f, spec.id)
                    assertTrue(abs(len(p.hip, p.farKnee) - MotionEngine.THIGH) < 0.05f, spec.id)
                }
                for (item in MotionEngine.frame(spec, t)) {
                    val pts = when (item) {
                        is DrawItem.Seg -> listOf(item.x1 to item.y1, item.x2 to item.y2)
                        is DrawItem.Dot -> listOf(item.x to item.y)
                        is DrawItem.Oval -> listOf(item.cx to item.cy)
                    }
                    for ((x, y) in pts) {
                        assertTrue(x in -1f..101f && y in -1f..76f, "${spec.id} außerhalb: $x,$y bei t=$t")
                    }
                }
            }
        }
    }

    @Test fun progressIsPingPong() {
        assertTrue(MotionEngine.progress(0f) == 0f)
        assertTrue(abs(MotionEngine.progress(0.5f) - 1f) < 1e-4)
        assertTrue(MotionEngine.progress(0.04f) == 0f, "Haltephase am Start")
        assertTrue(MotionEngine.progress(0.26f) in 0.3f..0.7f, "Bewegung nach B")
        assertTrue(MotionEngine.progress(0.77f) in 0.3f..0.7f, "Rückweg")
        assertTrue(abs(MotionEngine.progress(1f)) < 1e-4)
    }

    /** Jede Übung aus free-exercise-db bekommt eine Animation; schreibt build/motion-mapping.txt zur Prüfung. */
    @Test fun everySeedExerciseResolves() {
        val f = File("../app/src/main/assets/exercises.json")
        val text = f.readText()
        val objs = Regex("\\{\"name\":\"(.*?)\",.*?\"equipment\":(null|\"(.*?)\"),.*?\"primaryMuscles\":\\[(.*?)\\].*?\"category\":\"(.*?)\"").findAll(text).toList()
        assertTrue(objs.size > 600, "nur ${objs.size} Übungen erkannt")
        val report = StringBuilder()
        val counts = HashMap<String, Int>()
        for (m in objs) {
            val name = m.groupValues[1]
            val seedEq = m.groupValues[3].ifEmpty { null }
            val prim = m.groupValues[4].split(',').map { it.trim('"', ' ') }.filter { it.isNotEmpty() }
            val cat = m.groupValues[5]
            val mapped = de.gymtracker.core.seed.SeedMapping.map(
                de.gymtracker.core.seed.SeedExercise(name, name, null, null, seedEq, cat, prim, emptyList(), emptyList(), emptyList()),
            )
            val spec = MotionResolver.resolve(mapped.name, mapped.equipment, mapped.category, mapped.primary)
            assertTrue(spec.id in MotionLibrary.all.keys)
            counts.merge(spec.id, 1, Int::plus)
            report.append(spec.id).append('\t').append(mapped.equipment).append('\t').append(name).append('\n')
        }
        File("build").mkdirs()
        File("build/motion-mapping.txt").writeText(counts.entries.sortedByDescending { it.value }.joinToString("\n") { "${it.key}: ${it.value}" } + "\n\n" + report)
    }

    private fun previewEquipment(id: String): de.gymtracker.core.model.Equipment = when {
        id.startsWith("cable_curl_lying") -> de.gymtracker.core.model.Equipment.CABLE
        listOf("curl", "lunge", "row_bench", "fly_bench", "step_up", "split", "lateral", "calf_seated_free", "row_incline", "pullover_bench")
            .any { it in id } -> de.gymtracker.core.model.Equipment.DUMBBELL
        else -> de.gymtracker.core.model.Equipment.BARBELL
    }

    /** Schreibt eine Kontaktbogen-Vorschau (A, Mitte, B je Muster) zur Sichtprüfung nach build/motion-preview.png. */
    @Test fun renderPreviewSheet() {
        // MOTION_ONLY=curl,curl@SINGLE,curl@ALTERNATING zeigt einzelne Muster bzw. Varianten.
        val only = System.getenv("MOTION_ONLY")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
        val entries = only?.map { it.substringBefore('@') to it.substringAfter('@', "").ifEmpty { null } }
            ?: MotionLibrary.all.keys.sorted().map { it to null }
        val specs = entries.mapNotNull { (id, mode) ->
            val base = MotionLibrary.all[id] ?: return@mapNotNull null
            val spec = MotionResolver.withProp(base, previewEquipment(id))
            if (mode == null) spec else MotionResolver.withLimbMode(spec, LimbMode.valueOf(mode)).let { it.copy(id = "${it.id}@$mode") }
        }
        renderSheet(specs, File("build/motion-preview.png"))
    }
}

/** Kontaktbogen: je Animation eine Zeile mit Anfang, Mitte und Ende. */
internal fun renderSheet(specs: List<MotionSpec>, file: File) {
    val s = 3
    val cw = (MotionEngine.WIDTH * s).toInt()
    val ch = (MotionEngine.HEIGHT * s).toInt() + 14
    val cols = 3
    val img = BufferedImage(cw * cols, ch * specs.size, BufferedImage.TYPE_INT_RGB)
    val g = img.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.color = Color(0x1E1E1E); g.fillRect(0, 0, img.width, img.height)
    specs.forEachIndexed { row, spec ->
        listOf(0f, 0.5f, 1f).forEachIndexed { col, t ->
            val ox = col * cw
            val oy = row * ch
            g.color = Color.GRAY
            g.drawString("${spec.id} t=$t", ox + 4, oy + 12)
            for (item in MotionEngine.frame(spec, t)) {
                g.color = when (item.role) {
                    DrawRole.SHADOW -> Color(0x2A2A2A)
                    DrawRole.FLOOR -> Color(0x555555)
                    DrawRole.MACHINE -> Color(0x6B6B6B)
                    DrawRole.MACHINE_MOVING -> Color(0x9A9A9A)
                    DrawRole.BODY_FAR -> Color(0x8C8C8C)
                    DrawRole.BODY -> Color(0xEDEDED)
                    DrawRole.BODY_FOCUS -> Color(0xFF8A65)
                }
                when (item) {
                    is DrawItem.Seg -> {
                        g.stroke = BasicStroke(item.width * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        g.draw(Line2D.Float(ox + item.x1 * s, oy + 14 + item.y1 * s, ox + item.x2 * s, oy + 14 + item.y2 * s))
                    }
                    is DrawItem.Dot -> g.fill(Ellipse2D.Float(ox + (item.x - item.r) * s, oy + 14 + (item.y - item.r) * s, item.r * 2 * s, item.r * 2 * s))
                    is DrawItem.Oval -> g.fill(Ellipse2D.Float(ox + (item.cx - item.rx) * s, oy + 14 + (item.cy - item.ry) * s, item.rx * 2 * s, item.ry * 2 * s))
                }
            }
        }
    }
    g.dispose()
    file.parentFile.mkdirs()
    ImageIO.write(img, "png", file)
}
