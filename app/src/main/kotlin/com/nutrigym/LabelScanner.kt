package com.nutrigym

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.nutrigym.label.LabelReader
import com.nutrigym.label.LabelResult
import com.nutrigym.label.OcrWord
import com.nutrigym.label.Picture
import com.nutrigym.label.Region
import com.nutrigym.paddle.PaddleOcr
import java.io.File
import kotlin.math.max

/** Runs the on-device OCR over a photo, several ways when needed. Call it off the main thread. */
class LabelScanner(private val context: Context) {
    /** A way of reading the photo once more. */
    sealed interface Step

    private val ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** The second engine. It takes a moment to load, so only with the first photo. */
    private val loaded = lazy { engine(4) }
    val paddle by loaded
    /** Frees the memory of the second engine, if it was loaded. */
    fun close() { if (loaded.isInitialized()) runCatching { paddle.close() } }

    fun engine(threads: Int): PaddleOcr {
        fun asset(name: String) = context.assets.open("paddle/$name").use { it.readBytes() }
        return PaddleOcr(asset("find.onnx"), asset("read.onnx"), PaddleOcr.dict(asset("read.yml").decodeToString()), threads)
    }

    /** The table, cut out and flattened, read by the second engine. */
    fun table(p: Picture, r: Region): List<OcrWord>? = p.cut(r, 40.0, 1.3)?.let { paddle.read(it, SIDE) }

    /** One row, already cut and enlarged. */
    fun strip(p: Picture): List<OcrWord> = paddle.read(p, max(p.w, p.h).coerceAtMost(1600))

    fun wide(p: Picture, r: Region): List<OcrWord>? = p.cut(r, 40.0, 3.0)?.let { paddle.read(it, 2200) }

    /** Both engines vote; PaddleOCR mistakes digits less often, so it counts double. */
    fun best(passes: List<Pair<String, List<OcrWord>>>): LabelResult =
        LabelReader.best(passes.map { it.second }, passes.map { if (it.first.startsWith("p") && it.first != "plain") 2.0 else 1.0 })

    /**
     * One way of preparing the photo. [scale] enlarges small print, [gain] above 0 evens the contrast
     * over zones of 1/[zones] of the photo. Text form, used by the bench: "name:scale:gain:zones".
     */
    class Pass(val name: String, val scale: Float, val gain: Int, val zones: Int) : Step {
        companion object {
            fun parse(s: String) = s.split(',').filter { it.isNotBlank() }.map { p ->
                val c = p.split(':')
                Pass(c[0], c[1].toFloat(), c[2].toInt(), c[3].toInt())
            }
        }
    }

    /** [thorough] makes every pass, so the library records them all; otherwise it stops when the label is clear. */
    fun passes(photo: Bitmap, extra: List<Pass>? = null, thorough: Boolean = false): List<Pair<String, List<OcrWord>>> {
        val out = ArrayList<Pair<String, List<OcrWord>>>()
        fun run(name: String, b: Bitmap): LabelResult {
            val w = words(b)
            out += name to w
            return LabelReader.read(w)
        }
        val first = run("plain", photo)
        // One reading that adds up may still be wrong: several have to agree before stopping.
        fun clear() = !thorough && out.size >= ENOUGH && good(best(out))

        var upright = photo
        var seen = out[0].second
        if (first.values.size < 4) {
            var best = first.score
            for (d in listOf(90, 270, 180)) {
                val r = rotate(photo, d)
                val s = run("turn$d", r).score
                if (s > best) {
                    best = s
                    upright = r
                    seen = out.last().second
                }
            }
        }
        if (extra != null) {
            for (p in extra) run(p.name, prepare(upright, p))
            return out
        }
        val region = Region.find(seen)
        val picture = picture(upright)
        // The second engine reads the table as the first one found it; on the whole photo when that is not enough.
        if (region != null) table(picture, region)?.let { out += "p4" to it }
        var whole = false
        fun wide() {
            whole = true
            val w = paddle.read(picture, SIDE)
            out += "p1" to w
            if (region == null) Region.find(w)?.let { table(picture, it) }?.let { out += "p3" to it }
        }
        if (region == null) wide()
        for (step in STEPS) {
            when (step) {
                is Pass -> run(step.name, prepare(upright, step))
                is Cut -> {
                    val cut = picture.cut(region ?: continue, step.letter, step.stretch) ?: continue
                    run(step.name, bitmap(if (step.even) cut.even(55.0, 14) else if (step.sharp) cut.sharp() else cut))
                }
            }
            if (clear()) return out
            if (!whole) {
                wide()
                if (clear()) return out
            }
        }
        if (!whole) wide()
        return out
    }
    /** The nutrition table cut out of the photo, straight and flat, at another letter size. */
    private class Cut(val name: String, val letter: Double, val stretch: Double, val even: Boolean = false, val sharp: Boolean = false) : Step

    fun picture(b: Bitmap) = Picture(b.width, b.height, IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) })

    private fun bitmap(p: Picture): Bitmap =
        Bitmap.createBitmap(IntArray(p.px.size) { p.px[it] or (255 shl 24) }, p.w, p.h, Bitmap.Config.ARGB_8888)

    /** Only the OCR, on the image as it comes. */
    fun raw(b: Bitmap) = listOf("plain" to words(b))

    private fun prepare(b: Bitmap, p: Pass): Bitmap {
        val k = minOf(p.scale, MAX_ENLARGED / max(b.width, b.height))
        val big = if (k > 1.05f) Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true) else b
        return if (p.gain > 0) bitmap(picture(big).even(p.gain.toDouble(), p.zones)) else big
    }
    fun good(r: LabelResult) = r.complete && r.consistent == true && r.doubtful.isEmpty()

    fun words(b: Bitmap): List<OcrWord> {
        val text = Tasks.await(ocr.process(InputImage.fromBitmap(b, 0)))
        val out = ArrayList<OcrWord>()
        var line = 0
        for (block in text.textBlocks) for (l in block.lines) {
            for (e in l.elements) {
                val c = e.cornerPoints ?: continue
                out += OcrWord(e.text, FloatArray(8) { i -> (if (i % 2 == 0) c[i / 2].x else c[i / 2].y).toFloat() }, line)
            }
            line++
        }
        return out
    }

    private fun rotate(b: Bitmap, degrees: Int): Bitmap =
        Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)

    companion object {
        private const val MAX_SIDE = 2600
        private const val MAX_ENLARGED = 4000f
        val EXTRA = Pass.parse("contrast:1.6:55:28,x2:2:0:0,soft:2:38:14,x3:3:0:0")
        private const val ENOUGH = 3
        private const val SIDE = 1280
        private fun whole(s: String) = Pass.parse(s).single()

        /** Same names, settings and order as the bench ("-Dapp"), so its score is that of the app. */
        private val STEPS: List<Step> = listOf(
            Cut("cD", 28.0, 1.0), Cut("cJ", 24.0, 2.0), Cut("cG", 28.0, 1.5), Cut("cR", 40.0, 1.5),
        )
        /** Loads a photo the right way up and no larger than the OCR benefits from. */
        fun load(f: File, maxSide: Int = MAX_SIDE): Bitmap? {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            if (o.outWidth <= 0) return null
            val side = max(o.outWidth, o.outHeight)
            o.inJustDecodeBounds = false
            o.inSampleSize = Integer.highestOneBit(max(1, side / maxSide))
            val b = BitmapFactory.decodeFile(f.path, o) ?: return null
            val m = Matrix()
            val k = maxSide.toFloat() / max(b.width, b.height)
            if (k < 1f) m.postScale(k, k)
            // Some photos carry damaged camera data: they are read as they come.
            m.postRotate(runCatching { ExifInterface(f.path).rotationDegrees.toFloat() }.getOrDefault(0f))
            return if (m.isIdentity) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        }
    }
}
