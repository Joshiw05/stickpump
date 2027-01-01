package de.gymtracker.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.roll.Odometer
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Zuletzt gezeigte Werte dieser Sitzung: Kommt ein Bildschirm zurück, rollt die Zahl von dort weiter. */
private val lastShown = mutableMapOf<String, String>()

/**
 * Text mit einer Zahl darin, deren Ziffern bei einer Änderung wie ein Kilometerzähler zum neuen Wert rollen: beim Erhöhen
 * nach oben, beim Verringern nach unten. Beim ersten Zeigen steht die Zahl sofort. [memory] merkt den Wert über den
 * Bildschirm hinaus und muss in der App eindeutig sein. Screenreader lesen nur [text], also immer den Endwert.
 * Einzeilig, ohne Umbruch und ohne Auslassungspunkte.
 */
@Composable
fun RollingNumber(text: String, memory: String?, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    // tnum: gleich breite Ziffern. Die Spalten richten sich trotzdem nach der breitesten, falls die Schrift das nicht kann.
    val glyphs = remember(measurer, style) { Glyphs(measurer, style.copy(fontFeatureSettings = "tnum")) }
    val target = remember(glyphs, text) { glyphs.line(text) }
    var roll by remember(glyphs) { mutableStateOf(Roll(glyphs.line(memory?.let(lastShown::get) ?: text))) }
    LaunchedEffect(target) {
        if (roll.target.text != text) roll = roll.to(target)
        // Ein Platzhalter wie "–" ist kein Wert, von dem aus etwas rollen könnte.
        if (memory != null && target.odometer != null) lastShown[memory] = text
        // Linear: Den weichen Verlauf bekommt jede Ziffer für sich in [Roll.at], weil sie versetzt beginnen.
        roll.progress.animateTo(1f, if (StickMotion.reduced) snap() else tween(roll.durationMs, easing = LinearEasing))
    }
    val ink = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } }
    val blurred = rememberGraphicsLayer()
    Layout(
        modifier.semantics { this.text = AnnotatedString(text) }.drawBehind {
            val now = roll
            val done = now.progress.value == 1f
            clipRect(left = -OVERHANG, right = size.width + OVERHANG) {
                now.items.forEach { if (done || !it.rolls) draw(it, now, glyphs, ink) }
                if (!done && now.items.any { it.rolls }) {
                    val pad = ceil(glyphs.digitWidth).toInt()
                    blurred.record(size = IntSize(ceil(maxOf(now.width, size.width)).toInt() + 2 * pad, glyphs.height)) {
                        translate(left = pad.toFloat()) { now.items.forEach { if (it.rolls) draw(it, now, glyphs, ink) } }
                    }
                    blurred.topLeft = IntOffset(-pad, 0)
                    blurred.renderEffect = BlurEffect(0f, MAX_BLUR.toPx() * (1f - now.at(0)))
                    drawLayer(blurred)
                }
            }
        },
    ) { _, constraints ->
        val width = constraints.constrainWidth(ceil(target.width).roundToInt())
        layout(width, constraints.constrainHeight(glyphs.height), mapOf(FirstBaseline to glyphs.baseline, LastBaseline to glyphs.baseline)) {}
    }
}

private val MAX_BLUR = 2.dp
private const val OVERHANG = 10_000f

private fun DrawScope.draw(item: Item, roll: Roll, glyphs: Glyphs, color: Color) {
    val t = roll.at(0)
    val alpha = lerp(item.alphaFrom, item.alphaTo, t)
    if (alpha <= 0f) return
    val x = lerp(item.xFrom, item.xTo, t)
    val ink = color.copy(alpha = color.alpha * alpha)
    if (item.text != null) return drawText(glyphs.of(item.text), ink, Offset(x, 0f))
    val position = lerp(item.from, item.to, roll.at(item.delayMs))
    val upper = floor(position)
    for (n in 0..1) {
        val y = (upper + n - position) * glyphs.height
        if (y >= glyphs.height) continue
        val glyph = glyphs.of((upper.toInt() + n).mod(10).toString())
        drawText(glyph, ink, Offset(x + (glyphs.digitWidth - glyph.size.width) / 2, y))
    }
}

private class Glyphs(private val measurer: TextMeasurer, private val style: TextStyle) {
    private val cache = mutableMapOf<String, TextLayoutResult>()
    fun of(text: String) = cache.getOrPut(text) { measurer.measure(text, style, softWrap = false, maxLines = 1) }
    val digitWidth = (0..9).maxOf { of("$it").size.width }.toFloat()
    val height = of("0").size.height
    val baseline = of("0").firstBaseline.roundToInt()

    fun line(text: String): Line {
        val odometer = Odometer.parse(text, if (AppLocale.isEnglish) '.' else ',')
        var x = 0f
        val parts = mutableListOf<Part>()
        fun add(key: String, text: String?, digit: Int = 0) {
            if (text == "") return
            parts += Part(key, text, digit, x)
            x += if (text == null) digitWidth else of(text).size.width.toFloat()
        }
        add("prefix", odometer?.prefix ?: text)
        odometer?.cells?.forEach { c -> c.digit?.let { add("${c.place}", null, it) } ?: add("${c.place}${c.char}", "${c.char}") }
        add("suffix", odometer?.suffix ?: "")
        return Line(text, odometer, parts, x)
    }
}

/** [text] null = Ziffernwalze. */
private class Part(val key: String, val text: String?, val digit: Int, val x: Float)

private class Line(val text: String, val odometer: Odometer?, val parts: List<Part>, val width: Float)

private class Item(
    val key: String, val text: String?,
    val xFrom: Float, val xTo: Float, val from: Float, val to: Float, val alphaFrom: Float = 1f, val alphaTo: Float = 1f,
) {
    val rolls get() = from != to

    /** Nur die Walze beginnt später. Platz und Deckkraft ändern sich bei allen gleichzeitig, sonst lägen Ziffern übereinander. */
    var delayMs = 0
}

/** Weg von einem Stand zum nächsten. Jeder Weg hat seinen eigenen Fortschritt, ein neuer beginnt beim aktuellen Bild des alten. */
private class Roll(val target: Line, val items: List<Item>, val width: Float, start: Float) {
    constructor(line: Line) : this(line, line.parts.map { Item(it.key, it.text, it.x, it.x, it.digit.toFloat(), it.digit.toFloat()) }, line.width, 1f)

    val progress = Animatable(start)

    init {
        items.filter { it.rolls }.sortedByDescending { it.xTo }.forEachIndexed { i, item -> item.delayMs = i * StickMotion.ROLL_STAGGER_MS }
    }
    val durationMs = StickMotion.ROLL_MS + (items.maxOfOrNull { it.delayMs } ?: 0)

    /** Fortschritt einer Ziffer, die [delayMs] später beginnt. */
    fun at(delayMs: Int): Float = StickMotion.EaseOut.transform(((progress.value * durationMs - delayMs) / StickMotion.ROLL_MS).coerceIn(0f, 1f))

    fun to(next: Line): Roll {
        // Ohne Zahl auf einer der beiden Seiten gibt es nichts zu rollen.
        if (next.odometer == null || target.odometer == null) return Roll(next)
        val t = at(0)
        val old = items.associateBy { it.key }
        val up = next.odometer.value >= target.odometer.value
        val step = if (up) 1f else -1f
        val unit = next.parts.first { it.key == "0" }
        val shift = unit.x - (old["0"]?.let { lerp(it.xFrom, it.xTo, t) } ?: unit.x)
        val coming = next.parts.map { p ->
            val o = old[p.key]
            val to = p.digit.toFloat()
            if (o == null) Item(p.key, p.text, p.x - shift, p.x, if (p.text == null) to - step else to, to, 0f, 1f)
            else {
                val from = lerp(o.from, o.to, at(o.delayMs))
                Item(p.key, p.text, lerp(o.xFrom, o.xTo, t), p.x, from, if (p.text == null) Odometer.turn(from, p.digit, up) else from, lerp(o.alphaFrom, o.alphaTo, t), 1f)
            }
        }
        val keys = next.parts.map { it.key }.toSet()
        val going = items.filter { it.key !in keys && it.key != "prefix" && it.key != "suffix" }.map { o ->
            val from = lerp(o.from, o.to, at(o.delayMs))
            val x = lerp(o.xFrom, o.xTo, t)
            Item(o.key, o.text, x, x + shift, from, if (o.text == null) from + step else from, lerp(o.alphaFrom, o.alphaTo, t), 0f)
        }
        return Roll(next, coming + going, maxOf(width, next.width), 0f)
    }
}
