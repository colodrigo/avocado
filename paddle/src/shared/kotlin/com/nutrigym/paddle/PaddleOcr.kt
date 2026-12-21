package com.nutrigym.paddle

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.nutrigym.label.OcrWord
import com.nutrigym.label.Mark
import com.nutrigym.label.Picture
import java.nio.FloatBuffer
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Second OCR engine, offline: one small network finds the lines of text, another one reads each line.
 * The same code runs on the phone and on the bench. [dict] holds the letters the reader knows, in order.
 */
class PaddleOcr(detector: ByteArray, reader: ByteArray, private val dict: List<String>, threads: Int = 4) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    // XNNPACK is not used: the speed test that turned it on closed the app twice (memory fault inside the library).
    private fun options(threads: Int) = OrtSession.SessionOptions().apply {
        setSessionLogLevel(ai.onnxruntime.OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR)
        setIntraOpNumThreads(threads)
    }
    private val det = env.createSession(detector, options(threads))
    /** The lines are short: several at once, one thread each, is faster than one after another. */
    private val rec = env.createSession(reader, options(1))
    /** Places of the digits and the "g" they are taken for, and of both commas, among the outputs of the reader. */
    private val digits = dict.indices.filter { dict[it].length == 1 && (dict[it][0] in '0'..'9' || dict[it] == "g") }.map { it + 1 }.toIntArray()
    private val commas = dict.indices.filter { dict[it] == "," || dict[it] == "." }.map { it + 1 }.toIntArray()
    private val pool = Executors.newFixedThreadPool(threads) { Thread(it).apply { isDaemon = true } }

    /** Milliseconds of the last photo: preparing, finding the lines, reading them; and how many lines. */
    var spent = LongArray(4)
        private set

    /** [side]: the longest side the detector works at. */
    // One reading at a time: the models keep state between calls, and two scans can ask at once.
    @Synchronized
    fun read(p: Picture, side: Int = 1280): List<OcrWord> {
        val boxes = lines(p, side).sortedBy { it.cy }
        val start = System.nanoTime()
        // Long lines first, so that no worker is left alone with one at the end.
        val jobs = boxes.indices.sortedByDescending { boxes[it].hw / boxes[it].hh }.associateWith { i -> pool.submit(Callable { words(p, boxes[i], i) }) }
        val out = boxes.indices.flatMap { jobs.getValue(it).get() }
        spent[2] = (System.nanoTime() - start) / 1000000
        spent[3] = boxes.size.toLong()
        return out
    }

    private fun lines(p: Picture, side: Int): List<Box> {
        val k = min(MAX_GROWTH, side.toDouble() / max(p.w, p.h))
        val w = max(32, (p.w * k / 32).roundToInt() * 32)
        val h = max(32, (p.h * k / 32).roundToInt() * 32)
        val kx = p.w / w.toDouble(); val ky = p.h / h.toDouble()
        val data = FloatArray(3 * w * h)
        val start = System.nanoTime()
        (0 until h).chunked(64).map { part ->
            pool.submit {
                for (y in part) for (x in 0 until w) {
                    val c = sample(p, (x + 0.5) * kx - 0.5, (y + 0.5) * ky - 0.5, kx)
                    val i = y * w + x
                    data[i] = ((c and 255) / 255f - 0.485f) / 0.229f
                    data[i + w * h] = ((c shr 8 and 255) / 255f - 0.456f) / 0.224f
                    data[i + 2 * w * h] = ((c shr 16 and 255) / 255f - 0.406f) / 0.225f
                }
            }
        }.forEach { it.get() }
        val ready = System.nanoTime()
        val map = run(det, data, h, w).first
        spent[0] = (ready - start) / 1000000
        spent[1] = (System.nanoTime() - ready) / 1000000
        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        val out = ArrayList<Box>()
        for (start in 0 until w * h) {
            if (seen[start] || map[start] <= 0.2f) continue
            var n = 0
            stack[n++] = start
            seen[start] = true
            var count = 0
            var sum = 0.0
            val edge = ArrayList<DoubleArray>()
            while (n > 0) {
                val at = stack[--n]
                val x = at % w; val y = at / w
                count++
                sum += map[at]
                var inner = true
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = x + dx; val ny = y + dy
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h || map[ny * w + nx] <= 0.2f) { inner = false; continue }
                    val to = ny * w + nx
                    if (!seen[to]) { seen[to] = true; stack[n++] = to }
                }
                if (!inner) edge += doubleArrayOf(x + 0.5, y + 0.5)
            }
            if (count < 12 || sum / count < 0.45) continue
            val b = around(edge) ?: continue
            if (min(b.hw, b.hh) < 1) continue
            out += b.grown(1.4).scaled(kx, ky)
        }
        return out
    }

    private fun words(p: Picture, b: Box, line: Int): List<OcrWord> {
        val h = 48
        val w = (h * b.hw / b.hh).roundToInt().coerceIn(16, 3200)
        val data = FloatArray(3 * w * h)
        val step = 2 * b.hh / h
        for (y in 0 until h) for (x in 0 until w) {
            val q = b.at((x + 0.5) / w * 2 - 1, (y + 0.5) / h * 2 - 1)
            val c = sample(p, q[0] - 0.5, q[1] - 0.5, step)
            val i = y * w + x
            data[i] = (c and 255) / 127.5f - 1
            data[i + w * h] = (c shr 8 and 255) / 127.5f - 1
            data[i + 2 * w * h] = (c shr 16 and 255) / 127.5f - 1
        }
        val (probs, shape) = run(rec, data, h, w)
        val steps = shape[1].toInt()
        val letters = shape[2].toInt()
        val out = ArrayList<OcrWord>()
        val text = StringBuilder()
        var from = 0.0
        var to = 0.0
        var marks = ArrayList<Mark>()
        fun flush() {
            if (text.isNotEmpty()) {
                val a = from * 2 - 1; val z = min(1.0, to * 2 - 1)
                val c = listOf(b.at(a, -0.72), b.at(z, -0.72), b.at(z, 0.72), b.at(a, 0.72))
                out += OcrWord(text.toString(), FloatArray(8) { c[it / 2][it % 2].toFloat() }, line, marks)
                marks = ArrayList()
            }
            text.clear()
        }
        var last = 0
        for (t in 0 until steps) {
            var best = 0
            for (l in 1 until letters) if (probs[t * letters + l] > probs[t * letters + best]) best = l
            if (best != last && best != 0) {
                val s = if (best <= dict.size) dict[best - 1] else " "
                if (s.isBlank()) flush() else {
                    if (text.isEmpty()) from = max(0.0, (t - 0.3) / steps)
                    text.append(s)
                    repeat(s.length) { marks += mark(probs, t * letters, best, 0f) }
                }
            } else if (text.isNotEmpty()) {
                val old = marks.last()
                // The same letter goes on: the surest step speaks for it. A gap: a comma may show through.
                val comma = max(old.comma, commas.maxOf { if (it == best) 0f else probs[t * letters + it] })
                marks[marks.size - 1] = if (best != 0 && probs[t * letters + best] > old.p) mark(probs, t * letters, best, comma) else Mark(old.p, old.alt, old.altP, comma)
            }
            if (best != 0) to = (t + 1.3) / steps
            last = best
        }
        flush()
        return out
    }

    private fun mark(probs: FloatArray, at: Int, best: Int, comma: Float): Mark {
        var second = digits[0]
        for (d in digits) if (d != best && (second == best || probs[at + d] > probs[at + second])) second = d
        return Mark(probs[at + best], dict[second - 1][0], probs[at + second], comma)
    }

    private fun run(s: OrtSession, data: FloatArray, h: Int, w: Int): Pair<FloatArray, LongArray> =
        OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, h.toLong(), w.toLong())).use { t ->
            s.run(mapOf(s.inputNames.first() to t)).use { r ->
                val o = r[0] as OnnxTensor
                val f = o.floatBuffer
                FloatArray(f.remaining()).also { f.get(it) } to o.info.shape
            }
        }

    /** Colour at a point between pixels; averages when the picture is being made smaller ([step] over 1). */
    private fun sample(p: Picture, x: Double, y: Double, step: Double): Int {
        val n = if (step > 1.5) min(4, step.roundToInt()) else 1
        if (n == 1) return point(p, x, y)
        var r = 0; var g = 0; var b = 0
        for (j in 0 until n) for (i in 0 until n) {
            val c = point(p, x + ((i + 0.5) / n - 0.5) * step, y + ((j + 0.5) / n - 0.5) * step)
            r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255
        }
        val m = n * n
        return (r / m shl 16) or (g / m shl 8) or (b / m)
    }

    private fun point(p: Picture, x: Double, y: Double): Int {
        val cx = x.coerceIn(0.0, p.w - 1.001); val cy = y.coerceIn(0.0, p.h - 1.001)
        val ix = floor(cx).toInt(); val iy = floor(cy).toInt()
        val fx = cx - ix; val fy = cy - iy
        val at = iy * p.w + ix
        val a = p.px[at]; val b = p.px[at + 1]; val c = p.px[at + p.w]; val d = p.px[at + p.w + 1]
        var o = 0
        var sh = 16
        while (sh >= 0) {
            val t = (a shr sh and 255) * (1 - fx) + (b shr sh and 255) * fx
            val q = (c shr sh and 255) * (1 - fx) + (d shr sh and 255) * fx
            o = o or ((t * (1 - fy) + q * fy).toInt() shl sh)
            sh -= 8
        }
        return o
    }

    @Synchronized override fun close() { pool.shutdown(); det.close(); rec.close() }

    companion object {
        private const val MAX_GROWTH = 3.0

        /** The list of letters inside the model's inference.yml. */
        fun dict(yml: String): List<String> {
            val out = ArrayList<String>()
            var on = false
            for (l in yml.lines()) {
                if (l.trim() == "character_dict:") { on = true; continue }
                if (!on) continue
                val t = l.trimStart(' ')
                if (!t.startsWith("- ") && t != "-") break
                val v = t.drop(2)
                out += when {
                    v.length >= 2 && v[0] == '\'' -> v.drop(1).dropLast(1).replace("''", "'")
                    v.length >= 2 && v[0] == '"' -> v.drop(1).dropLast(1).replace(Regex("\\\\u([0-9a-fA-F]{4})")) { it.groupValues[1].toInt(16).toChar().toString() }
                        .replace(Regex("\\\\x([0-9a-fA-F]{2})")) { it.groupValues[1].toInt(16).toChar().toString() }.replace("\\\"", "\"").replace("\\\\", "\\")
                    else -> v
                }
            }
            return out
        }
    }
}