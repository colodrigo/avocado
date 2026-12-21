package com.nutrigym.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nutrigym.training.Muscle

/**
 * The chart of the muscles drawn by Antigravity: a grey figure from the front (left half) and from behind (right half),
 * and beside it a map with the muscle of each pixel (tools\lamina.ps1 makes both). The work of each muscle is painted
 * over its own pixels, from the grey of the drawing to red, keeping the light and shade of the drawing.
 */
internal object Chart {
    /** The order of the muscles in the map: the red of each pixel is ten times its place in this list, 0 none. */
    val ORDER = listOf(
        Muscle.CHEST, Muscle.SHOULDERS, Muscle.BICEPS, Muscle.TRICEPS, Muscle.FOREARMS, Muscle.ABS, Muscle.NECK, Muscle.TRAPS, Muscle.LATS,
        Muscle.UPPER_BACK, Muscle.LOWER_BACK, Muscle.GLUTES, Muscle.ABDUCTORS, Muscle.QUADS, Muscle.ADDUCTORS, Muscle.HAMS, Muscle.CALVES,
    )

    class Figure(val w: Int, val h: Int, val base: IntArray, val key: ByteArray, val soft: ByteArray, val centres: Map<Pair<Boolean, Muscle>, Offset>)
    private val cache = HashMap<String, Figure?>()

    /** "m" or "f", or null when the pictures are not in the app. */
    fun figure(c: Context, sex: String): Figure? = synchronized(cache) {
        cache.getOrPut(sex) {
            runCatching {
                val o = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inScaled = false }
                val b = c.assets.open("body/$sex.jpg").use { BitmapFactory.decodeStream(it, null, o) }!!
                val k = c.assets.open("body/$sex-key.png").use { BitmapFactory.decodeStream(it, null, o) }!!
                val w = b.width; val h = b.height
                val base = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
                val raw = IntArray(w * h).also { Bitmap.createScaledBitmap(k, w, h, false).getPixels(it, 0, w, 0, 0, w, h) }
                val key = ByteArray(w * h) { i -> (((raw[i] shr 16 and 0xFF) + 5) / 10).coerceIn(0, ORDER.size).toByte() }
                // How much of the pixel is its muscle: soft at the edges, made by tools\lamina.ps1.
                val soft = ByteArray(w * h) { i -> (raw[i] shr 8 and 0xFF).toByte() }
                // The axis of each figure, and the middle of each muscle on the half nearer its number: the left half of
                // the front figure, the right half of the back one.
                val axis = DoubleArray(4)
                for (y in 0 until h) for (x in 0 until w) if (key[y * w + x].toInt() != 0) { val s = if (x < w / 2) 0 else 2; axis[s] += x.toDouble(); axis[s + 1]++ }
                val front = axis[0] / maxOf(1.0, axis[1]); val back = axis[2] / maxOf(1.0, axis[3])
                val sx = HashMap<Pair<Boolean, Muscle>, DoubleArray>()
                for (y in 0 until h) for (x in 0 until w) { val m = key[y * w + x].toInt(); if (m == 0) continue
                    val f = x < w / 2; if (if (f) x > front else x < back) continue
                    val a = sx.getOrPut(f to ORDER[m - 1]) { DoubleArray(3) }; a[0] += x.toDouble(); a[1] += y.toDouble(); a[2]++ }
                Figure(w, h, base, key, soft, sx.filterValues { it[2] > 40 }.mapValues { (_, a) -> Offset((a[0] / a[2]).toFloat(), (a[1] / a[2]).toFloat()) })
            }.getOrNull()
        }
    }

    /** From the grey of the drawing to a deep red with the work, which never hides the shading. */
    // The last pictures made: going back to a screen, or the same chart on two screens, does not paint it again.
    private val made = object : LinkedHashMap<String, ImageBitmap>(8, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ImageBitmap>) = size > 4 }
    fun clear() { synchronized(cache) { cache.clear() }; synchronized(made) { made.clear() } }

    fun picture(f: Figure, width: Int, share: (Muscle) -> Float): ImageBitmap {
        val t = FloatArray(ORDER.size + 1) { if (it == 0) 0f else share(ORDER[it - 1]).coerceIn(0f, 1f) }
        val id = "${System.identityHashCode(f)}|$width|" + t.joinToString(",")
        synchronized(made) { made[id] }?.let { return it }
        return paint(f, width, t).also { synchronized(made) { made[id] = it } }
    }

    private fun paint(f: Figure, width: Int, t: FloatArray): ImageBitmap {
        val out = IntArray(f.base.size)
        for (i in out.indices) {
            val p = f.base[i]; val m = f.key[i].toInt()
            val s = t[m]
            if (s <= 0f) { out[i] = p; continue }
            val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val b = p and 0xFF
            val light = (r * .3f + g * .59f + b * .11f) / 255f
            // From a dull maroon with little work to the red of the figures with the most, lit as the grey was but without
            // making the bright fibres flash. The edge fades in. Same sums as tools\lamina-prueba.ps1.
            val a = (.18f + .72f * s) * (f.soft[i].toInt() and 0xFF) / 255f; val k = (.55f + 1.3f * light).coerceAtMost(1.25f)
            val rr = ((120 + 112 * s) * k).coerceAtMost(255f); val gg = (58 - 20 * s) * k; val bb = (54 - 26 * s) * k
            out[i] = (0xFF shl 24) or ((r + (rr - r) * a).toInt() shl 16) or ((g + (gg - g) * a).toInt() shl 8) or (b + (bb - b) * a).toInt()
        }
        val full = Bitmap.createBitmap(out, f.w, f.h, Bitmap.Config.ARGB_8888)
        val h = (width.toLong() * f.h / f.w).toInt().coerceAtLeast(1)
        return (if (width == f.w) full else Bitmap.createScaledBitmap(full, width, h, true)).asImageBitmap()
    }
}
