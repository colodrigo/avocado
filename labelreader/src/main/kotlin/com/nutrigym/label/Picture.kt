package com.nutrigym.label

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** A picture as plain 0xRRGGBB numbers, so the phone and the bench prepare photos with the same code. */
class Picture(val w: Int, val h: Int, val px: IntArray) {

    /** How much [cut] enlarges. */
    fun scale(r: Region, letter: Double, stretch: Double): Double {
        val k = letter / r.letter
        val side = max((r.x1 - r.x0) * stretch, r.y1 - r.y0) * k
        return if (side > MAX_SIDE) k * MAX_SIDE / side else k
    }

    /** Cuts out [r], straight and unbent, with letters [letter] pixels tall, and widened [stretch] times. */
    fun cut(r: Region, letter: Double, stretch: Double): Picture? {
        val k = scale(r, letter, stretch)
        val ow = ((r.x1 - r.x0) * k * stretch).toInt()
        val oh = ((r.y1 - r.y0) * k).toInt()
        if (ow < 40 || oh < 40) return null
        val out = IntArray(ow * oh)
        // The mapping is smooth: exact every 16 pixels, linear in between.
        val s = 16
        val gw = ow / s + 2
        val gh = oh / s + 2
        val gx = DoubleArray(gw * gh)
        val gy = DoubleArray(gw * gh)
        for (j in 0 until gh) for (i in 0 until gw) {
            val p = r.frame.toPhoto(r.x0 + i * s / k / stretch, r.y0 + j * s / k)
            gx[j * gw + i] = p[0]
            gy[j * gw + i] = p[1]
        }
        for (y in 0 until oh) {
            val j = y / s
            val v = (y % s) / s.toDouble()
            for (x in 0 until ow) {
                val g = j * gw + x / s
                val u = (x % s) / s.toDouble()
                val fxx = (gx[g] * (1 - u) + gx[g + 1] * u) * (1 - v) + (gx[g + gw] * (1 - u) + gx[g + gw + 1] * u) * v
                val fyy = (gy[g] * (1 - u) + gy[g + 1] * u) * (1 - v) + (gy[g + gw] * (1 - u) + gy[g + gw + 1] * u) * v
                val ix = floor(fxx).toInt()
                val iy = floor(fyy).toInt()
                if (ix < 0 || iy < 0 || ix >= w - 1 || iy >= h - 1) {
                    out[y * ow + x] = 0x808080
                    continue
                }
                val fx = fxx - ix
                val fy = fyy - iy
                val at = iy * w + ix
                val a = px[at]; val b = px[at + 1]; val c = px[at + w]; val d = px[at + w + 1]
                var o = 0
                var sh = 16
                while (sh >= 0) {
                    val t = (a shr sh and 255) * (1 - fx) + (b shr sh and 255) * fx
                    val q = (c shr sh and 255) * (1 - fx) + (d shr sh and 255) * fx
                    o = o or ((t * (1 - fy) + q * fy).toInt() shl sh)
                    sh -= 8
                }
                out[y * ow + x] = o
            }
        }
        return Picture(ow, oh, out)
    }

    private fun grey() = DoubleArray(px.size) { (299 * (px[it] shr 16 and 255) + 587 * (px[it] shr 8 and 255) + 114 * (px[it] and 255)) / 1000.0 }

    /** Average over the square of side 2r+1 around each pixel. */
    private fun box(g: DoubleArray, r: Int): DoubleArray {
        val n = w + 1
        val s = DoubleArray(n * (h + 1))
        for (y in 0 until h) {
            var a = 0.0
            for (x in 0 until w) {
                a += g[y * w + x]
                s[(y + 1) * n + x + 1] = s[y * n + x + 1] + a
            }
        }
        val out = DoubleArray(g.size)
        for (y in 0 until h) {
            val y0 = max(0, y - r); val y1 = min(h, y + r + 1)
            for (x in 0 until w) {
                val x0 = max(0, x - r); val x1 = min(w, x + r + 1)
                out[y * w + x] = (s[y1 * n + x1] - s[y0 * n + x1] - s[y1 * n + x0] + s[y0 * n + x0]) / ((x1 - x0) * (y1 - y0))
            }
        }
        return out
    }

    private inline fun grey(v: (Int) -> Double) = Picture(w, h, IntArray(px.size) { v(it).toInt().coerceIn(0, 255) * 0x10101 })

    /** Every zone of 1/[zones] of the picture gets the same brightness and contrast: softens glare and shade. */
    fun even(gain: Double, zones: Int): Picture {
        val g = grey()
        val r = max(12, max(w, h) / zones)
        val m = box(g, r)
        val q = box(DoubleArray(g.size) { g[it] * g[it] }, r)
        return grey { 128 + (g[it] - m[it]) * gain / max(9.0, sqrt(max(0.0, q[it] - m[it] * m[it]))) }
    }

    fun sharp(): Picture {
        val g = grey()
        val m = box(box(g, 2), 2)
        return grey { g[it] + 1.5 * (g[it] - m[it]) }
    }

    private companion object { const val MAX_SIDE = 4000.0 }
}