package com.nutrigym.paddle

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** A rectangle that may be turned: centre, half sizes and the direction of reading. */
internal class Box(val cx: Double, val cy: Double, val hw: Double, val hh: Double, val angle: Double) {
    /** Point at [u] along and [v] across, both from -1 to 1. */
    fun at(u: Double, v: Double): DoubleArray {
        val c = cos(angle); val s = sin(angle)
        return doubleArrayOf(cx + u * hw * c - v * hh * s, cy + u * hw * s + v * hh * c)
    }

    /** The detector marks the core of the letters: this gives back the margin. */
    fun grown(ratio: Double): Box {
        val d = (4 * hw * hh) * ratio / (4 * (hw + hh))
        return Box(cx, cy, hw + d, hh + d, angle)
    }

    fun scaled(kx: Double, ky: Double) = Box(cx * kx, cy * ky, hw * kx, hh * ky, angle)
}

/** Smallest rectangle around the points, read from left to right. */
internal fun around(points: List<DoubleArray>): Box? {
    val h = hull(points)
    if (h.size < 3) return null
    var best: Box? = null
    var area = Double.MAX_VALUE
    for (i in h.indices) {
        val a = h[i]; val b = h[(i + 1) % h.size]
        val t = atan2(b[1] - a[1], b[0] - a[0])
        val c = cos(t); val s = sin(t)
        var x0 = Double.MAX_VALUE; var x1 = -Double.MAX_VALUE; var y0 = Double.MAX_VALUE; var y1 = -Double.MAX_VALUE
        for (p in h) {
            val x = p[0] * c + p[1] * s; val y = -p[0] * s + p[1] * c
            x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y)
        }
        val ar = (x1 - x0) * (y1 - y0)
        if (ar < area) {
            area = ar
            val mx = (x0 + x1) / 2; val my = (y0 + y1) / 2
            best = Box(mx * c - my * s, mx * s + my * c, (x1 - x0) / 2, (y1 - y0) / 2, t)
        }
    }
    var r = best ?: return null
    // Turn by quarters until it reads from left to right.
    var t = r.angle
    while (t > Math.PI / 4 + 1e-9) { t -= Math.PI / 2; r = Box(r.cx, r.cy, r.hh, r.hw, t) }
    while (t <= -Math.PI / 4) { t += Math.PI / 2; r = Box(r.cx, r.cy, r.hh, r.hw, t) }
    // Tall and narrow: the text runs upwards or downwards.
    if (r.hh > 1.8 * r.hw) r = Box(r.cx, r.cy, r.hh, r.hw, t - Math.PI / 2)
    return r
}

private fun hull(p: List<DoubleArray>): List<DoubleArray> {
    val s = p.sortedWith(compareBy({ it[0] }, { it[1] }))
    if (s.size < 3) return s
    fun cross(o: DoubleArray, a: DoubleArray, b: DoubleArray) = (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])
    fun half(l: List<DoubleArray>): MutableList<DoubleArray> {
        val h = ArrayList<DoubleArray>()
        for (q in l) {
            while (h.size >= 2 && cross(h[h.size - 2], h[h.size - 1], q) <= 0) h.removeAt(h.size - 1)
            h += q
        }
        h.removeAt(h.size - 1)
        return h
    }
    return half(s) + half(s.reversed())
}