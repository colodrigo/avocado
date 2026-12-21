package com.nutrigym.ui

import com.nutrigym.training.tr

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Store
import com.nutrigym.training.Muscle
import com.nutrigym.training.short
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The chart of the muscles: an own drawing made of lines (assets/body/lamina.txt), front and back. Units: 900 x 950, with
 * the axis of each figure at [FRONT] and [BACK].
 */
private object Lamina {
    const val W = 900f; const val H = 950f; const val TOP = 40f; const val FRONT = 230f; const val BACK = 670f
    private val SKIN = Color(0xFFA3A3AB); private val REST = Color(0xFF5C5C65); private val SOFT = Color(0xFFA84A3E); private val RED = Color(0xFFEC2C1E)
    private val LINE = Color(0xFF0B0B0D); private val CLOTH = Color(0xFF3A3A41)

    private class Part(val view: Char, val name: String, val muscle: Muscle?, val path: Path, val fibres: Path?, val ends: List<Offset>, val width: Float)
    private var parts: List<Part> = emptyList()

    /** A closed soft line through the points. */
    private fun curve(p: List<Offset>, k: Float): Path = Path().apply {
        val n = p.size
        moveTo(p[0].x, p[0].y)
        for (i in 0 until n) { val a = p[(i + n - 1) % n]; val b = p[i]; val c = p[(i + 1) % n]; val d = p[(i + 2) % n]
            cubicTo(b.x + (c.x - a.x) * k, b.y + (c.y - a.y) * k, c.x - (d.x - b.x) * k, c.y - (d.y - b.y) * k, c.x, c.y) }
        close()
    }
    private fun whole(p: List<Offset>) = p + p.reversed().filter { it.x != 0f }.map { Offset(-it.x, it.y) }

    private fun fan(p: List<Offset>, f: Offset): Path {
        val m = Offset(p.map { it.x }.average().toFloat(), p.map { it.y }.average().toFloat()) - f
        val mid = atan2(m.y, m.x); val step = 5 / hypot(m.x, m.y); val n = minOf(90, ceil(3.1f / step).toInt()); val far = p.maxOf { (it - f).getDistance() }
        return Path().apply { for (i in -n..n) { moveTo(f.x, f.y); lineTo(f.x + cos(mid + i * step) * far, f.y + sin(mid + i * step) * far) } }
    }

    private fun load(c: Context) {
        if (parts.isNotEmpty()) return
        parts = c.assets.open("body/lamina.txt").use { it.readBytes().toString(Charsets.UTF_8) }.lines().filter { it.isNotBlank() && it[0] != '#' }.map { l ->
            val (view, name, focus, points) = l.split('|')
            val p = points.trim().split(' ').map { x -> x.split(',').let { Offset(it[0].toFloat(), it[1].toFloat()) } }
            val muscle = Muscle.entries.firstOrNull { it.name == name }
            val f = focus.split(',').mapNotNull { it.toFloatOrNull() }
            Part(view[0], name, muscle, if (name == "finger") Path() else if (name == "skin" || name == "brief") curve(whole(p), .15f) else curve(p, .16f), if (f.size == 2) fan(p, Offset(f[0], f[1])) else null, p, f.firstOrNull() ?: 0f)
        }
    }

    private fun tint(t: Float) = if (t <= 0) REST else if (t < .5f) lerp(REST, SOFT, .35f + t * 1.3f) else lerp(SOFT, RED, (t - .5f) * 2)
    private val HEAD by lazy { listOf(0 to 55, 28 to 62, 45 to 88, 48 to 120, 42 to 152, 27 to 178, 0 to 190, -27 to 178, -42 to 152, -48 to 120, -45 to 88, -28 to 62).map { (x, y) -> Offset(x.toFloat(), y.toFloat()) }.let { curve(it, .17f) } }

    private fun DrawScope.figure(view: Char, at: Float, share: (Muscle) -> Float) {
        fun both(f: DrawScope.() -> Unit) { for (s in floatArrayOf(1f, -1f)) withTransform({ translate(at, -TOP); scale(s, 1f, Offset.Zero) }) { f() } }
        fun centre(f: DrawScope.() -> Unit) = withTransform({ translate(at, -TOP) }) { f() }
        val body = parts.first { it.name == "skin" }.path; val hand = parts.first { it.name == "hand" }.path; val foot = parts.first { it.view == view && it.name == "foot" }.path
        val fingers = parts.filter { it.name == "finger" }
        fun DrawScope.finger(p: Part, c: Color, more: Float) = drawLine(c, p.ends[0], p.ends[1], p.width + more, StrokeCap.Round)
        // First all the edges and then all the fillings: no lines at the wrists and the ankles.
        both { for (f in fingers) finger(f, LINE, 3.5f); drawPath(hand, LINE, style = Stroke(4f)); drawPath(foot, LINE, style = Stroke(4f)) }
        centre { drawPath(body, LINE, style = Stroke(4f)) }
        both { for (f in fingers) { finger(f, LINE, 2f); finger(f, SKIN, 0f) }; drawPath(hand, SKIN); drawPath(foot, SKIN) }
        centre { drawPath(body, SKIN) }
        for (p in parts) if (p.view == view && p.name != "foot") {
            if (p.name == "brief") centre { drawPath(p.path, CLOTH); drawPath(p.path, LINE, style = Stroke(2f)) }
            else both { drawPath(p.path, tint(p.muscle?.let(share) ?: 0f)); p.fibres?.let { clipPath(p.path) { drawPath(it, Color(0x42000000), style = Stroke(1f)) } }; drawPath(p.path, LINE, style = Stroke(2f)) }
        }
        both { drawOval(SKIN, Offset(40f, 114f), Size(14f, 28f)); drawOval(LINE, Offset(40f, 114f), Size(14f, 28f), style = Stroke(2f)) }
        centre { drawPath(HEAD, SKIN); drawPath(HEAD, LINE, style = Stroke(2f)) }
    }

    /** Painted once for each change: going up and down the screen only moves a picture. */
    fun picture(c: Context, w: Int, share: (Muscle) -> Float): ImageBitmap {
        load(c)
        val h = (w * H / W).toInt(); val b = ImageBitmap(w, h)
        CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, Canvas(b), Size(w.toFloat(), h.toFloat())) {
            withTransform({ scale(w / W, w / W, Offset.Zero) }) { figure('f', FRONT, share); figure('e', BACK, share) }
        }
        return b
    }

    /** [at]: the number; [to]: the muscle. Both from the axis of the figure. */
    class Label(val front: Boolean, val muscle: Muscle, val at: Offset, val to: Offset)
    private fun l(front: Boolean, m: Muscle, a: Int, b: Int, c: Int, d: Int) = Label(front, m, Offset(a.toFloat(), b.toFloat()), Offset(c.toFloat(), d.toFloat()))
    val LABELS = listOf(
        l(true, Muscle.SHOULDERS, -200, 175, -118, 258), l(true, Muscle.CHEST, -200, 230, -60, 275), l(true, Muscle.BICEPS, -200, 340, -128, 340), l(true, Muscle.FOREARMS, -205, 395, -164, 430), l(true, Muscle.QUADS, -185, 650, -75, 620), l(true, Muscle.ABS, 205, 340, 62, 400), l(true, Muscle.ADDUCTORS, 185, 640, 36, 590),
        l(false, Muscle.TRAPS, 200, 175, 55, 232), l(false, Muscle.UPPER_BACK, 200, 230, 80, 278), l(false, Muscle.LATS, 200, 285, 74, 350), l(false, Muscle.TRICEPS, 200, 340, 142, 340), l(false, Muscle.GLUTES, 185, 640, 66, 550), l(false, Muscle.HAMS, 185, 700, 78, 660), l(false, Muscle.CALVES, 185, 770, 82, 785), l(false, Muscle.LOWER_BACK, -205, 395, -24, 425), l(false, Muscle.ABDUCTORS, -185, 640, -74, 476),
    )
}

/** The body from the front and from behind: the more work, the redder. [names]: with numbers and the list of muscles below. */
@Composable
fun BodyMap(sets: Map<Muscle, Double>, modifier: Modifier = Modifier, names: Boolean = false, onPick: ((Muscle) -> Unit)? = null) {
    val c = LocalContext.current
    // The numbers and their lines only when the user turns them on: without them the picture is cleaner.
    val numbers = names && Store.settings.muscleNumbers
    val top = sets.filterKeys { it.upper != null }.values.maxOrNull()?.takeIf { it > 0 } ?: if (names) 1.0 else return
    val said = remember(sets) { sets.entries.filter { it.value > 0 && it.key.upper != null }.sortedByDescending { it.value }.take(5).joinToString { it.key.es.lowercase() } }
    val measurer = rememberTextMeasurer()
    val style = TextStyle(color = C.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    val fig = remember(Store.settings.profile?.sex) { Chart.figure(c, if (Store.settings.profile?.sex == com.nutrigym.training.Sex.WOMAN) "f" else "m") }
    // Numbered from top to bottom on each side, the front first: the list below follows the same order.
    val order = remember(fig) { if (fig == null) Lamina.LABELS.indices.toList() else Lamina.LABELS.indices.sortedWith(compareBy({ !Lamina.LABELS[it].front }, { fig.centres[Lamina.LABELS[it].front to Lamina.LABELS[it].muscle]?.y ?: 1e9f })) }
    val number = remember(order) { IntArray(order.size).also { a -> order.forEachIndexed { i, n -> a[n] = i + 1 } } }
    Column(modifier) {
        if (fig != null) Box(Modifier.fillMaxWidth().aspectRatio(fig.w.toFloat() / fig.h).clip(RoundedCornerShape(12.dp)).semantics { contentDescription = tr("Cuerpo con los músculos trabajados en rojo: {0}", said) }.drawWithCache {
            val b = Chart.picture(fig, size.width.toInt().coerceAtLeast(1)) { ((sets[it] ?: 0.0) / top).toFloat() }
            val k = size.width / fig.w
            // Each number at the edge of its side, at the height of its muscle, never on top of another.
            val r = 9.5.dp.toPx()
            val marks = Lamina.LABELS.mapIndexedNotNull { n, l -> fig.centres[l.front to l.muscle]?.let { n to (it * k) } }.groupBy { Lamina.LABELS[it.first].front }.flatMap { (front, l) ->
                var last = -1e9f
                l.sortedBy { it.second.y }.map { (n, to) -> val y = maxOf(to.y, last + 2 * r + 4.dp.toPx()); last = y; Triple(n, Offset(if (front) r + 2.dp.toPx() else size.width - r - 2.dp.toPx(), y), to) }
            }
            val texts = if (numbers) Lamina.LABELS.indices.map { measurer.measure("${number[it]}", style) } else emptyList()
            onDrawBehind {
                drawImage(b)
                if (numbers) for ((n, p, q) in marks) {
                    drawLine(Color.Black, p, q, 3.dp.toPx(), StrokeCap.Round); drawLine(C.text, p, q, 1.dp.toPx(), StrokeCap.Round); drawCircle(C.text, 2.dp.toPx(), q)
                    drawCircle(C.high, r, p); drawCircle(C.faint, r, p, style = Stroke(1.dp.toPx()))
                    drawText(texts[n], topLeft = Offset(p.x - texts[n].size.width / 2f, p.y - texts[n].size.height / 2f))
                }
            }
        })
        else Box(Modifier.fillMaxWidth().aspectRatio(Lamina.W / Lamina.H).semantics { contentDescription = tr("Cuerpo con los músculos trabajados en rojo: {0}", said) }.drawWithCache {
            val b = Lamina.picture(c, size.width.toInt().coerceAtLeast(1)) { ((sets[it] ?: 0.0) / top).toFloat() }
            val k = size.width / Lamina.W
            val texts = if (numbers) Lamina.LABELS.indices.map { measurer.measure("${it + 1}", style) } else emptyList()
            onDrawBehind {
                drawImage(b)
                if (numbers) Lamina.LABELS.forEachIndexed { n, l ->
                    val o = Offset(if (l.front) Lamina.FRONT else Lamina.BACK, -Lamina.TOP); val p = (l.at + o) * k; val q = (l.to + o) * k; val r = 9.5.dp.toPx()
                    drawLine(Color.Black, p, q, 3.dp.toPx(), StrokeCap.Round); drawLine(C.text, p, q, 1.dp.toPx(), StrokeCap.Round); drawCircle(C.text, 2.dp.toPx(), q)
                    drawCircle(C.high, r, p); drawCircle(C.faint, r, p, style = Stroke(1.dp.toPx()))
                    drawText(texts[n], topLeft = Offset(p.x - texts[n].size.width / 2f, p.y - texts[n].size.height / 2f))
                }
            }
        })
        if (names) {
            Gap(10.dp)
            Chip(tr("Números en el dibujo"), numbers, icon = I.info) { Store.change { it.copy(muscleNumbers = !numbers) } }
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (front in listOf(true, false)) Column(Modifier.weight(1f)) {
                    for (n in order) { val l = Lamina.LABELS[n]
                        if (l.front == front) Row(Modifier.fillMaxWidth().let { if (onPick != null) it.tap(tr("Ver {0}", l.muscle.es)) { onPick(l.muscle) } else it }.defaultMinSize(minHeight = 34.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (numbers) Box(Modifier.size(22.dp).clip(CircleShape).background(C.high).border(1.dp, C.faint, CircleShape), Alignment.Center) { Firm { T("${number[n]}", 11.5.sp, bold = true) } } else Box(Modifier.size(10.dp).clip(CircleShape).background(heat((sets[l.muscle] ?: 0.0) / top)))
                            T(l.muscle.es, 13.5.sp, modifier = Modifier.weight(1f).padding(start = if (numbers) 9.dp else 12.dp), lines = 1)
                            val v = sets[l.muscle] ?: 0.0
                            T(if (v > 0) short(v, 1) else "–", 13.5.sp, if (v > 0) C.dim else C.faint, tab = true)
                        }
                    }
                }
            }
        }
    }
}

/** The colour of a muscle in the list, as in the picture: grey with no work, deep red with the most. */
private fun heat(x: Double): Color = if (x <= 0) Color(0xFF3A3A3E) else lerp(Color(0xFF6E2A28), Color(0xFFE8463C), x.toFloat().coerceIn(0f, 1f))
