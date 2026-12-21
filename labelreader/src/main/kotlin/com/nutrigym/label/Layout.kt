package com.nutrigym.label

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * One word as the OCR engine returns it. [corners] is x,y for top-left, top-right, bottom-right and
 * bottom-left, in the direction of the text. [line] groups the words the engine put on one line.
 */
class OcrWord(val text: String, val corners: FloatArray, val line: Int, val marks: List<Mark>? = null)

/** How sure the engine was of one letter ([p], 0 to 1), its second choice among digits, and whether a comma showed after it. */
class Mark(val p: Float, val alt: Char, val altP: Float, val comma: Float)

/** A word after the page has been straightened. */
class FlatWord(val text: String, val x0: Double, val x1: Double, val y: Double, val h: Double, val marks: List<Mark?>? = null)

class Row(val words: List<FlatWord>) {
    val y = words.map { it.y }.average()
    val h = words.map { it.h }.average()
    override fun toString() = words.joinToString(" ") { it.text }
}

/** The straightened page: turns its coordinates back into points of the photo. */
class Frame(private val angle: Double, private val cx: Double, private val cy: Double, private val scale: Double, private val f: DoubleArray) {
    fun toPhoto(x: Double, y: Double): DoubleArray {
        val px = (x - cx) / scale
        var py = y / scale
        var at = 0.0
        val step = px / 12
        repeat(12) {
            py += (f[0] + f[1] * (at + step / 2) + f[2] * py) * step
            at += step
        }
        val ry = py * scale + cy
        return doubleArrayOf(x * cos(angle) - ry * sin(angle), x * sin(angle) + ry * cos(angle))
    }
}

/** Rebuilds the rows of a label, also when the photo is tilted or the pack is a cylinder. */
object Layout {

    private class Seg(val words: List<FlatWord>) {
        val x0 = words.minOf { it.x0 }
        val x1 = words.maxOf { it.x1 }
        val y = words.map { it.y }.average()
        val h = words.map { it.h }.average()
    }

    fun rows(words: List<OcrWord>): List<Row> = straighten(words).first

    fun straighten(words: List<OcrWord>): Pair<List<Row>, Frame> {
        if (words.isEmpty()) return emptyList<Row>() to Frame(0.0, 0.0, 0.0, 1.0, DoubleArray(3))
        // The first pass centres the angle on the middle of the label; the bend is fitted well only from there.
        val first = pass(words, null)
        val second = pass(words, first.second)
        return second.first to second.third
    }

    private fun pass(words: List<OcrWord>, fixedAngle: Double?): Triple<List<Row>, Double, Frame> {
        val lines = words.groupBy { it.line }.values

        // 1. Undo the overall tilt: median direction of the lines, the longest ones counting most.
        val dirs = lines.map { l ->
            val a = l.first().corners
            val b = l.last().corners
            val dx = (b[2] + b[4] - a[0] - a[6]) / 2.0
            val dy = (b[3] + b[5] - a[1] - a[7]) / 2.0
            atan2(dy, dx) to hypot(dx, dy)
        }
        val angle = fixedAngle ?: weightedMedian(dirs)
        val c = cos(-angle)
        val s = sin(-angle)

        class P(val w: OcrWord, val lx: Double, val ly: Double, val rx: Double, val ry: Double, val h: Double)
        val pts = words.map { w ->
            val k = w.corners
            val lx = (k[0] + k[6]) / 2.0
            val ly = (k[1] + k[7]) / 2.0
            val rx = (k[2] + k[4]) / 2.0
            val ry = (k[3] + k[5]) / 2.0
            P(w, lx * c - ly * s, lx * s + ly * c, rx * c - ry * s, rx * s + ry * c,
                hypot((k[6] - k[0]).toDouble(), (k[7] - k[1]).toDouble()))
        }

        // 2. Fit slope(x, y) = a + b*x + c*y. The x term is the bend of a can, the y term is perspective.
        val scale = max(1.0, pts.maxOf { it.rx } - pts.minOf { it.lx })
        val cx = pts.map { (it.lx + it.rx) / 2 }.average()
        val cy = pts.map { (it.ly + it.ry) / 2 }.average()
        val samples = ArrayList<DoubleArray>() // x, y, slope, weight
        for (l in pts.groupBy { it.w.line }.values) {
            val pieces = if (l.size >= 4) l.chunked((l.size + 1) / 2) else listOf(l)
            for (p in pieces) {
                val dx = p.last().rx - p.first().lx
                if (dx < 2 * p[0].h) continue
                val sl = (p.last().ry - p.first().ly) / dx
                if (abs(sl) > 1.0) continue
                samples += doubleArrayOf(((p.last().rx + p.first().lx) / 2 - cx) / scale,
                    ((p.last().ry + p.first().ly) / 2 - cy) / scale, sl, dx * dx / scale / scale)
            }
        }
        val f = fitSlope(samples)
        val frame = Frame(angle, cx, cy, scale, f)
        if (fixedAngle == null) return Triple(emptyList(), angle + atan(f[0]), frame)

        fun flatten(x: Double, y: Double): Double {
            var px = (x - cx) / scale
            var py = (y - cy) / scale
            val step = -px / 12
            repeat(12) {
                py += (f[0] + f[1] * (px + step / 2) + f[2] * py) * step
                px += step
            }
            return py * scale
        }

        val flat = pts.map { p ->
            p.w.line to FlatWord(p.w.text, p.lx, p.rx, flatten((p.lx + p.rx) / 2, (p.ly + p.ry) / 2), p.h, p.w.marks?.takeIf { it.size == p.w.text.length })
        }

        // 3. Join the engine's line pieces that sit at the same height.
        val segs = flat.groupBy({ it.first }, { it.second }).values.map { Seg(it) }
        val group = IntArray(segs.size) { it }
        val members = HashMap<Int, MutableList<Seg>>()
        segs.forEachIndexed { i, g -> members[i] = mutableListOf(g) }
        val pairs = ArrayList<Triple<Double, Int, Int>>()
        for (i in segs.indices) for (j in i + 1 until segs.size) {
            val d = abs(segs[i].y - segs[j].y) / min(segs[i].h, segs[j].h)
            if (d < 0.65) pairs += Triple(d, i, j)
        }
        pairs.sortBy { it.first }
        for ((_, i, j) in pairs) {
            val gi = group[i]
            val gj = group[j]
            if (gi == gj) continue
            val a = members.getValue(gi)
            val b = members.getValue(gj)
            val clash = a.any { p ->
                b.any { q -> min(p.x1, q.x1) - max(p.x0, q.x0) > 0.35 * min(p.x1 - p.x0, q.x1 - q.x0) }
            }
            if (clash) continue
            val all = a + b
            if (all.maxOf { it.y } - all.minOf { it.y } > 0.95 * all.map { it.h }.average()) continue
            a += b
            members.remove(gj)
            for (k in group.indices) if (group[k] == gj) group[k] = gi
        }
        val rows = members.values
            .map { g -> Row(g.sortedBy { it.x0 }.flatMap { it.words }) }
            .sortedBy { it.y }
        return Triple(rows, angle, frame)
    }

    private fun weightedMedian(v: List<Pair<Double, Double>>): Double {
        val s = v.sortedBy { it.first }
        val half = s.sumOf { it.second } / 2
        var acc = 0.0
        for ((a, w) in s) {
            acc += w
            if (acc >= half) return a
        }
        return 0.0
    }

    /** Weighted least squares with a small ridge, refitted once without the outliers. */
    private fun fitSlope(samples: List<DoubleArray>): DoubleArray {
        if (samples.size < 4) return doubleArrayOf(0.0, 0.0, 0.0)
        var used = samples
        var r = solve(used)
        repeat(2) {
            val err = used.map { abs(it[2] - (r[0] + r[1] * it[0] + r[2] * it[1])) }
            val cut = max(0.015, err.sorted()[err.size / 2] * 3)
            val kept = used.filterIndexed { i, _ -> err[i] <= cut }
            if (kept.size >= 4) {
                used = kept
                r = solve(used)
            }
        }
        return r
    }

    private fun solve(v: List<DoubleArray>): DoubleArray {
        val m = Array(3) { DoubleArray(4) }
        for (q in v) {
            val b = doubleArrayOf(1.0, q[0], q[1])
            for (i in 0..2) {
                for (j in 0..2) m[i][j] += q[3] * b[i] * b[j]
                m[i][3] += q[3] * b[i] * q[2]
            }
        }
        val w = v.sumOf { it[3] }
        m[1][1] += 0.004 * w
        m[2][2] += 0.004 * w
        for (i in 0..2) {
            val p = (i..2).maxByOrNull { abs(m[it][i]) }!!
            val t = m[i]; m[i] = m[p]; m[p] = t
            if (abs(m[i][i]) < 1e-12) return doubleArrayOf(0.0, 0.0, 0.0)
            for (k in 0..2) if (k != i) {
                val q = m[k][i] / m[i][i]
                for (j in i..3) m[k][j] -= q * m[i][j]
            }
        }
        return DoubleArray(3) { m[it][3] / m[it][it] }
    }
}
