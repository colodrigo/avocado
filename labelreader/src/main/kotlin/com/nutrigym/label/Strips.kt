package com.nutrigym.label

import kotlin.math.abs
import kotlin.math.max

/**
 * Only the rows with a doubtful value, read again larger. The rest of the table (headings, columns, names) is the one
 * already read in the same frame, with the words of those rows changed for the new ones.
 */
object Strips {
    private const val LETTER = 56.0
    private const val STRETCH = 1.3
    /** More doubtful rows than this and the whole table is worth reading again. */
    const val MOST = 3

    /** The rows of [words] that name one of [which], or null when any of them is not there. */
    private fun rows(words: List<OcrWord>, which: Set<Nutrient>): Pair<List<Row>, Region>? {
        val r = Region.find(words) ?: return null
        val rows = Layout.straighten(words).first.filter { it.y in r.y0..r.y1 }
        val out = which.map { n ->
            rows.firstOrNull { row -> row.words.any { w -> w.text.any { it.isLetter() } && Lexicon.tag(w.text).let { t -> t != null && if (n == Nutrient.KCAL) t == Tag.ENERGY else t == n.tag || n == Nutrient.SALT && t == Tag.SODIUM } } } ?: return null
        }
        return out.distinct() to r
    }

    /** [read] is the careful engine. Null when the rows cannot be told apart in this frame. */
    fun again(p: Picture, words: List<OcrWord>, which: Set<Nutrient>, read: (Picture) -> List<OcrWord>): List<OcrWord>? {
        if (which.isEmpty() || which.size > MOST) return null
        val (rows, all) = rows(words, which) ?: return null
        val out = ArrayList<OcrWord>()
        val gone = ArrayList<Pair<Region, Row>>()
        rows.forEachIndexed { i, row ->
            val h = max(row.h, all.letter)
            val r = Region(all.frame, all.x0, row.y - 1.6 * h, all.x1, row.y + 1.6 * h, h)
            val k = p.scale(r, LETTER, STRETCH)
            val fresh = p.cut(r, LETTER, STRETCH)?.let(read) ?: return null
            // The strip shows a bit of the rows above and below: only its middle counts.
            val mine = fresh.filter { w -> abs(r.y0 + (w.corners[1] + w.corners[3] + w.corners[5] + w.corners[7]) / 4 / k - row.y) < 0.6 * h }
            if (mine.none { w -> w.text.any { it.isDigit() } }) return null
            gone += r to row
            out += mine.map { w ->
                OcrWord(w.text, FloatArray(8).also { c ->
                    for (j in 0..3) { val q = r.frame.toPhoto(r.x0 + w.corners[2 * j] / k / STRETCH, r.y0 + w.corners[2 * j + 1] / k); c[2 * j] = q[0].toFloat(); c[2 * j + 1] = q[1].toFloat() }
                }, (i + 1) * 10000 + w.line, w.marks)
            }
        }
        // The old words of those rows: the ones that fall where the new ones are.
        val kept = words.filter { w -> out.none { o -> overlap(w, o) } && gone.none { (_, row) -> row.words.any { it.text == w.text && near(w, it, all) } } }
        return kept + out
    }

    private fun box(w: OcrWord) = w.corners.let { c -> doubleArrayOf(minOf(c[0], c[2], c[4], c[6]).toDouble(), minOf(c[1], c[3], c[5], c[7]).toDouble(), maxOf(c[0], c[2], c[4], c[6]).toDouble(), maxOf(c[1], c[3], c[5], c[7]).toDouble()) }
    private fun overlap(a: OcrWord, b: OcrWord): Boolean {
        val p = box(a); val q = box(b)
        val x = minOf(p[2], q[2]) - max(p[0], q[0]); val y = minOf(p[3], q[3]) - max(p[1], q[1])
        return x > 0 && y > 0 && x * y > 0.4 * minOf((p[2] - p[0]) * (p[3] - p[1]), (q[2] - q[0]) * (q[3] - q[1]))
    }
    /** [w] is the word [f] of the straightened page. */
    private fun near(w: OcrWord, f: FlatWord, r: Region): Boolean {
        val q = r.frame.toPhoto((f.x0 + f.x1) / 2, f.y)
        val b = box(w)
        return q[0] in b[0]..b[2] && q[1] in b[1]..b[3]
    }
}