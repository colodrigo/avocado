package com.nutrigym.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.training.short
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

private val SMALL = TextStyle(color = C.faint, fontSize = 11.sp, fontFeatureSettings = "tnum")

/** 3, 4 or 5 round numbers that cover the data. */
internal fun ticks(min: Double, max: Double, zero: Boolean): List<Double> {
    if (max <= 0 && zero) return listOf(0.0, 1.0)
    // One single value goes in the middle, not stuck to an edge.
    if (!zero && max - min < 1e-9) { val room = (kotlin.math.abs(max) / 10).coerceAtLeast(1.0); return ticks((min - room).coerceAtLeast(if (min >= 0) 0.0 else -1e9), max + room, false) }
    val lo = if (zero) 0.0 else min
    val span = (max - lo).takeIf { it > 1e-9 } ?: (max / 5).coerceAtLeast(1.0)
    val raw = span / 3
    val p = 10.0.pow(floor(log10(raw)))
    val step = p * listOf(1.0, 2.0, 2.5, 5.0, 10.0).first { it * p >= raw * .999 }
    val a = floor(lo / step + 1e-9)
    val b = ceil(maxOf(max, lo + span) / step - 1e-9)
    return (a.toInt()..b.toInt()).map { it * step }
}

private class Plot(val left: Float, val top: Float, val right: Float, val bottom: Float, val lo: Double, val hi: Double) {
    fun y(v: Double) = bottom - ((v - lo) / (hi - lo)).toFloat() * (bottom - top)
}

private fun DrawScope.frame(m: TextMeasurer, t: List<Double>, format: (Double) -> String): Plot {
    val texts = t.map { m.measure(format(it), SMALL) }
    val w = texts.maxOf { it.size.width } + 8.dp.toPx()
    val p = Plot(0f, 8.dp.toPx(), size.width - w, size.height - 20.dp.toPx(), t.first(), t.last())
    t.forEachIndexed { i, v ->
        val y = p.y(v)
        drawLine(C.line, Offset(0f, y), Offset(p.right, y), 1f)
        drawText(texts[i], topLeft = Offset(size.width - texts[i].size.width, y - texts[i].size.height / 2))
    }
    return p
}

/** Follows the finger along the chart without taking the vertical scroll away. */
private fun Modifier.choose(count: Int, right: () -> Float, centre: Boolean, onPick: (Int) -> Unit): Modifier {
    fun at(x: Float): Int = if (count == 0) -1 else if (centre) (x / right() * count).toInt().coerceIn(0, count - 1) else (x / right() * (count - 1) + .5f).toInt().coerceIn(0, count - 1)
    return pointerInput(count) { awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); onPick(at(d.position.x)) } }
        .pointerInput(count) { detectHorizontalDragGestures { c, _ -> onPick(at(c.position.x)) } }
}

/**
 * One bar for each period. The one chosen is in colour and its value is written above; the rest stay quiet.
 * [goal]: a dashed line. [names]: what is said of each bar; [marks]: what is written below (null: nothing).
 */
@Composable
fun Bars(values: List<Double>, names: List<String>, marks: List<String?>, height: Dp = 170.dp, goal: Double? = null, value: (Double) -> String, axis: (Double) -> String = { short(it, 1) }) {
    val m = rememberTextMeasurer(64) // Big enough to keep every label: dragging the finger draws them again and again.
    var pick by remember(values.size) { mutableIntStateOf(values.lastIndex) }
    var right = remember { floatArrayOf(1f) }
    val i = pick.coerceIn(0, (values.size - 1).coerceAtLeast(0))
    Column(Modifier.semantics { contentDescription = names.zip(values).takeLast(12).joinToString { (n, v) -> "$n: ${value(v)}" } }) {
        T(value(values.getOrElse(i) { 0.0 }), 24.sp, bold = true, tab = true)
        Dim(names.getOrElse(i) { "" })
        Gap(8.dp)
        Canvas(Modifier.fillMaxWidth().height(height).choose(values.size, { right[0] }, true) { pick = it }) {
            val p = frame(m, ticks(0.0, maxOf(values.maxOrNull() ?: 0.0, goal ?: 0.0), true), axis)
            right[0] = p.right
            val slot = p.right / values.size.coerceAtLeast(1)
            val w = (slot * .62f).coerceIn(2f, 26.dp.toPx()).coerceAtMost(slot - 1.5f)
            val r = CornerRadius(minOf(w / 2, 4.dp.toPx()))
            values.forEachIndexed { n, v ->
                val x = slot * (n + .5f)
                if (v > 0) {
                    val top = minOf(p.y(v), p.bottom - 2.dp.toPx())
                    drawPath(Path().apply { addRoundRect(RoundRect(Rect(x - w / 2, top, x + w / 2, p.bottom), r, r, CornerRadius.Zero, CornerRadius.Zero)) }, if (n == i) C.accent else C.accent.copy(alpha = .42f))
                }
                marks[n]?.let { s -> m.measure(s, SMALL.copy(color = if (n == i) C.text else C.faint)).let { drawText(it, topLeft = Offset((x - it.size.width / 2).coerceIn(0f, p.right - it.size.width), p.bottom + 5.dp.toPx())) } }
            }
            if (goal != null) drawLine(C.dim, Offset(0f, p.y(goal)), Offset(p.right, p.y(goal)), 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        }
    }
}

/** Something that changes with time. [points]: when and how much, the oldest first. */
@Composable
fun Curve(points: List<Pair<Long, Double>>, date: (Long) -> String, height: Dp = 180.dp, value: (Double) -> String) {
    val m = rememberTextMeasurer(64) // Big enough to keep every label: dragging the finger draws them again and again.
    var pick by remember(points.size) { mutableIntStateOf(points.lastIndex) }
    val right = remember { floatArrayOf(1f) }
    if (points.isEmpty()) return
    val i = pick.coerceIn(0, points.lastIndex)
    val t0 = points.first().first
    val span = (points.last().first - t0).coerceAtLeast(1)
    fun part(n: Int) = if (points.size == 1) .5f else (points[n].first - t0).toFloat() / span
    fun nearest(x: Float) = points.indices.minBy { kotlin.math.abs(part(it) - x / right[0]) }
    Column(Modifier.semantics { contentDescription = points.takeLast(8).joinToString { "${date(it.first)}: ${value(it.second)}" } }) {
        T(value(points[i].second), 24.sp, bold = true, tab = true)
        Dim(date(points[i].first))
        Gap(8.dp)
        Canvas(Modifier.fillMaxWidth().height(height)
            .pointerInput(points) { awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); pick = nearest(d.position.x) } }
            .pointerInput(points) { detectHorizontalDragGestures { c, _ -> pick = nearest(c.position.x) } }) {
            val p = frame(m, ticks(points.minOf { it.second }, points.maxOf { it.second }, false)) { short(it, 1) }
            val pad = 6.dp.toPx()
            right[0] = p.right
            fun at(n: Int) = Offset(pad + part(n) * (p.right - 2 * pad), p.y(points[n].second))
            if (points.size > 1) {
                val line = Path().apply { points.indices.forEach { n -> val o = at(n); if (n == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
                val area = Path().apply { addPath(line); lineTo(at(points.lastIndex).x, p.bottom); lineTo(at(0).x, p.bottom); close() }
                drawPath(area, Brush.verticalGradient(listOf(C.accent.copy(alpha = .22f), Color.Transparent), p.top, p.bottom))
                drawPath(line, C.accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (points.size <= 24) for (n in points.indices) drawCircle(C.accent, 2.5.dp.toPx(), at(n))
            val o = at(i)
            drawLine(C.faint, Offset(o.x, p.top), Offset(o.x, p.bottom), 1f)
            drawCircle(C.bg, 7.dp.toPx(), o); drawCircle(C.accent, 5.dp.toPx(), o)
            val a = m.measure(date(points.first().first), SMALL)
            drawText(a, topLeft = Offset(if (points.size == 1) o.x - a.size.width / 2 else 0f, p.bottom + 5.dp.toPx()))
            if (points.size > 1) m.measure(date(points.last().first), SMALL).let { if (it.size.width + a.size.width < p.right - 10) drawText(it, topLeft = Offset(p.right - it.size.width, p.bottom + 5.dp.toPx())) }
        }
    }
}

/** A name, a bar and a number. [before]: the same thing in the previous period, as a thin line. */
@Composable
fun Meter(name: String, value: Double, max: Double, text: String, before: Double? = null, range: ClosedFloatingPointRange<Double>? = null, color: Color = C.accent, wide: Dp = 46.dp, onClick: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().let { if (onClick != null) it.tap(onClick = onClick) else it }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    T(name, 14.sp, modifier = Modifier.width(112.dp), lines = 1)
    Column(Modifier.weight(1f)) {
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val r = CornerRadius(4.dp.toPx())
            drawRoundRect(C.high, cornerRadius = r)
            if (range != null) drawRect(C.text.copy(alpha = .2f), Offset((range.start / max).toFloat().coerceIn(0f, 1f) * size.width, 0f), Size(((range.endInclusive - range.start) / max).toFloat() * size.width, size.height))
            val w = (value / max).toFloat().coerceIn(0f, 1f) * size.width
            if (w > 0) drawRoundRect(color, size = Size(w.coerceAtLeast(size.height), size.height), cornerRadius = r)
        }
        if (before != null) { Spacer(Modifier.height(3.dp)); Box(Modifier.fillMaxWidth((before / max).toFloat().coerceIn(.001f, 1f)).height(3.dp).clip(RoundedCornerShape(2.dp)).background(C.faint)) }
    }
    T(text, 14.sp, C.dim, modifier = Modifier.padding(start = 10.dp).width(wide), align = androidx.compose.ui.text.style.TextAlign.End, lines = 1, tab = true)
}

@Composable fun Key(color: Color, text: String) = Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color)); Spacer(Modifier.width(6.dp)); Dim(text) }

/** A closed ring that fills. */
@Composable
fun Ring(part: Float, size: Dp, width: Dp = 7.dp, color: Color = C.accent, content: @Composable () -> Unit) = Box(Modifier.size(size), Alignment.Center) {
    Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
        val s = Stroke(width.toPx(), cap = StrokeCap.Round)
        val o = width.toPx() / 2
        val box = Size(this.size.width - 2 * o, this.size.height - 2 * o)
        drawArc(C.high, 0f, 360f, false, Offset(o, o), box, style = s)
        if (part > 0) drawArc(color, -90f, 360f * part.coerceAtMost(1f), false, Offset(o, o), box, style = s)
    }
    content()
}
