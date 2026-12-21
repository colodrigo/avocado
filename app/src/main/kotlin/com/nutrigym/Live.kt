package com.nutrigym

import com.nutrigym.training.tr

import android.graphics.Bitmap
import com.nutrigym.label.LabelReader
import com.nutrigym.label.LabelResult
import com.nutrigym.label.Nutrient
import com.nutrigym.label.OcrWord
import com.nutrigym.label.Picture
import com.nutrigym.label.Region
import com.nutrigym.label.Settled
import com.nutrigym.label.Strips
import com.nutrigym.label.Turning
import com.nutrigym.label.sharpness

/**
 * One scan with the camera: many frames of the same label vote on every value. ML Kit is quick and reads every
 * frame; PaddleOCR is slower and reads the table of the good ones. It ends when both agree and the sum adds up.
 */
class Live(private val scanner: LabelScanner) {
    private class Pass(val name: String, val words: List<OcrWord>, val score: Double)

    private val google = ArrayList<Pass>()
    private val paddle = ArrayList<Pass>()
    private var count = 0
    private var studied = 0

    /** Everything read, for the log. */
    val all = ArrayList<Pair<String, List<OcrWord>>>()
    val log = StringBuilder()
    private val start = System.currentTimeMillis()
    val elapsed get() = System.currentTimeMillis() - start

    /** [text]: words read in the frame, also when there is no table among them. */
    class Look(val region: Region?, val advice: Advice, val text: List<OcrWord>)
    enum class Advice(private val text0: String) {
        AIM("Apunta a la información nutricional"),
        SEARCH("Buscando los datos en el texto… mantén el móvil quieto"),
        CLOSER("Acércate un poco"),
        NUMBERS("Veo la tabla pero no los números: gira el envase despacio"),
        CUT("Aléjate un poco: la tabla se corta"),
        HOLD("Leyendo… mantén el móvil quieto"),
        TILT("Si hay brillos, inclina un poco el envase"); val text get() = tr(text0)
    }

    /** The quick look at every frame: where the table is and what to tell the user. */
    fun look(b: Bitmap): Look {
        val words = scanner.words(b)
        val region = Region.find(words)
        if (region == null) {
            note("sin tabla (${words.size} palabras)")
            if (words.size < if (round) TEXT / 2 else TEXT) return Look(null, Advice.AIM, words)
            synchronized(this) { if (others.size < 12) others += "s${++count}" to words }
            return Look(null, Advice.SEARCH, words)
        }
        add(google, "g", words, MAX_GOOGLE)
        // Round packs: the names on this side, the amounts round the corner.
        val blind = LabelReader.read(words).values.size < 3
        if (blind) round = true
        val inner = corners(region, 3.0)
        val cut = inner.any { it[0] < -0.01 * b.width || it[1] < -0.01 * b.height || it[0] > 1.01 * b.width || it[1] > 1.01 * b.height }
        val advice = if (region.letter < SMALL) Advice.CLOSER else if (blind) Advice.NUMBERS else if (cut) Advice.CUT else if (elapsed > 7000) Advice.TILT else Advice.HOLD
        note("tabla, letra ${region.letter.toInt()} px, $advice")
        return Look(region, advice, words)
    }

    /** The names were seen without their amounts: they may be round the corner. */
    @Volatile private var round = false
    private val turning = Turning()
    private fun turned(words: List<OcrWord>) {
        val before = turning.result
        turning.add(words, plain())
        turning.result?.let { if (it !== before) note("unidas ${it.joined} vistas: ${line(it)}") }
    }

    /**
     * A photo with all the points of the camera, for small print. The quick engine finds the table in a reduced copy
     * and the careful one reads it from the large one. One reading more, as the others.
     */
    fun still(b: Bitmap): Boolean {
        val k = 2560f / maxOf(b.width, b.height)
        val small = if (k < 1) Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true) else b
        val seen = scanner.words(small)
        val region = Region.find(seen)
        if (region == null) { note("foto ${b.width}x${b.height}: sin tabla"); return false }
        val c = corners(region, -2.0)
        val q = b.width / small.width.toDouble()
        val x0 = (c.minOf { it[0] } * q).toInt().coerceIn(0, b.width - 64); val x1 = (c.maxOf { it[0] } * q).toInt().coerceIn(x0 + 64, b.width)
        val y0 = (c.minOf { it[1] } * q).toInt().coerceIn(0, b.height - 64); val y1 = (c.maxOf { it[1] } * q).toInt().coerceIn(y0 + 64, b.height)
        val part = Picture(x1 - x0, y1 - y0, IntArray((x1 - x0) * (y1 - y0)).also { b.getPixels(it, 0, x1 - x0, x0, y0, x1 - x0, y1 - y0) })
        val placed = seen.map { w -> OcrWord(w.text, FloatArray(8) { i -> (w.corners[i] * q - if (i % 2 == 0) x0 else y0).toFloat() }, w.line) }
        val r = Region.find(placed) ?: return false
        note("foto ${b.width}x${b.height}: letra ${r.letter.toInt()} px")
        val words = scanner.table(part, r) ?: return false
        add(paddle, "p", words, MAX_PADDLE)
        turned(words)
        return true
    }

    private val others = ArrayList<Pair<String, List<OcrWord>>>()
    /** What the careful engine read where there is no table: spirits print their energy without naming it. */
    private val searched = ArrayList<List<OcrWord>>()

    /**
     * There is text but the quick engine sees no table in it: small print, a paragraph. The careful one reads all
     * the text, and once more only the part with the nutrients.
     */
    fun search(p: Picture, text: List<OcrWord>): Boolean {
        val xs = text.flatMap { w -> listOf(w.corners[0], w.corners[2], w.corners[4], w.corners[6]) }.sorted()
        val ys = text.flatMap { w -> listOf(w.corners[1], w.corners[3], w.corners[5], w.corners[7]) }.sorted()
        // Without the odd word far from the rest.
        fun at(l: List<Float>, q: Double) = l[((l.size - 1) * q).toInt()].toInt()
        val mx = p.w / 12; val my = p.h / 16
        val x0 = (at(xs, 0.03) - mx).coerceIn(0, p.w - 64); val x1 = (at(xs, 0.97) + mx).coerceIn(x0 + 64, p.w)
        val y0 = (at(ys, 0.03) - my).coerceIn(0, p.h - 64); val y1 = (at(ys, 0.97) + my).coerceIn(y0 + 64, p.h)
        val part = Picture(x1 - x0, y1 - y0, IntArray((x1 - x0) * (y1 - y0)) { p.px[(y0 + it / (x1 - x0)) * p.w + x0 + it % (x1 - x0)] })
        val words = scanner.paddle.read(part, 1920)
        val region = Region.find(words)
        note("busca en ${part.w}x${part.h}: ${words.size} palabras, ${if (region == null) "nada" else "tabla, letra ${region.letter.toInt()} px"}")
        if (region == null) {
            synchronized(this) { if (others.size < 18) others += "q${++count}" to words; searched += words }
            if (round) turned(words)
            return false
        }
        add(paddle, "p", words, MAX_PADDLE)
        scanner.table(part, region)?.let { add(paddle, "p", it, MAX_PADDLE); turned(it) }
        return true
    }

    /** Everything read, also where no table was found, for the log. */
    fun everything() = synchronized(this) { all + others }

    /** The careful reading of one frame. False when there was nothing to cut. */
    fun study(p: Picture, look: Look): Boolean {
        val r = look.region ?: return false
        if (again(p, look)) return true
        // Still here after a few readings: narrow letters that touch come apart when widened.
        val wide = synchronized(this) { ++studied } > 3 && studied % 2 == 0
        val words = (if (wide) scanner.wide(p, r) else scanner.table(p, r)) ?: return false
        add(paddle, "p", words, MAX_PADDLE)
        turned(words)
        return true
    }

    private val rows = ArrayList<Pass>()
    private var alone = false

    /** When all but a few values are clear only their rows are read again, larger: every second time, the whole table in between. */
    private fun again(p: Picture, look: Look): Boolean {
        if (synchronized(this) { paddle.size } < 2 || alone) { alone = false; return false }
        val r = result()
        if (!r.complete || r.doubtful.isEmpty() || r.doubtful.size > Strips.MOST) return false
        val words = Strips.again(p, look.text, r.doubtful) { scanner.strip(it) } ?: return false
        alone = true
        add(rows, "z", words, MAX_ROWS)
        note("solo ${r.doubtful.joinToString(" ")}")
        return true
    }

    private fun add(to: ArrayList<Pass>, kind: String, words: List<OcrWord>, most: Int) {
        val r = LabelReader.read(words)
        synchronized(this) {
            val name = "$kind${++count}"
            all += name to words
            to += Pass(name, words, r.score)
            // The worst reading goes: a blurred frame should not vote for long.
            if (to.size > most) to.remove(to.minByOrNull { it.score }!!)
        }
        note("$kind$count ${"%.1f".format(r.score)} ${r.consistent} ${line(r)}")
    }

    fun note(s: String) = synchronized(log) { log.append("$elapsed ms  $s\n") }

    fun used() = synchronized(this) { (google + rows + paddle).map { it.name to it.words } }

    private fun plain(): LabelResult = only() ?: scanner.best(used())

    /** The views of a round pack joined count only when no single one, nor all voting, gives the whole label. */
    fun result(): LabelResult = plain().let { r -> if (r.complete && r.consistent != false || r.values.size == 1 && r.doubtful.isEmpty()) r else turning.result ?: r }

    /** Beer: nothing but the energy. Not before giving the rest of the label a chance to appear. */
    private fun only() = if (elapsed < 4000) null else LabelReader.onlyEnergy(synchronized(this) { paddle.map { it.words } + searched })

    private val settled = Settled()
    /** To be asked once after each careful reading: nothing left to check, or reading more changes nothing and the user has to look. */
    fun over(r: LabelResult): Boolean { val same = settled.add(r); return done(r) || r.joined > 0 || same && synchronized(this) { paddle.size >= 3 } }

    /** Enough evidence to stop by itself: several frames, both engines, nothing left to check. */
    fun done(r: LabelResult) = synchronized(this) { paddle.size >= 2 && all.size >= 4 } && scanner.good(r) || r.values.size == 1 && r.doubtful.isEmpty()

    companion object {
        private const val MAX_GOOGLE = 6
        private const val MAX_PADDLE = 5
        private const val MAX_ROWS = 3
        /** Letters shorter than this are read badly. */
        private const val SMALL = 15.0
        /** Fewer words than this in a frame are not worth a careful search. */
        private const val TEXT = 15

        fun line(r: LabelResult) = Nutrient.entries.joinToString(" ") { n -> (r.values[n]?.toString() ?: "-") + if (n in r.doubtful) "?" else "" }

        /** How crisp the table is in this frame; some lines of it are enough. */
        fun crisp(b: Bitmap, r: Region?): Double {
            val c = r?.let { corners(it, 0.0) }
            val x0 = (c?.minOf { it[0] } ?: (b.width * 0.15)).toInt().coerceIn(0, b.width - 64); val x1 = (c?.maxOf { it[0] } ?: (b.width * 0.85)).toInt().coerceIn(x0 + 64, b.width)
            val y0 = (c?.minOf { it[1] } ?: (b.height * 0.15)).toInt().coerceIn(0, b.height - 64); val y1 = (c?.maxOf { it[1] } ?: (b.height * 0.85)).toInt().coerceIn(y0 + 64, b.height)
            return sharpness(List(48) { i -> IntArray(x1 - x0).also { b.getPixels(it, 0, x1 - x0, x0, y0 + (y1 - y0 - 1) * i / 47, x1 - x0, 1) } })
        }

        /** The corners of the table on the photo, [less] letters inside the margin. */
        fun corners(r: Region, less: Double): List<DoubleArray> {
            val d = less * r.letter
            return listOf(r.frame.toPhoto(r.x0 + r.letter, r.y0 + d), r.frame.toPhoto(r.x1 - r.letter, r.y0 + d),
                r.frame.toPhoto(r.x1 - r.letter, r.y1 - d), r.frame.toPhoto(r.x0 + r.letter, r.y1 - d))
        }
    }
}