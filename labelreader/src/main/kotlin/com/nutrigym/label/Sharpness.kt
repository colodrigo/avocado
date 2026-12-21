package com.nutrigym.label

import kotlin.math.abs

/**
 * How crisp the edges are, from 0 to about 1: the steepest steps between near pixels against the light of the
 * picture (blur also takes contrast away from thin letters). Only for comparing frames of the same label. [rows] are some lines of pixels of the table.
 */
fun sharpness(rows: List<IntArray>): Double {
    fun grey(c: Int) = ((c shr 16 and 255) * 3 + (c shr 8 and 255) * 6 + (c and 255)) / 10
    val light = IntArray(256)
    val step = IntArray(256)
    var n = 0
    var m = 0
    for (r in rows) for (x in r.indices) {
        val g = grey(r[x]); light[g]++; n++
        if (x >= 2) { step[abs(g - grey(r[x - 2]))]++; m++ }
    }
    if (m == 0) return 0.0
    fun at(h: IntArray, of: Int, q: Double): Int { var left = of * q; for (i in h.indices) { left -= h[i]; if (left <= 0) return i }; return 255 }
    val paper = at(light, n, 0.95)
    return if (paper < 12) 0.0 else at(step, m, 0.98) / paper.toDouble()
}

/** Decides when a scan may end because reading more changes nothing: the same values [TIMES] times running. */
class Settled {
    private var last: Map<Nutrient, Double>? = null
    private var times = 0
    /** Complete and adding up, though something may still be marked for the user to check. */
    fun add(r: LabelResult): Boolean {
        if (!r.complete || r.consistent != true) { last = null; times = 0; return false }
        if (r.values == last) times++ else { last = r.values; times = 1 }
        return times >= TIMES
    }
    companion object { const val TIMES = 3 }
}