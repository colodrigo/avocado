package com.nutrigym.label

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Joins what was read in several views of a round pack, as it turns before the camera: the names on one side, the
 * amounts round the corner. It is done with the words, not the pixels: the ones seen in two views say how both fit.
 * Every row of one view has to fall on a row of the other, or there is no join: a table moved by one row would give
 * wrong values that look right.
 */
object Stitch {
    /** [row] is its place among the rows of the view, from top to bottom. [edge]: 0 in the middle of its view, 1 where the pack turns away. */
    private class Word(val text: String, val x0: Double, val x1: Double, val y: Double, val h: Double, val marks: List<Mark?>?, val row: Int, val edge: Double) {
        val x get() = (x0 + x1) / 2
    }
    /** The widest reading that the views give together, and how many of them it took. Null when no two fit. */
    fun join(views: List<List<OcrWord>>): Pair<List<OcrWord>, Int>? = joined(views)?.first

    /** As [join], and which of the views it took (their places in [views]). */
    fun joined(views: List<List<OcrWord>>): Pair<Pair<List<OcrWord>, Int>, Set<Int>>? {
        val all = views.mapIndexed { i, v -> i to flat(v) }.filter { it.second.size >= 6 }
        if (all.size < 2) return null
        var best: Triple<List<Word>, Int, Set<Int>>? = null
        for (start in all) {
            var sum = start.second
            var n = 1
            val used = mutableSetOf(start.first)
            val left = all.filter { it !== start }.toMutableList()
            while (true) {
                val next = left.firstNotNullOfOrNull { v -> fit(sum, v.second)?.let { v to it } } ?: break
                left -= next.first
                used += next.first.first
                sum = merge(sum, next.second)
                n++
            }
            if (n > 1 && (best == null || n > best.second || n == best.second && sum.size > best.first.size)) best = Triple(sum, n, used)
        }
        // Layout wants the words of each line from left to right.
        return best?.let { (w, n, used) -> (w.sortedWith(compareBy({ it.row }, { it.x0 })).map(::plain) to n) to used }
    }

    private fun flat(words: List<OcrWord>): List<Word> {
        val rows = Layout.rows(words)
        if (rows.isEmpty()) return emptyList()
        val x0 = rows.minOf { r -> r.words.minOf { it.x0 } }; val x1 = rows.maxOf { r -> r.words.maxOf { it.x1 } }
        val half = max(1.0, (x1 - x0) / 2)
        return rows.flatMapIndexed { i, r -> r.words.map { w -> Word(w.text, w.x0, w.x1, r.y, w.h, w.marks, i, abs((w.x0 + w.x1) / 2 - (x0 + x1) / 2) / half) } }
    }

    private fun name(w: Word) = Lexicon.normalize(w.text).filter { it.isLetter() }.takeIf { it.length >= 4 && w.text.none { c -> c.isDigit() } }
    private val AMOUNT = Regex("\\d+(?:[.,]\\d+)?")
    private fun amount(w: Word) = AMOUNT.find(w.text)?.value?.replace(',', '.')?.takeIf { v -> v.count { it.isDigit() } >= 2 }

    /** The same word in both views, also when the edge ate a piece of it ("icares", "azúcares"). Only those that cannot be taken for another. */
    private fun shared(a: List<Word>, b: List<Word>): List<Pair<Word, Word>> {
        val out = ArrayList<Pair<Word, Word>>()
        val na = a.groupBy(::amount).filterKeys { it != null }; val nb = b.groupBy(::amount).filterKeys { it != null }
        for ((k, l) in nb) if (l.size == 1) na[k]?.singleOrNull()?.let { out += it to l[0] }
        val wa = a.mapNotNull { w -> name(w)?.let { it to w } }; val wb = b.mapNotNull { w -> name(w)?.let { it to w } }
        fun same(p: String, q: String) = p == q || min(p.length, q.length) >= 5 && (p.commonSuffixWith(q).length >= min(p.length, q.length) - 1 || p.commonPrefixWith(q).length >= min(p.length, q.length) - 1)
        for ((k, w) in wb) {
            val u = wa.filter { same(it.first, k) }.singleOrNull() ?: continue
            if (wb.count { same(it.first, u.first) } == 1) out += u.second to w
        }
        return out
    }

    /** [b] placed over [a]: its words with the row of [a] each belongs to, or null. */
    private fun fit(a: List<Word>, b: List<Word>): List<Word>? {
        val pairs = shared(a, b)
        if (pairs.size < SHARED) return null
        var best: List<Pair<Word, Word>> = emptyList()
        var scale = 1.0; var dy = 0.0; var dx = 0.0
        for (i in pairs.indices) for (j in i + 1 until pairs.size) {
            val (p, q) = pairs[i]; val (r, s) = pairs[j]
            if (abs(s.y - q.y) < 2 * q.h) continue
            val k = (r.y - p.y) / (s.y - q.y)
            if (k !in 0.6..1.7) continue
            val t = p.y - k * q.y
            val ok = pairs.filter { (u, v) -> abs(k * v.y + t - u.y) < NEAR * u.h }
            // The pack is round: across, the words only have to be more or less in place.
            val m = ok.map { (u, v) -> u.x - k * v.x }.sorted().let { it[it.size / 2] }
            val fine = ok.filter { (u, v) -> abs(k * v.x + m - u.x) < 6 * u.h }
            if (fine.size > best.size) { best = fine; scale = k; dy = t; dx = m }
        }
        val link = best.groupBy({ it.second.row }, { it.first.row })
        // Rows have to pair off one to one and in order.
        if (best.size < SHARED || link.size < ROWS || best.size <= 0.75 * pairs.size || link.values.any { it.distinct().size > 1 }) return null
        val known = link.map { (r, l) -> r to l[0] }.sortedBy { it.first }
        if (known.zipWithNext().any { (p, q) -> q.second <= p.second }) return null
        val ya = a.groupBy { it.row }.mapValues { it.value[0].y }; val yb = b.groupBy { it.row }.mapValues { it.value[0].y }
        val used = known.associate { it.first to it.second }.toMutableMap()
        // The rest of the rows go between their neighbours, moved as much as the nearest known ones.
        val place = HashMap<Int, Double>()
        for ((r, y) in yb) {
            val up = known.lastOrNull { it.first <= r }; val down = known.firstOrNull { it.first >= r }
            fun off(k: Pair<Int, Int>) = ya.getValue(k.second) - (yb.getValue(k.first) * scale + dy)
            val move = if (up != null && down != null && up != down) { val q = (y - yb.getValue(up.first)) / (yb.getValue(down.first) - yb.getValue(up.first)); off(up) * (1 - q) + off(down) * q } else off(up ?: down!!)
            place[r] = y * scale + dy + move
        }
        for ((r, y) in place.entries.sortedBy { it.key }) if (r !in used) {
            val near = ya.entries.minByOrNull { abs(it.value - y) }!!
            val h = b.first { it.row == r }.h * scale
            if (abs(near.value - y) < 0.5 * h && near.key !in used.values) used[r] = near.key
            // Neither on a row nor clearly between two: not to be trusted.
            else if (abs(near.value - y) < 0.75 * h) return null
        }
        val fresh = (a.maxOf { it.row } + 1)
        return b.map { w -> val to = used[w.row]; Word(w.text, w.x0 * scale + dx, w.x1 * scale + dx, to?.let { ya.getValue(it) } ?: place.getValue(w.row), w.h * scale, w.marks, to ?: (fresh + w.row), w.edge) }
    }

    /** Where both views see the same place, the word that was nearer the middle of its own. */
    private fun merge(a: List<Word>, b: List<Word>): List<Word> {
        fun hit(p: Word, q: Word) = p.row == q.row && min(p.x1, q.x1) - max(p.x0, q.x0) > 0.3 * min(p.x1 - p.x0, q.x1 - q.x0)
        val gone = HashSet<Word>()
        val more = b.filter { w ->
            val old = a.filter { hit(it, w) }
            val wins = old.isNotEmpty() && old.all { it.edge > w.edge + 0.1 }
            if (wins) gone += old
            old.isEmpty() || wins
        }
        val all = a.filter { it !in gone } + more
        val order = all.groupBy { it.row }.entries.sortedBy { it.value[0].y }.withIndex().associate { (i, e) -> e.key to i }
        return all.map { w -> Word(w.text, w.x0, w.x1, w.y, w.h, w.marks, order.getValue(w.row), w.edge) }
    }

    private fun plain(w: Word): OcrWord {
        val x0 = w.x0.toFloat(); val x1 = w.x1.toFloat(); val y0 = (w.y - w.h / 2).toFloat(); val y1 = (w.y + w.h / 2).toFloat()
        return OcrWord(w.text, floatArrayOf(x0, y0, x1, y0, x1, y1, x0, y1), w.row, w.marks?.takeIf { l -> l.all { it != null } }?.map { it!! })
    }

    private const val SHARED = 4
    private const val ROWS = 3
    private const val NEAR = 0.6
}
/** The help of [Stitch] during a scan: believed only when two different sets of views say the same, and always to be checked by the user. */
class Turning {
    private val views = ArrayList<List<OcrWord>>()
    private var last: Map<Nutrient, Double>? = null
    // The views of the last join: the same join again, when a new view fits nowhere, is not a second opinion.
    private var lastViews: Set<List<OcrWord>>? = null
    /** The whole label, once there is one. */
    @Volatile var result: LabelResult? = null
        private set

    /** After each careful reading. [plain] is what the scan knows without joining anything. */
    fun add(words: List<OcrWord>, plain: LabelResult) {
        views += words
        if (views.size > 8) views.removeAt(0)
        if (views.size < 2 || plain.complete && plain.consistent != false) return
        val (joined, used) = Stitch.joined(views) ?: return
        val (all, n) = joined
        val r = LabelReader.read(all)
        if (!r.complete || r.consistent != true) return
        val these = used.map { views[it] }.toSet()
        if (r.values == last && these != lastViews) result = LabelResult(r.values, r.values.keys, true, r.score, r.rows, r.portion, n)
        last = r.values; lastViews = these
    }
}