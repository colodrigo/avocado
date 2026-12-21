package com.nutrigym.training

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Rounds to a step that can really be loaded (2.5 kg, 1 kg...). */
fun round(x: Double, step: Double): Double = if (step <= 0) x else Math.round(Math.round(x / step) * step * 1000) / 1000.0

/** One-repetition maximum. */
object OneRm {
    /** Share of the maximum that can be lifted 1, 2, 3... times. */
    private val SHARE = doubleArrayOf(1.0, .97, .94, .92, .89, .86, .83, .81, .78, .75, .73, .71, .70, .68, .67)
    /** With more repetitions than this the estimate says little. */
    const val MAX_REPS = 12

    fun share(reps: Int): Double = when {
        reps <= 1 -> 1.0
        reps <= SHARE.size -> SHARE[reps - 1]
        else -> (SHARE.last() - (reps - SHARE.size) * .012).coerceAtLeast(.35)
    }

    /** Null when the set does not allow an estimate. */
    fun of(kg: Double?, reps: Int?): Double? = if (kg == null || kg <= 0 || reps == null || reps !in 1..MAX_REPS) null else kg / share(reps)

    fun weightFor(max: Double, reps: Int) = max * share(reps)
}

/** The weight that counts in a set: with a lift of the own body, the body weight as well if it is known and wanted. */
fun load(kind: Kind, s: WorkSet, body: Double?): Double = when (kind) {
    Kind.WEIGHT_REPS -> s.kg ?: 0.0
    Kind.WEIGHTED -> (s.kg ?: 0.0) + (body ?: 0.0)
    Kind.ASSISTED -> if (body == null) 0.0 else (body - (s.kg ?: 0.0)).coerceAtLeast(0.0)
    Kind.REPS -> body ?: 0.0
    else -> 0.0
}

/** Kilograms times repetitions. Warm-ups do not count. */
fun volume(kind: Kind, s: WorkSet, body: Double? = null): Double =
    if (!s.done || s.type.light || !kind.reps) 0.0 else load(kind, s, body) * (s.reps ?: 0)

/** Plates for each side of the bar. */
object Plates {
    class Load(val side: List<Double>, val total: Double, val missing: Double)

    /** [pairs]: plate to number of pairs. The closest weight that does not go over the target, with the fewest plates. */
    fun load(target: Double, bar: Double, pairs: Map<Double, Int>): Load {
        val asked = Math.round((target - bar) / 2 * 1000)
        if (asked <= 0) return Load(emptyList(), bar, (target - bar).coerceAtLeast(0.0))
        val sizes = pairs.filter { it.value > 0 && it.key > 0 }.entries.sortedByDescending { it.key }.map { (it.key * 1000).roundToInt() to it.value }
        // best[w]: fewest plates that add up to exactly w. Weights are multiples of a small unit, so the table is tiny.
        // Nothing heavier than all the plates together, or a wrong number would fill the memory.
        val want = minOf(asked, sizes.sumOf { it.first.toLong() * it.second }).toInt()
        val unit = sizes.fold(0) { a, (s, _) -> gcd(a, s) }.coerceAtLeast(1)
        val n = want / unit
        val count = IntArray(n + 1) { Int.MAX_VALUE }
        val used = Array<IntArray?>(n + 1) { null }
        count[0] = 0
        used[0] = IntArray(sizes.size)
        sizes.forEachIndexed { i, (size, have) ->
            val step = size / unit
            for (w in n downTo 0) {
                // Going down, the smaller sums still belong to the previous plates.
                for (k in 1..have) {
                    val from = w - k * step
                    if (from < 0) break
                    val u = used[from] ?: continue
                    if (u[i] != 0 || count[from] + k > count[w]) continue
                    val next = u.copyOf().also { it[i] = k }
                    if (count[from] + k < count[w] || bigger(next, used[w]!!)) { count[w] = count[from] + k; used[w] = next }
                }
            }
        }
        val best = (n downTo 0).first { used[it] != null }
        val side = sizes.flatMapIndexed { i, (s, _) -> List(used[best]!![i]) { s / 1000.0 } }
        val total = bar + 2 * side.sum()
        return Load(side, total, round(target - total, .001))
    }

    private fun bigger(a: IntArray, b: IntArray): Boolean { for (i in a.indices) if (a[i] != b[i]) return a[i] > b[i]; return false }

    private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) abs(a) else gcd(b, a % b)
}

/** Light sets before the first hard one. */
fun warmup(work: Double, steps: List<WarmupStep>, gear: Gear, bar: Double, jump: Double? = null): List<WorkSet> {
    val barbell = gear == Gear.BARBELL
    val step = jump ?: if (barbell) 2.5 else if (gear == Gear.DUMBBELL) 1.0 else 2.5
    val out = ArrayList<WorkSet>()
    for (s in steps.sortedBy { it.percent }) {
        val kg = if (s.percent == 0) (if (barbell) bar else continue) else round(work * s.percent / 100, step).let { if (barbell) maxOf(it, bar) else it }
        if (kg <= 0 || kg >= work * .95) continue
        if (out.lastOrNull()?.kg == kg) continue
        out += WorkSet(SetType.WARMUP, kg = kg, reps = s.reps)
    }
    return out
}

/** What to lift today, from the last times. */
object Progression {
    enum class Why { MORE_WEIGHT, MORE_REPS, REPEAT, DELOAD, BACK }
    class Advice(val why: Why, val kg: Double, val reps: Int, val text: String)

    fun step(e: Exercise): Double = when {
        e.gear == Gear.DUMBBELL -> 2.0
        e.gear == Gear.KETTLEBELL -> 4.0
        e.gear == Gear.BARBELL && e.main.upper == false -> 5.0
        else -> 2.5
    }

    /**
     * Double progression: first add repetitions inside the range, and when every hard set reaches the top, add weight
     * and start again from the bottom. Two bad days in a row with the same weight: drop 10 %. After three weeks
     * without doing it: start 10 % lighter. [last]: when, and the sets done, the newest first.
     */
    fun advise(e: Exercise, low: Int, high: Int, last: List<Pair<Long, List<WorkSet>>>, now: Long, step: Double = step(e)): Advice? {
        if (e.kind != Kind.WEIGHT_REPS && e.kind != Kind.WEIGHTED && e.kind != Kind.ASSISTED) return null
        fun hard(l: List<WorkSet>) = l.filter { it.done && !it.type.light && it.type != SetType.DROP && it.reps != null && (it.kg != null || e.kind != Kind.WEIGHT_REPS) }
        val (at, sets) = last.firstOrNull() ?: return null
        val hard = hard(sets)
        if (hard.isEmpty()) return null
        val help = e.kind == Kind.ASSISTED
        val kg = if (help) hard.minOf { it.kg ?: 0.0 } else hard.maxOf { it.kg ?: 0.0 }
        val top = hard.filter { (it.kg ?: 0.0) == kg }
        val least = top.minOf { it.reps!! }
        fun lighter(text: String, why: Why): Advice? = if (help || kg <= 0) null else Advice(why, round(kg * .9, if (step < 2.5) 1.0 else 2.5), low, text)
        val days = (now - at) / 86_400_000
        if (days > 21) lighter(tr("Hace {0} días que no lo haces: vuelve con un 10 % menos", days), Why.BACK)?.let { return it }
        // A big jump for a small weight (10 to 12 kg dumbbells) asks for two more repetitions first.
        val goal = if (!help && kg > 0 && step / kg > .15) high + 2 else high
        if (least >= goal && top.size * 2 >= hard.size) {
            if (help) return if (kg <= 0) null else Advice(Why.MORE_WEIGHT, (kg - step).coerceAtLeast(0.0), low, tr("Completaste {0} × {1}: quita ayuda", top.size, least))
            return Advice(Why.MORE_WEIGHT, kg + step, low, tr("Completaste {0} × {1}: toca subir peso", top.size, least))
        }
        if (least < low) {
            val before = last.getOrNull(1)?.let { hard(it.second) }.orEmpty().filter { (it.kg ?: 0.0) == kg }
            if (before.isNotEmpty() && before.minOf { it.reps!! } < low)
                lighter(tr("Dos días sin llegar a {0} reps: baja un 10 % y vuelve a subir", low), Why.DELOAD)?.let { return it }
            return Advice(Why.REPEAT, kg, low, tr("Repite el peso hasta hacer {0} reps en todas las series", low))
        }
        return Advice(Why.MORE_REPS, kg, (least + 1).coerceAtMost(goal), tr("Mismo peso, busca una repetición más"))
    }
}
/** The language numbers are written in: English uses a decimal point and groups with commas. */
object Numbers { @Volatile var english = false }

/** 82.5 -> "82,5" ("82.5" in English); 80.0 -> "80". */
fun short(x: Double, decimals: Int = 2): String {
    val p = when (decimals) { 0 -> 1.0; 1 -> 10.0; else -> 100.0 }
    val r = Math.round(x * p) / p
    return if (r == floor(r) && abs(r) < 1e12) r.toLong().toString() else r.toBigDecimal().stripTrailingZeros().toPlainString().let { if (Numbers.english) it else it.replace('.', ',') }
}

/** 12345.6 -> "12.346". */
fun grouped(x: Double): String {
    val s = Math.round(abs(x)).toString().reversed().chunked(3).joinToString(if (Numbers.english) "," else ".").reversed()
    return if (x <= -.5) "-$s" else s
}

/** 3725 s -> "1 h 2 min"; 45 s -> "45 s". */
fun span(seconds: Long): String {
    val h = seconds / 3600
    val m = seconds % 3600 / 60
    return when {
        h > 0 && m > 0 -> "$h h $m min"
        h > 0 -> "$h h"
        m > 0 -> "$m min"
        else -> "$seconds s"
    }
}

/** 3725 -> "1:02:05"; 95 -> "1:35". */
fun clock(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    fun two(x: Long) = x.toString().padStart(2, '0')
    return if (s >= 3600) "${s / 3600}:${two(s % 3600 / 60)}:${two(s % 60)}" else "${s / 60}:${two(s % 60)}"
}

/** How long a list of sets will take, more or less: 40 s each plus its rest. */
fun estimate(items: List<Item>, rest: Int): Int = items.sumOf { i ->
    i.sets.sumOf { s -> (s.seconds ?: 40) + (if (s.type == SetType.WARMUP) 45 else i.rest ?: rest) }
}.let { (it / 60.0 / 5).roundToInt() * 5 }.coerceAtLeast(5)

object Units {
    const val LB = 0.45359237
    fun shown(kg: Double, pounds: Boolean) = if (pounds) Math.round(kg / LB * 100) / 100.0 else kg
    fun stored(x: Double, pounds: Boolean) = if (pounds) x * LB else x
}

/** The best set to show: the heaviest (the least help, when assisted), then the most reps, metres or seconds. */
fun bestSet(kind: Kind, sets: List<WorkSet>): WorkSet? = sets.filter { !it.type.light }.maxByOrNull { s ->
    val kg = (s.kg ?: 0.0).let { if (kind == Kind.ASSISTED) -it else it }
    kg * 1000 + (s.reps ?: 0) + (s.meters ?: 0.0) / 1000 + (s.seconds ?: 0) / 10000.0
}
