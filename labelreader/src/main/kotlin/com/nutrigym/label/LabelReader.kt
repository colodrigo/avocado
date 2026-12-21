package com.nutrigym.label

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class Nutrient(internal val tag: Tag?) {
    KCAL(null), FAT(Tag.FAT), SAT(Tag.SAT), CARB(Tag.CARB), SUGAR(Tag.SUGAR),
    FIBER(Tag.FIBER), PROTEIN(Tag.PROTEIN), SALT(Tag.SALT)
}

/** Values per 100 g or 100 ml. [doubtful] are the ones the app should ask the user to check. */
class LabelResult(
    val values: Map<Nutrient, Double>,
    val doubtful: Set<Nutrient>,
    /** kcal agree with the macros (or cannot be compared: null). */
    val consistent: Boolean?,
    val score: Double,
    val rows: List<String>,
    /** Grams or ml of the serving, when the label only gives the values of one: they have been turned into those of 100. */
    val portion: Double? = null,
    /** Views of a round pack joined to get it whole; 0 when one was enough. */
    val joined: Int = 0,
) {
    /** The seven values every EU label must carry. */
    val complete get() = MANDATORY.all { it in values }

    companion object {
        val MANDATORY = listOf(Nutrient.KCAL, Nutrient.FAT, Nutrient.SAT, Nutrient.CARB, Nutrient.SUGAR, Nutrient.PROTEIN, Nutrient.SALT)
    }
}

/**
 * Turns OCR words into nutrition values with rules and arithmetic only.
 *
 * Every OCR pass is read in two ways (by rows, and by matching the column of names with each column of
 * numbers). Each way gives candidates with a cost: 0 for what was read as is, more for each repair
 * ("159" for "15 g"). The cheapest combination that also adds up wins.
 */
object LabelReader {

    private class Num(
        val raw: String, val unit: String?, val weakUnit: String?,
        val x: Double, val y: Double, val h: Double,
        /** Narrow digits that touch: "23 g" comes out as "Bg". Only the sum can tell which number it is. */
        val touching: Boolean = false,
        /** What the engine thought of each character of [raw]; null when it does not say. */
        val marks: List<Mark?>? = null,
    ) {
        val value = parse(raw) ?: -1.0
    }

    private sealed interface Tok
    private class Label(val tag: Tag, val x0: Double, val y: Double, val h: Double) : Tok
    private class Number(val n: Num) : Tok

    private class Cand(val v: Double, val cost: Double, val comma: Boolean = false, val src: Num? = null)
    private class Reading(val pass: Int, val cands: Map<Nutrient, List<Cand>>, val result: LabelResult, val bias: Double, val polyols: Boolean)

    private fun Reading.less(x: Double) = Reading(pass, cands, result.let { LabelResult(it.values, it.doubtful, it.consistent, it.score - x, it.rows) }, bias, polyols)

    /** Whether the "100 g" heading was read; null when there is a single column and it does not matter. */
    private fun heading(words: List<OcrWord>): Boolean? {
        val rows = Layout.rows(words)
        if (anchors(rows).isNotEmpty()) return true
        val two = rows.count { r -> tokens(r).let { t -> t.any { it is Label && it.tag in WANTED } && t.count { it is Number && it.n.unit != "%" && isAmount(it.n) } >= 2 } }
        return if (two >= 3) false else null
    }

    fun read(words: List<OcrWord>): LabelResult = best(listOf(words))

    /**
     * Several OCR passes of the same photo (enlarged, contrast...) vote on every value. The cost of a value
     * is its average over the passes that saw that nutrient, so one odd reading cannot win alone.
     */
    fun best(passes: List<List<OcrWord>>, trust: List<Double>? = null): LabelResult = vote(passes, trust).let { r -> portion(passes)?.let { per100(r, it) } ?: r }

    /** "Porção de 30 g" on a label that never says 100 g, as the old ones of Brazil. */
    private fun portion(passes: List<List<OcrWord>>): Double? {
        val seen = ArrayList<Double>()
        for (p in passes) {
            val rows = Layout.rows(p)
            if (rows.any { r -> HUNDRED.containsMatchIn(Lexicon.normalize(r.toString())) }) return null
            for (r in rows) {
                val w = r.words
                val i = w.indices.firstOrNull { k -> Lexicon.tag(w[k].text) == Tag.SERVING } ?: continue
                val m = AMOUNT.find(w.drop(i).joinToString(" ") { it.text }) ?: continue
                m.groupValues[1].replace(',', '.').toDoubleOrNull()?.takeIf { it in 2.0..500.0 }?.let { seen += it }
                break
            }
        }
        return seen.groupingBy { it }.eachCount().maxByOrNull { it.value }?.takeIf { it.value * 2 > seen.size }?.key
    }
    private val HUNDRED = Regex("(?<![\\d.,])1[0o]{2}\\s?(?:g|ml|mi|m1|q)?(?![\\d.,]|\\s?%|\\s?(?:[kK]?[cC][aA][lL]|[kK]\\s?[jJ]))")
    private val AMOUNT = Regex("(?<![\\d.,])(\\d{1,3}(?:[.,]\\d)?)\\s?(?:g|ml|mL|mI)(?!\\p{L})")

    private fun per100(r: LabelResult, portion: Double): LabelResult {
        if (r.values.isEmpty()) return r
        val v = r.values.mapValues { (n, x) -> val y = x * 100 / portion; if (n == Nutrient.KCAL) y.roundToInt().toDouble() else (y * 100).roundToInt() / 100.0 }
        if ((v[Nutrient.KCAL] ?: 0.0) > 910 || listOf(Nutrient.FAT, Nutrient.CARB, Nutrient.PROTEIN, Nutrient.SALT).sumOf { v[it] ?: 0.0 } > 106) return r
        return LabelResult(v, r.doubtful, r.consistent, r.score, r.rows, portion)
    }

    private val REQUIRED = Nutrient.entries.toSet() - Nutrient.FIBER

    private fun vote(passes: List<List<OcrWord>>, trust: List<Double>? = null): LabelResult {
        val heads = passes.map(::heading)
        // Only some passes read the "100 g" over its column: those that lost it take the first column, which may be the serving.
        val headed = heads.any { it == true }
        val readings = passes.flatMapIndexed { i, w -> readings(i, w).let { l -> if (!headed || heads[i] != false) l else l.map { it.less(W.headless) } } }
        val top = readings.maxByOrNull { it.result.score } ?: return solve(emptyMap(), emptyList())
        val used = readings.filter { it.result.score > top.result.score - 9 && it.result.values.size >= 3 }
        val byPass = used.groupBy { it.pass }.values
        if (byPass.isEmpty()) return top.result

        fun same(a: Double, b: Double) = abs(a - b) < 1e-6
        val merged = HashMap<Nutrient, List<Cand>>()
        val everyone = byPass.sumOf { rs -> (trust?.get(rs[0].pass) ?: 1.0) / (1 + (top.result.score - rs.maxOf { it.result.score }) / W.band) }
        val engines = trust?.distinct().orEmpty()
        val favourites = HashMap<Nutrient, List<Double?>>()
        // What every pass of the better engine prefers: two or more that agree outweigh the mistakes the other one repeats.
        val trusted = trust?.maxOrNull()
        val unanimous = HashMap<Nutrient, Double>()
        // Optional on the label: when (almost) no pass reads its name, a number between two rows is not fibre.
        val fiber = passes.size < 3 || passes.count { p -> p.any { w -> Lexicon.tag(w.text) == Tag.FIBER || FIBER_INSIDE.containsMatchIn(Lexicon.normalize(w.text)) } } > passes.size / 6
        // "<050" or digits that touch: in this print the commas vanish, so their absence proves nothing.
        val commas = used.count { r -> r.cands.any { (n, l) -> n != Nutrient.SALT && l.any { it.src?.let { s -> s.touching || Regex("0\\d+").matches(s.raw) } == true } } } * 2 < used.size
        for (n in Nutrient.entries) {
            if (n == Nutrient.FIBER && !fiber) continue
            // Per pass: every value it offers, at its best cost.
            val voters = ArrayList<Double>()
            val offers = byPass.mapNotNull { rs ->
                val bestScore = rs.maxOf { it.result.score }
                val weight = (trust?.get(rs[0].pass) ?: 1.0) / (1 + (top.result.score - bestScore) / W.band)
                val l = rs.flatMap { r -> r.cands[n].orEmpty().map { Cand(it.v, it.cost + (bestScore - r.result.score) * W.mix, it.comma) } }.dedupe()
                if (l.isEmpty()) null else { voters += trust?.get(rs[0].pass) ?: 1.0; weight to l }
            }
            if (offers.isEmpty()) continue
            val total = offers.sumOf { it.first }
            // Seen by a few odd passes only: the label probably does not carry it.
            if (total < W.rare * everyone) continue
            // The OCR loses commas, it does not invent them: "2,9" in one pass explains the "29" of another.
            val printed = offers.flatMap { (w, l) -> l.filter { it.comma && it.cost <= 0.6 }.map { round(it.v) to w } }
                .groupBy({ it.first }, { it.second }).filterValues { it.sum() >= W.commaShare * total }.keys
            fun cost(l: List<Cand>, v: Double): Double {
                val own = l.firstOrNull { same(it.v, v) }?.cost ?: W.missing
                if (printed.any { same(it, v) } && l.any { same(it.v, v * 10) && !it.comma && it.cost < 0.6 }) return minOf(own, W.commaBonus)
                if (printed.any { same(it, v / 10) } && v >= 1 && l.none { same(it.v, v) && it.comma }) return own + W.commaMalus
                return own
            }
            merged[n] = offers.flatMap { it.second }.map { it.v }.distinct().map { v ->
                // Anchovies and soy sauce do carry 12 g of salt: one comma may be lost, not the same one in every pass.
                val salty = commas && n == Nutrient.SALT && v * 10 in 10.0..20.0 && offers.none { (_, l) -> l.any { it.comma && same(it.v, v) } } &&
                    offers.count { (_, l) -> l.any { same(it.v, round(v * 10)) } } >= W.noCommaPasses
                Cand(v, offers.sumOf { (w, l) -> w * minOf(W.missing, cost(l, v)) } / total + if (salty) W.noComma else 0.0)
            }.sortedBy { it.cost }.take(6)
            // Only for the values that the sum of calories can confirm.
            if (engines.size > 1 && n in setOf(Nutrient.KCAL, Nutrient.FAT, Nutrient.CARB, Nutrient.PROTEIN)) {
                val own = offers.filterIndexed { i, _ -> voters[i] == trusted }.map { (_, l) -> l.minByOrNull { it.cost }!!.v }
                if (own.size >= W.agree && own.all { same(it, own[0]) }) unanimous[n] = own[0]
            }
            // What each OCR engine would say on its own.
            favourites[n] = engines.map { e ->
                val own = offers.filterIndexed { i, _ -> voters[i] == e }
                own.flatMap { it.second }.map { it.v }.distinct().minByOrNull { v -> own.sumOf { (w, l) -> w * minOf(W.missing, cost(l, v)) } }
            }
        }
        // Many passes that agree weigh more than one sum that does not add up.
        val k = minOf(W.voteMax, 1 + W.vote * (byPass.size - 1))
        val r = solve(merged.mapValues { (_, l) -> l.map { Cand(it.v, it.cost * k, it.comma) } }, top.result.rows, 0.0, top.polyols)
        // Values without a clear majority that the sum of calories cannot confirm: let the user look.
        val unsure = r.values.filter { (n, v) ->
            val l = merged.getValue(n)
            val own = l.first { same(it.v, v) }.cost
            val rival = l.filter { !same(it.v, v) }.minOfOrNull { it.cost } ?: 9.0
            val free = n in setOf(Nutrient.SAT, Nutrient.SUGAR, Nutrient.SALT, Nutrient.FIBER)
            val split = engines.size > 1 && favourites.getValue(n).any { it == null || !same(it, v) }
            val settled = r.consistent == true && unanimous[n]?.let { same(it, v) } == true
            !settled && (own > W.ownMax || rival - own < (if (free) W.rivalFree else if (r.consistent == true) 0.0 else 0.6) || split && rival - own < W.split)
        }.keys.toMutableSet()
        energyGap(r.values, top.polyols)?.let { if (it > W.gapDoubt) unsure += listOf(Nutrient.KCAL, Nutrient.FAT, Nutrient.CARB, Nutrient.PROTEIN) }
        // Calories without their kJ are weak evidence alone, but not when both engines and the sum agree.
        val kcal = r.values[Nutrient.KCAL]
        val sure = if (kcal != null && engines.size > 1 && Nutrient.KCAL !in unsure && favourites[Nutrient.KCAL]?.all { it != null && same(it, kcal) } == true &&
            (energyGap(r.values, top.polyols) ?: 9.0) < 0.5) setOf(Nutrient.KCAL) else emptySet()
        val settled = if (r.consistent == true) r.values.filter { (n, v) -> unanimous[n]?.let { same(it, v) } == true }.keys - unsure else emptySet()
        // A table read by halves: what did come out may be from another row or column.
        if ((REQUIRED - r.values.keys).size >= W.holes) return LabelResult(r.values, r.doubtful + unsure + r.values.keys, r.consistent, r.score, r.rows)
        return LabelResult(r.values, r.doubtful - sure - settled + unsure, r.consistent, r.score, r.rows)
    }

    /**
     * Beer and wine may print only their energy. Two passes of the better engine have to read the same kJ/kcal pair
     * and nobody the name of fats, carbohydrates or proteins.
     */
    fun onlyEnergy(passes: List<List<OcrWord>>): LabelResult? {
        val named = setOf(Tag.FAT, Tag.SAT, Tag.CARB, Tag.PROTEIN)
        if (passes.any { p -> p.any { w -> w.text.split('/', '-', ':', '.').any { it.length > 3 && Lexicon.tag(it) in named } } }) return null
        // Per pass: the energy, and whether "100 ml" stands before it ("30 ml = 388 kJ / 92 kcal, 100 ml = 1293 kJ / 308 kcal").
        val all = passes.mapNotNull { p ->
            val text = p.joinToString(" ") { it.text }
            ENERGY_PAIR.findAll(text).mapNotNull { m ->
                val a = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@mapNotNull null
                val b = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return@mapNotNull null
                if (b > 0 && b < 400 && b != 2000.0 && abs(a / b / 4.184 - 1) < 0.04) b to PER_100.containsMatchIn(text.substring(0, m.range.first)) else null
            }.toList().let { l -> l.firstOrNull { it.second } ?: l.firstOrNull() }
        }
        val seen = (if (all.any { it.second }) all.filter { it.second } else all).map { it.first }
        val kcal = seen.groupingBy { it }.eachCount().maxByOrNull { it.value }?.takeIf { it.value >= 2 && it.value > seen.size / 2 }?.key ?: return null
        return LabelResult(mapOf(Nutrient.KCAL to kcal), emptySet(), null, 1.0, listOf("Solo energia"))
    }
    private val PER_100 = Regex("(?<!\\d)100\\s?(?:m[l1Ii]|g)\\W{0,6}$")
    private val ENERGY_PAIR = Regex("(\\d{2,4}(?:[.,]\\d)?)\\s?k[jJlI1]\\W{0,4}(\\d{1,3}(?:[.,]\\d)?)\\s?[kK][cC]a[l1I]")

    /** Weights, adjusted on the 300 tuning labels. The bench can change them. */
    internal object W {
        // Read by the camera threads at once: every use is locked, and the order of the names stays for the bench.
        val set: MutableMap<String, Double> = java.util.Collections.synchronizedMap(LinkedHashMap())
        val missing get() = set.getOrPut("missing") { 3.0 }
        val mix get() = set.getOrPut("mix") { 2.7 }
        /** How much the votes of the passes count against the arithmetic, per extra pass and at most. */
        val vote get() = set.getOrPut("vote") { 0.1 }
        val voteMax get() = set.getOrPut("voteMax") { 1.1 }
        val commaShare get() = set.getOrPut("commaShare") { 0.14 }
        val commaBonus get() = set.getOrPut("commaBonus") { 0.4 }
        val commaMalus get() = set.getOrPut("commaMalus") { 0.5 }
        val shift get() = set.getOrPut("shift") { 0.35 }
        val residual get() = set.getOrPut("residual") { 0.175 }
        val filled get() = set.getOrPut("filled") { 0.4 }
        val off get() = set.getOrPut("off") { 0.8 }
        val lost get() = set.getOrPut("lost") { 0.588 }
        val longTail get() = set.getOrPut("longTail") { 1.6 }
        /** A name with nothing beside it: the OCR misses lonely zeros. */
        val zero get() = set.getOrPut("zero") { 2.1 }
        val band get() = set.getOrPut("band") { 1.4 }
        val sumMax get() = set.getOrPut("sumMax") { 1.75 }
        val sumBase get() = set.getOrPut("sumBase") { 1.5 }
        val energyRow get() = set.getOrPut("energyRow") { 3.5 }
        /** One printed number cannot be the value of two nutrients. */
        val reuse get() = set.getOrPut("reuse") { 1.5 }
        /** How fast a sum that fits loosely loses to one that fits exactly. */
        val slope get() = set.getOrPut("slope") { 0.4 }
        /** When to ask the user to check a value. */
        val ownMax get() = set.getOrPut("ownMax") { 1.3 }
        val rivalFree get() = set.getOrPut("rivalFree") { 0.45 }
        val rare get() = set.getOrPut("rare") { 0.12 }
        /** Passes of the better engine that settle a value when all of them say the same. */
        val agree get() = set.getOrPut("agree") { 2.0 }
        val fiberInside get() = set.getOrPut("fiberInside") { 0.3 }
        /** Salt between 10 and 20 g that no pass ever saw with a comma, and passes needed to believe it. */
        /** More than 20 g of salt: only stock cubes and salt itself. */
        val hugeSalt get() = set.getOrPut("hugeSalt") { 0.6 }
        val noComma get() = set.getOrPut("noComma") { 1.0 }
        val noCommaPasses get() = set.getOrPut("noCommaPasses") { 3.0 }
        /** Required values missing for the whole label to need a look. */
        val holes get() = set.getOrPut("holes") { 1.0 }
        val split get() = set.getOrPut("split") { 2.0 }
        val gapDoubt get() = set.getOrPut("gapDoubt") { 1.0 }
        val unitGap get() = set.getOrPut("unitGap") { 3.0 }
        val bigSalt get() = set.getOrPut("bigSalt") { 0.8 }
        /** What the engine says of each character: probability that counts as "it may be a g", what that is worth, and the same for commas and other digits. */
        val gSeen get() = set.getOrPut("gSeen") { 0.1 }
        val gBonus get() = set.getOrPut("gBonus") { 0.3 }
        val gSure get() = set.getOrPut("gSure") { 0.2 }
        val commaSeen get() = set.getOrPut("commaSeen") { 0.03 }
        val commaGain get() = set.getOrPut("commaGain") { 0.4 }
        val commaSure get() = set.getOrPut("commaSure") { 0.2 }
        val altSeen get() = set.getOrPut("altSeen") { 2.0 }
        val alt get() = set.getOrPut("alt") { 0.4 }
        /** A pass with several columns that lost the heading another one read. */
        val headless get() = set.getOrPut("headless") { 2.0 }
        val fewDecimals get() = set.getOrPut("fewDecimals") { 1.0 }
    }

    private fun readings(pass: Int, words: List<OcrWord>): List<Reading> {
        val rows = Layout.rows(words)
        val text = rows.map { it.toString() }
        val toks = dropNines(rows.map { tokens(it) })
        val anchors = anchors(rows)
        val blank = toks.filterIndexed { i, r ->
            r.none { it is Number } && (toks.getOrNull(i + 1)?.let { n -> n.any { it is Label && it.tag in STOP } } == true)
        }.flatMap { r -> r.filterIsInstance<Label>().map { it.tag }.filter { it in WANTED }.toSet().let { if (it.size == 1) it else emptySet() } }.toSet()
        val none = negligible(text)
        val alone = none.filter { n -> toks.count { r -> r.any { it is Label && it.tag == n.tag } } <= 1 }.toSet()
        val out = ArrayList<Reading>()
        val polyols = words.any { w -> Regex("polialcohol|poliol|polyol").containsMatchIn(Lexicon.normalize(w.text)) }
        fun add(found: Map<Tag, List<Pair<Num, Double>>>, kcal: List<Cand>, bias: Double) {
            val nums = found.filterKeys { it in WANTED }.values.flatten().map { it.first }
            val withUnit = nums.count { it.unit == "g" || it.raw.endsWith("9") } / max(1.0, nums.size.toDouble())
            val exact = found.filterKeys { it in WANTED && it != Tag.SALT }.values.flatten().map { it.first }.filter { it.unit == "g" && it.raw.any { c -> c == 0x2C.toChar() || c == 0x2E.toChar() } }
            // Does this label print two decimals? Then "4200" is 4,20 g; if not, "5,34" is 5,3 g.
            val two = if (exact.size < W.fewDecimals) null else exact.count { it.raw.length - it.raw.indexOfLast { c -> !c.isDigit() } > 2 } / exact.size.toDouble()
            val cands = HashMap<Nutrient, List<Cand>>()
            for (n in Nutrient.entries) {
                val l = found[n.tag ?: continue] ?: continue
                cands[n] = l.flatMap { (num, cost) -> variants(num, n, withUnit, two).map { Cand(it.v, it.cost + cost, it.comma, num) } }.dedupe()
            }
            if (cands[Nutrient.SALT].isNullOrEmpty()) found[Tag.SODIUM]?.firstOrNull()?.let { (s, _) ->
                val g = if (s.unit == "mg" || s.value > 10) s.value / 1000 else s.value
                cands[Nutrient.SALT] = listOf(Cand(round(g * 2.5), 1.0))
            }
            if (kcal.isNotEmpty()) cands[Nutrient.KCAL] = kcal
            else if (listOf(Nutrient.FAT, Nutrient.CARB, Nutrient.PROTEIN).all { cands[it]?.firstOrNull()?.v == 0.0 }) cands[Nutrient.KCAL] = listOf(Cand(0.0, 1.0))
            if (found.size >= 3) for (n in Nutrient.entries) if (n.tag != null && n.tag in blank) cands[n] = (cands[n].orEmpty() + Cand(0.0, W.zero)).dedupe()
            for (n in none) if (cands[n].isNullOrEmpty() || n == Nutrient.SAT || (found[n.tag]?.first()?.second ?: 0.0) > 0.5 || n in alone) cands[n] = listOf(Cand(0.0, 0.2))
            val others = found.filterKeys { it in WANTED }.mapNotNull { (tag, l) ->
                val main = l.first().first
                val row = toks.firstOrNull { r -> r.any { it is Number && it.n === main } } ?: return@mapNotNull null
                val n = Nutrient.entries.firstOrNull { it.tag == tag } ?: return@mapNotNull null
                val rest = row.filterIsInstance<Number>().map { it.n }.filter { it !== main && isAmount(it) && it.x > main.x + main.h }
                rest.firstOrNull()?.let { n to variants(it, n, withUnit, two) }
            }.toMap()
            val checked = withServing(cands, others, solve(cands, text, bias, polyols))
            out += Reading(pass, checked, solve(checked, text, bias, polyols), bias, polyols)
        }
        val (found, aligned) = byRows(toks, anchors)
        add(found, energy(toks, aligned), 0.0)
        byBoxes(toks)?.let { (c, e) -> add(c, e.ifEmpty { energy(toks, anchors) }, if (found.size >= 5) 3.0 else 0.5) }
        byBoxes(toks.reversed())?.let { (c, _) -> if (c.size > found.size) add(c, energy(toks, anchors), 1.0) }
        for (c in byColumns(toks, aligned.ifEmpty { anchors })) add(c.found, energy(toks, listOf(c.x)), c.bias)
        return out
    }

    /** "Contiene cantidades insignificantes de grasas, grasas saturadas y sal." */
    private fun negligible(text: List<String>): Set<Nutrient> {
        val all = Lexicon.normalize(text.joinToString(" "))
        val at = Lexicon.negligible(all); if (at < 0) return emptySet()
        val words = all.substring(at).split(" ").filter { it.isNotBlank() }.drop(1).take(16)
        val end = words.indexOfFirst { it.endsWith(".") }.let { if (it < 0) minOf(words.size, 8) else it + 1 }
        val tags = words.take(end).mapNotNull { Lexicon.tag(it) }.toSet()
        return Nutrient.entries.filter { it.tag != null && it.tag in tags }.toSet()
    }

    /** Units printed in their own column: "20,77   g" comes out as "20,77   9". */
    private fun dropNines(toks: List<List<Tok>>): List<List<Tok>> {
        fun nine(row: List<Tok>, i: Int) = (row[i] as? Number)?.n?.let { it.raw == "9" && it.unit == null && (row.size == 1 || i > 0 && row[i - 1] is Number) } == true
        if (toks.sumOf { r -> r.indices.count { nine(r, it) } } < 3) return toks
        return toks.map { r -> r.filterIndexed { i, _ -> !nine(r, i) } }
    }

    /**
     * The "per serving" column is the "per 100 g" one times a constant. Once a few rows agree on that
     * constant, it tells which repair is right on the others ("209" is 20 or 2,0?).
     */
    private fun withServing(cands: Map<Nutrient, List<Cand>>, others: Map<Nutrient, List<Cand>>, r: LabelResult): Map<Nutrient, List<Cand>> {
        if (others.size < 3) return cands
        fun fits(v: Double, s: Double, k: Double) = abs(s - v * k) <= 0.06 + 0.06 * v * k
        val ks = others.flatMap { (n, l) ->
            val v = r.values[n] ?: return@flatMap emptyList()
            if (v < 1) emptyList() else l.filter { it.cost < 1.2 && it.v > 0.2 }.map { it.v / v }
        }
        val k = ks.maxByOrNull { k -> others.count { (n, l) -> r.values[n]?.let { v -> v >= 0.5 && l.any { fits(v, it.v, k) } } == true } } ?: return cands
        val agree = others.count { (n, l) -> r.values[n]?.let { v -> v >= 0.5 && l.any { fits(v, it.v, k) } } == true }
        if (agree < 3 || abs(k - 1) < 0.1) return cands // another product, not a serving
        return cands.mapValues { (n, l) ->
            val s = others[n] ?: return@mapValues l
            l.map { c ->
                val best = s.filter { fits(c.v, it.v, k) }.minOfOrNull { it.cost }
                Cand(c.v, c.cost + if (best == null) 1.5 else minOf(1.5, best * 0.5) - 0.3, c.comma, c.src)
            }.sortedBy { it.cost }
        }
    }

    // ---- names and numbers on the same row, or following each other in running text -------------

    private val WANTED = setOf(Tag.FAT, Tag.SAT, Tag.CARB, Tag.SUGAR, Tag.FIBER, Tag.PROTEIN, Tag.SALT, Tag.SODIUM)
    private val STOP = WANTED + Tag.OTHER + Tag.ENERGY

    private fun byRows(toks: List<List<Tok>>, anchors: List<Double>): Pair<Map<Tag, List<Pair<Num, Double>>>, List<Double>> {
        val found = HashMap<Tag, MutableList<List<Num>>>()
        val at = HashMap<List<Num>, Int>()
        for ((ri, row) in toks.withIndex()) {
            for ((ti, t) in row.withIndex()) {
                if (t !is Label || t.tag !in WANTED) continue
                var nums = numbersAfter(row, ti + 1, t.tag)
                if (nums != null && nums.isEmpty() && row.drop(ti + 1).none { it is Label && it.tag in STOP }) {
                    nums = toks.getOrNull(ri + 1)?.let { numbersAfter(it, 0, t.tag) }
                }
                if (!nums.isNullOrEmpty()) {
                    found.getOrPut(t.tag) { ArrayList() } += nums
                    at[nums] = ri
                }
            }
        }
        val aligned = anchors.filter { a -> found.values.flatten().count { l -> l.any { abs(it.x - a) < 3.2 * it.h } } >= 3 }
        // A table, not running text: most values sit under the "100 g" heading.
        val table = aligned.isNotEmpty() && found.values.count { ls -> ls.any { l -> l.any { n -> aligned.any { abs(it - n.x) < 3.2 * n.h } } } } >= 0.6 * found.size
        fun pick(l: List<Num>): Num =
            if (l.size > 1 && aligned.isNotEmpty()) l.minByOrNull { n -> aligned.minOf { abs(it - n.x) } }!! else l.first()
        val middle = at.values.sorted().let { if (it.isEmpty()) 0 else it[it.size / 2] }
        return found.mapValues { (_, lists) ->
            lists.map { l -> pick(l) to abs(at.getValue(l) - middle) }.sortedBy { it.second }.take(4)
                .mapIndexed { i, (n, far) ->
                    val off = table && n.y > 0 && aligned.minOf { abs(it - n.x) } > 4.5 * n.h
                    n to i * 0.9 + max(0, far - 9) * 0.1 + if (off) W.off else 0.0
                }
        } to aligned
    }

    /** null when the same nutrient is named again before any number ("Grasas / Fat 3 g"). */
    private fun numbersAfter(row: List<Tok>, from: Int, tag: Tag): List<Num>? {
        val out = ArrayList<Num>()
        for (i in from until row.size) {
            val t = row[i]
            if (t is Label && t.tag in STOP) {
                if (t.tag == tag && out.isEmpty()) return null
                break
            }
            if (t is Number && (isAmount(t.n) || tag == Tag.FAT && isPure(t.n))) out += t.n
        }
        return out
    }

    /** "Grasas 100 g": an oil. Anywhere else "100 g" is a heading. */
    private fun isPure(n: Num) = n.value == 100.0 && n.unit == "g"

    private fun isAmount(n: Num) = n.unit !in NOT_GRAMS && !(n.value == 100.0 && n.unit != null) && n.value >= 0 && (n.value < 1000 || n.unit == "mg" && n.value < 10000)

    // ---- a column of names against each column of numbers ---------------------------------------

    /** Little boxes side by side: each name on top, its amount below. */
    private fun byBoxes(toks: List<List<Tok>>): Pair<Map<Tag, List<Pair<Num, Double>>>, List<Cand>>? {
        val found = HashMap<Tag, List<Pair<Num, Double>>>()
        var i = 0
        while (i < toks.size) {
            val heads = ArrayList<Label>()
            var j = i
            while (j < toks.size && j < i + 8 && toks[j].none { it is Number && isAmount(it.n) }) heads += toks[j++].filterIsInstance<Label>().filter { it.tag in STOP }
            val nums = toks.getOrNull(j)?.filterIsInstance<Number>()?.map { it.n }?.filter { isAmount(it) }.orEmpty()
            if (heads.map { it.tag }.toSet().size >= 3 && nums.size >= 2 && toks[j].none { it is Label && it.tag in WANTED }) {
                for (n in nums) {
                    val over = heads.filter { abs(it.x0 + 1.8 * it.h - n.x) < 4 * n.h }.map { it.tag }.toSet()
                    val tag = if (Tag.SAT in over) Tag.SAT else if (Tag.SUGAR in over) Tag.SUGAR else over.filter { it in WANTED }.singleOrNull() ?: continue
                    if (tag !in found) found[tag] = listOf(n to 0.2)
                }
            }
            i = maxOf(j, i) + 1
        }
        return if (found.size >= 3) found to emptyList() else null
    }

    /** The order every EU label follows. */
    private val ORDER = listOf(Tag.ENERGY, Tag.FAT, Tag.SAT, Tag.CARB, Tag.SUGAR, Tag.FIBER, Tag.PROTEIN, Tag.SALT)
    private val SHIFTS = doubleArrayOf(0.0, 0.5, -0.5, 1.0, -1.0)

    private class Column(val found: Map<Tag, List<Pair<Num, Double>>>, val x: Double, val bias: Double)

    /** Handles values printed or photographed up to a whole row away from their name, and names the OCR could not read. */
    private fun byColumns(toks: List<List<Tok>>, anchors: List<Double>): List<Column> {
        class Name(val tag: Tag, val x0: Double, val top: Double, var bottom: Double, val h: Double)
        val names = ArrayList<Name>()
        for (row in toks) {
            val firsts = ArrayList<Label>()
            for (t in row) if (t is Label && t.tag in STOP && firsts.none { it.tag == t.tag }) firsts += t
            for (l in firsts) {
                val last = names.lastOrNull()
                if (last != null && last.tag == l.tag) last.bottom = l.y else names += Name(l.tag, l.x0, l.y, l.y, l.h)
            }
        }
        if (names.count { it.tag in WANTED } < 3) return emptyList()
        val top = names.first { it.tag in WANTED }.top
        val nums = toks.flatMap { row ->
            val fat = row.any { it is Label && it.tag == Tag.FAT }
            row.filterIsInstance<Number>().map { it.n }.filter { isAmount(it) || fat && isPure(it) }
        }.filter { it.y > top - 2.5 * it.h }.sortedBy { it.x }
        val energyY = toks.flatten().filterIsInstance<Number>().map { it.n }
            .filter { it.unit == "kcal" || it.unit == "kj" }.filter { it.y < top + 2.5 * it.h && !isReference(it.value) }.maxOfOrNull { it.y }
        val columns = ArrayList<MutableList<Num>>()
        for (n in nums) {
            val c = columns.lastOrNull()
            if (c != null && n.x - c.last().x < 1.6 * n.h) c += n else columns += mutableListOf(n)
        }
        val near = ArrayList<Column>()
        val far = ArrayList<Column>()
        var order = 0
        for (c in columns) {
            if (c.size < 4) continue
            val x = c.map { it.x }.average()
            // Two tables side by side: the names of this column start after the "100 g" of the other one.
            val fence = anchors.filter { a -> a < x - 8 * c[0].h && names.any { it.tag in WANTED && it.x0 > a && it.x0 < x } }.maxOrNull() ?: -1e9
            val left = names.filter { it.x0 < c.minOf { n -> n.x } && it.x0 > fence }
            if (left.count { it.tag in WANTED } < 3) continue
            val v = c.sortedBy { it.y }
            val isNear = anchors.isNotEmpty() && anchors.minOf { a -> abs(a - x) } < 3.2 * c[0].h
            val base = 0.3 + if (anchors.isEmpty()) order * 2.5 else if (isNear) 0.0 else 4.0
            order++
            for (shift in SHIFTS) {
                // Order-preserving match of names and values.
                val d = Array(left.size + 1) { DoubleArray(v.size + 1) }
                val skip = 0.9
                fun gap(i: Int, j: Int): Double {
                    val y = v[j].y + shift * v[j].h
                    val dy = if (y < left[i].top) left[i].top - y else if (y > left[i].bottom) y - left[i].bottom else 0.0
                    return if (dy > 1.7 * v[j].h) 99.0 else dy / v[j].h
                }
                for (i in 0..left.size) for (j in 0..v.size) {
                    d[i][j] = if (i == 0 || j == 0) (i + j) * skip else
                        minOf(d[i - 1][j] + skip, d[i][j - 1] + skip, d[i - 1][j - 1] + gap(i - 1, j - 1))
                }
                val tagOf = arrayOfNulls<Tag>(v.size)
                val costOf = DoubleArray(v.size)
                var i = left.size
                var j = v.size
                while (i > 0 && j > 0) {
                    when (d[i][j]) {
                        d[i - 1][j - 1] + gap(i - 1, j - 1) -> {
                            i--; j--
                            tagOf[j] = left[i].tag
                            costOf[j] = gap(i, j) * 0.3
                        }
                        d[i - 1][j] + skip -> i--
                        else -> j--
                    }
                }
                fillByOrder(v, tagOf, costOf, energyY)
                val found = HashMap<Tag, List<Pair<Num, Double>>>()
                for (k in v.indices) tagOf[k]?.let { if (it in WANTED && it !in found) found[it] = listOf(v[k] to costOf[k]) }
                if (found.size >= 4) (if (isNear) near else far) += Column(found, x, base + abs(shift) * W.shift + d[left.size][v.size] / left.size * W.residual)
            }
        }
        // The "per serving" column only matters when there is nothing under "100 g".
        return near.ifEmpty { far }
    }

    /** Names the values between two known ones when exactly the expected number of them is there. */
    private fun fillByOrder(v: List<Num>, tagOf: Array<Tag?>, costOf: DoubleArray, energyY: Double?) {
        val known = tagOf.filterNotNull().filter { it in ORDER }.map { ORDER.indexOf(it) }
        if (known.size < 3 || known != known.sorted()) return
        val present = known.toSet()
        var from = if (tagOf.firstOrNull { it != null } == Tag.ENERGY) -1 else 0
        var open = ArrayList<Int>()
        fun close(to: Int) {
            val missing = (maxOf(from, 0) + 1 until to).filter { it !in present }
            val must = missing.filter { ORDER[it] != Tag.FIBER }
            val fit = when {
                from < 0 || must.isEmpty() && open.size != missing.size -> null
                open.size == must.size -> must
                open.size == missing.size -> missing
                to == ORDER.size && must.size == 1 && open.isNotEmpty() -> must
                else -> null
            }
            fit?.forEachIndexed { i, o ->
                tagOf[open[i]] = ORDER[o]
                costOf[open[i]] = W.filled
            }
            open = ArrayList()
        }
        for (k in v.indices) {
            val t = tagOf[k]
            if (t == null) {
                if (energyY == null || v[k].y > energyY + 0.5 * v[k].h) open += k
            } else if (t in ORDER) {
                close(ORDER.indexOf(t))
                from = ORDER.indexOf(t)
            }
        }
        close(ORDER.size)
    }
    // ---- tokens -------------------------------------------------------------------------------

    private val NOT_GRAMS = setOf("%", "kcal", "kj")
    private val PIECE = Regex("\\d+(?:[.,·']\\d+)*[.,]?|%|\\p{L}+(?:[015|]\\p{L}+)*(?:(?<=\\p{L}{4})[015|](?![\\d.,]))?|\\S")
    private val UNITS = mapOf("g" to "g", "gr" to "g", "grs" to "g", "q" to "g", "gl" to "g", "mg" to "mg", "ml" to "ml",
        "kcal" to "kcal", "kkcal" to "kcal", "kca" to "kcal", "kcai" to "kcal", "cal" to "kcal", "keal" to "kcal", "kcals" to "kcal",
        "kj" to "kj", "kl" to "kj", "ki" to "kj", "kd" to "kj", "kjl" to "kj", "ku" to "kj", "k" to "kj", "%" to "%")
    /** The name run together with others or half read: "fibraalimentaria", "fia alimentaria". */
    private val FIBER_INSIDE = Regex("f[il1]b[re]|[il1]bra|allast|alimentari|dietar")
    private val KCAL = Regex("k[ck]?[aeo0]{1,2}[l1it]?|kc[a-z0-9]{1,3}|k[.-]?al|ko[a2]l")
    private fun unit(s: String): String? { val n = Lexicon.normalize(s); return UNITS[n] ?: if (n.length >= 3 && KCAL.matches(n)) "kcal" else if (n.length in 3..6 && n.startsWith("kj")) "kj" else null }
    private val UNIT_IN_BRACKETS = Regex("[(\\[]\\s?(g|9|q|a|gr|o|8)[)\\]]", RegexOption.IGNORE_CASE)

    private val ADDITIVE = Regex("(?<!\\p{L})E\\W?\\d{3,4}\\p{L}?(?!\\d)")

    private fun fixDigits(s: String): String {
        var t = s.replace(UNIT_IN_BRACKETS, " ").replace(ADDITIVE, " ").replace(Regex("^\\|(?=\\d)"), "")
        // "SalO,18g": the name and its amount run together.
        t = t.replace(Regex("(?<=\\p{L}{3})[Oo](?=[.,]\\d)"), " 0")
        // A lone "Og", "Dg" or "lg" is an amount.
        t = t.replace(Regex("(?<![\\p{L}\\d.,])[OoDQ]\\s?g(?!\\p{L})"), "0g").replace(Regex("(?<![\\p{L}\\d.,(])[lI|]g(?!\\p{L})"), "1g")
        // "0 6" is "0 g" with the letter taken for a digit; "0 6 g" is another thing.
        t = t.replace(Regex("(?<![\\d.,\\p{L}])0 [689](?![\\d.,%]|\\s?(?:g|mg)(?!\\p{L}))"), "0 g")
        // Italy: "g 0", with the unit first.
        if (t == "go" || t == "gO") return "g 0"
        if (t.none { it.isDigit() } && !t.matches(Regex("[<‹]?[OoDQ][.,][\\dOoSlI]+\\D{0,3}"))) return t
        // Letters that stand for digits, only inside something that already looks like a number.
        return t.replace(Regex("(?<![\\p{L}])[OoDQ](?=[.,\\d])"), "0")
            .replace(Regex("(?<=[\\d.,])[Oo](?![\\p{L}&&[^gOo]])"), "0")
            .replace(Regex("(?<![\\p{L}])[lI|](?=[.,]\\d|\\d(?!\\d\\d))"), "1")
            .replace(Regex("(?<=\\d[.,])[lI|](?=[\\dg]|$)"), "1")
            .replace(Regex("(?<=\\d)[lI|](?=[\\d.,]|$)"), "1")
            .replace(Regex("(?<=[.,])[Ss](?=\\d|g|$)"), "5")
            .replace(Regex("(?<=\\d)[Ss](?=[.,]\\d)"), "5")
            .replace(Regex("(?<=\\d)[.,]{2,}(?=\\d)"), ",")
    }

    private val OPEN_NUMBER = Regex("[<‹]?[\\dlIOoS]{1,3}[.,]")
    private val LETTERS = Regex("\\p{L}{3}")

    /** "l," "10g" is one amount; a lone "O" after a name is a zero. */
    private fun joined(words: List<FlatWord>): List<FlatWord> {
        val out = ArrayList<FlatWord>()
        var name = false
        // "0" "6" without its unit: "0 g", with the g taken for a digit.
        fun zero(i: Int) = words[i].text in setOf("6", "8") && i > 0 && words[i - 1].text == "0" &&
            words.getOrNull(i + 1)?.let { it.text.lowercase() in setOf("g", "mg") && it.x0 - words[i].x1 < 1.6 * it.h } != true
        for ((i, w) in words.withIndex()) {
            if (zero(i)) { out += FlatWord("g", w.x0, w.x1, w.y, w.h); continue }
            val p = out.lastOrNull()
            val text = if (name && w.text in setOf("O", "o.", "O.")) "0" else w.text
            if (p != null && p.text.matches(OPEN_NUMBER) && text[0] in "0123456789lIOoS" && w.x0 - p.x1 < 0.9 * w.h) {
                out[out.size - 1] = FlatWord(p.text + text, p.x0, w.x1, (p.y + w.y) / 2, p.h, if (p.marks == null || w.marks == null) null else p.marks + w.marks)
            } else if (p != null && p.text.matches(Regex("\\d{1,2}")) && text.matches(Regex("\\d{1,2}\\s?g?")) && text != "9" && !zero(i) &&
                w.x0 - p.x1 < (if (text.endsWith("g")) 0.8 else 0.45) * w.h && w.x0 - p.x1 > -w.h) {
                // "52 20 g": the comma was too thin to be read.
                out[out.size - 1] = FlatWord(p.text + "," + text, p.x0, w.x1, (p.y + w.y) / 2, p.h, if (p.marks == null || w.marks == null) null else p.marks + null + w.marks)
            } else out += if (text === w.text) w else FlatWord(text, w.x0, w.x1, w.y, w.h)
            if (LETTERS.containsMatchIn(w.text)) name = true
        }
        return out
    }

    private fun tokens(row: Row): List<Tok> {
        class Piece(val s: String, val x0: Double, val x1: Double, val w: FlatWord, val glued: Boolean) {
            /** The marks of its characters, where the word still has them as they were read. */
            fun marks(raw: String): List<Mark?>? {
                val at = w.text.indexOf(raw)
                return if (w.marks == null || at < 0 || at + raw.length > w.marks.size) null else w.marks.subList(at, at + raw.length)
            }
        }
        val ps = ArrayList<Piece>()
        for (w in joined(row.words)) {
            val t = fixDigits(w.text)
            val len = max(1, t.length)
            for (m in PIECE.findAll(t)) {
                val a = w.x0 + (w.x1 - w.x0) * m.range.first / len
                val b = w.x0 + (w.x1 - w.x0) * (m.range.last + 1) / len
                val prev = ps.lastOrNull()
                // "0," "5" split by the OCR.
                if (prev != null && m.value[0].isDigit() && prev.s.matches(Regex("\\d+[.,]")) && a - prev.x1 < 0.8 * w.h && m.value.length <= 3) {
                    ps[ps.size - 1] = Piece(prev.s + m.value, prev.x0, b, w, prev.glued)
                } else {
                    // The 252 of "E252" is not an amount; the 3 of "Grasas3" is.
                    val code = m.value[0].isDigit() && prev != null && prev.w === w && prev.s.length <= 2 && prev.s[0].isLetter() && prev.s != "g"
                    ps += Piece(m.value, a, b, w, code)
                }
            }
        }
        val out = ArrayList<Tok>()
        var i = 0
        var pending: String? = null
        // "Sódio (mg) 97": the unit goes with the name.
        var mg = false
        while (i < ps.size) {
            val p = ps[i]
            // "Azucares anadidos 1,3 g" are part of the sugars, not all of them.
            if (Lexicon.added(p.s)) (out.lastOrNull() as? Label)?.let { if (it.tag == Tag.SUGAR) out[out.size - 1] = Label(Tag.OTHER, it.x0, it.y, it.h) }
            if (p.s.matches(TOUCHING) && p.w.text.matches(TOUCHING_WORD) && (p.s.length > 1 && p.s.last() !in "3" || ps.getOrNull(i + 1)?.let { it.s in setOf("g", "q", "a") && it.x0 - p.x1 < p.w.h } == true)) {
                out += Number(Num("23", "g", null, (p.x0 + p.x1) / 2, p.w.y, p.w.h, true))
                pending = null
            } else if (p.s[0].isDigit()) {
                var k = i + 1
                while (k < ps.size && k <= i + 1 && ps[k].s in setOf("(", "'", "\"", "*", ".")) k++
                val next = ps.getOrNull(k)
                val near = next != null && next.x0 - p.x1 < (if (next.w !== p.w && next.s in setOf("g", "mg")) W.unitGap else 1.6) * p.w.h
                val u = if (!near) null else unit(next!!.s) ?:
                    // "1.6 9" and "18.09a" are grams too.
                    if (next.s == "9" && next.w !== p.w || next.s in setOf("a", "y", "B", "\u20AC") && next.w === p.w) "g" else null
                val raw = p.s.trimEnd('.', ',')
                if (!p.glued) out += Number(Num(raw, u ?: if (mg) "mg" else null, pending, (p.x0 + p.x1) / 2, p.w.y, p.w.h, marks = p.marks(raw)))
                if (u != null) i = k
            } else {
                val u = unit(p.s)
                if (Lexicon.traces(p.s) && out.lastOrNull() is Label && !Regex("de|d.*").matches(ps.getOrNull(i + 1)?.s ?: "")) {
                    out += Number(Num("0", "g", null, (p.x0 + p.x1) / 2, p.w.y, p.w.h))
                } else if (u != null) {
                    if (u == "kcal" || u == "kj") pending = u
                    if (u == "mg" && (out.lastOrNull() as? Label)?.tag == Tag.SODIUM) mg = true
                } else Lexicon.tag(p.s)?.takeUnless { t ->
                    // "Monounsaturated fats" and "mättat fett" are not the total fat.
                    t == Tag.FAT && (out.lastOrNull() as? Label)?.let { (it.tag == Tag.OTHER || it.tag == Tag.SAT) && abs(it.y - p.w.y) < p.w.h && p.x0 - it.x0 < 22 * p.w.h } == true
                }?.let {
                    out += Label(it, p.x0, p.w.y, p.w.h); mg = false
                    if (it in WANTED || it == Tag.OTHER) pending = null
                }
            }
            i++
        }
        return out
    }

    private fun parse(s: String): Double? {
        val t = s.trimEnd('.', ',').replace(Regex("[·']"), ".").replace(',', '.')
        val dots = t.count { it == '.' }
        if (dots > 1) return t.replace(".", "").toDoubleOrNull()
        // 1.550 kJ is a thousands separator; 0.125 is not.
        if (Regex("[1-3]\\.\\d{3}").matches(t)) return t.replace(".", "").toDoubleOrNull()
        return t.toDoubleOrNull()
    }

    private val TOUCHING = Regex("B3?[gqa]?")
    private val TOUCHING_WORD = Regex("B3?\\s?[gqa]?")

    /**
     * x of every "100 g" / "100 ml" heading. The food counts as it is sold: "100 g preparado" only when there is
     * no other column.
     */
    private fun anchors(rows: List<Row>): List<Double> {
        val sold = ArrayList<Double>()
        val prepared = ArrayList<Double>()
        val marks = rows.flatMap { it.words }.filter { w -> w.text.split('/', '(').any { Lexicon.prepared(it) } }
        for (r in rows) {
            val w = r.words
            for (i in w.indices) {
                val t = Lexicon.normalize(w[i].text).replace('o', '0').replace('l', '1')
                val joined = Regex("(?<!\\d)100[(]?(g|q|9|m1|gr|mi)\\W*").containsMatchIn(t)
                val split = Regex("\\D*100").matches(t) && i + 1 < w.size &&
                    Regex("[(]?(g|q|9|ml|mi|gr|grs)\\b.*").matches(Lexicon.normalize(w[i + 1].text))
                if (!joined && !split) continue
                val x = (w[i].x0 + (if (split) w[i + 1].x1 else w[i].x1)) / 2
                // "Por 100 g preparado", "por 100 g de producto preparado", or the word just above or below.
                val from = if (split) i + 2 else i + 1
                // Close together: the word of the next column may be on the same line.
                val after = (from until minOf(w.size, from + 4)).takeWhile { k -> w[k].text.none { it.isDigit() } && w[k].x0 - w[k - 1].x1 < 1.2 * w[k].h }.map { w[it] }
                val cooked = marks.any { m -> m in after || abs((m.x0 + m.x1) / 2 - x) < 3.5 * m.h && m.y - w[i].y in -2.0 * m.h..3.2 * m.h }
                if (cooked) prepared += x else sold += x
            }
        }
        return sold.ifEmpty { prepared }
    }

    // ---- energy -------------------------------------------------------------------------------

    private fun energy(toks: List<List<Tok>>, anchors: List<Double>): List<Cand> {
        val named = HashSet<Num>()
        val kcal = ArrayList<Num>()
        val kj = ArrayList<Num>()
        val loose = ArrayList<Num>()
        for ((ri, row) in toks.withIndex()) {
            var near = false
            for (t in row) {
                if (t is Label) {
                    if (t.tag == Tag.ENERGY) near = true else if (t.tag in STOP) near = false
                }
                if (t !is Number || t.n.value <= 0) continue
                if (near || row.none { it is Label && it.tag in STOP } && listOf(ri - 1, ri + 1).any { k -> toks.getOrNull(k)?.any { it is Label && it.tag == Tag.ENERGY } == true }) named += t.n
                when (t.n.unit) {
                    "kcal" -> kcal += t.n
                    "kj" -> kj += t.n
                    null -> {
                        val above = ri > 0 && toks[ri - 1].any { it is Label && it.tag == Tag.ENERGY } && row.none { it is Label && it.tag in WANTED }
                        if (near || above || t.n.weakUnit != null) loose += t.n
                    }
                    else -> {}
                }
            }
        }
        val out = ArrayList<Cand>()
        val all = kcal + kj + loose
        // A kJ/kcal pair in the right ratio is the strongest evidence, whatever the units say.
        for (a in all) for (b in all) {
            if (a === b || a.value > 3800 || a.value < 20) continue
            if (isReference(b.value) && isReference(a.value)) continue
            if (abs(a.value / b.value / 4.184 - 1) < 0.03 ) {
                val place = if (abs(a.y - b.y) < b.h) minOf(columnCost(a, all, anchors), columnCost(b, all, anchors)) else columnCost(b, all, anchors)
                out += Cand(b.value, place + if (b.unit == "kj" || a.unit == "kcal") 0.5 else 0.0)
            }
        }
        // Drinks with almost no energy: "0,9 kJ / 0,2 kcal". Rounding spoils the ratio, the units tell.
        for (a in kj) for (b in kcal) if (a.value < 20 && a.value > b.value && abs(a.value / 4.184 - b.value) <= 0.35) out += Cand(b.value, columnCost(b, all, anchors))
        // "kJ/242" read as "kJ 2242" or "1242".
        for (b in kcal + loose) if (b.raw.length in 3..4 && b.raw.all { it.isDigit() }) {
            val v = b.raw.drop(1).toDouble()
            if (v >= 10 && kj.any { abs(it.value / v / 4.184 - 1) < 0.015 }) out += Cand(v, 0.8 + columnCost(b, all, anchors))
        }
        // "1412/338" read as one number.
        for (n in loose + kcal + kj) {
            val d = n.raw.filter { it.isDigit() }
            if (d.length !in 5..8 || n.raw.any { it == ',' }) continue
            for (cut in 2..d.length - 2) for (drop in 0..1) {
                val a = d.substring(0, cut).toDouble()
                val b = d.substring(cut + drop).toDoubleOrNull() ?: continue
                if (b >= 10 && a <= 3800 && abs(a / b / 4.184 - 1) < 0.01) out += Cand(b, 0.8 + drop * 0.5)
                if (a >= 10 && b <= 3800 && abs(b / a / 4.184 - 1) < 0.01) out += Cand(a, 0.8 + drop * 0.5)
            }
        }
        for (n in kcal) if (!isReference(n.value) && n.value <= 910) out += Cand(n.value, 1.5 + columnCost(n, kcal, anchors))
        for (n in kj) if (n.value in 4.0..3800.0 && !isReference(n.value)) {
            out += Cand((n.value / 4.184).roundToInt().toDouble(), 2.5 + columnCost(n, kj, anchors))
        }
        for (n in loose) if (n.value <= 910 && n.value != 100.0) {
            out += Cand(n.value, (if (n.weakUnit == "kcal") 2.0 else 3.5) + columnCost(n, loose, anchors))
        }
        // The amounts beside the word "energy" beat those of a badge elsewhere on the pack.
        val good = named.filter { it.unit == "kcal" || it.unit == "kj" }.map { round(it.value) }.toSet() + named.filter { it.unit == null }.map { round(it.value) }
        val marked = if (out.any { round(it.v) in good }) out.map { if (round(it.v) in good) it else Cand(it.v, it.cost + W.energyRow, it.comma) } else out
        return marked.dedupe().take(8)
    }

    private fun isReference(v: Double) = v == 2000.0 || v == 8400.0

    private fun columnCost(n: Num, all: List<Num>, anchors: List<Double>): Double {
        if (anchors.isNotEmpty()) {
            fun near(m: Num) = anchors.minOf { abs(it - m.x) } < 3.2 * m.h
            return if (near(n)) 0.0 else if (all.any { near(it) && !isReference(it.value) && it.value > 3 }) 4.0 else 2.0
        }
        return minOf(2.0, all.indexOf(n) * 0.4)
    }

    // ---- choosing the values ------------------------------------------------------------------

    /** [withUnit]: share of the amounts of this label that carry their "g" (or the 9 it turns into). */
    private fun variants(n: Num, which: Nutrient, withUnit: Double, two: Double?): List<Cand> {
        if (n.touching) return listOf(Cand(23.0, 0.5), Cand(13.0, 0.6), Cand(8.0, 0.7), Cand(33.0, 0.8))
        val texts = ArrayList<Triple<String, Double, Boolean>>() // text, cost, lost its last digit
        val raw = n.raw
        val decimals = raw.substringAfterLast(',', raw.substringAfterLast('.', "")).length
        val bare = n.unit == null && withUnit >= 0.5 && raw.length >= 2
        val sure = withUnit >= 0.75
        // Where the label prints "g" after each amount, a last digit without unit may be that "g".
        if (bare && raw.endsWith("9")) {
            texts += Triple(raw, if (decimals >= 2) 1.5 else if (decimals == 1) 0.0 else 0.9, false)
            texts += Triple(raw.dropLast(1), if (decimals == 1) 2.5 else 0.0, true)
        } else {
            texts += Triple(raw, if (bare && sure && raw.endsWith("8") && decimals >= 2) 0.6 else 0.0, false)
            if (bare && decimals >= 2) texts += Triple(raw.dropLast(1), if (raw.endsWith("8") && sure) 0.3 else 1.8, true)
            if (bare && decimals <= 1 && raw.endsWith("0") && raw.length >= 2) texts += Triple(raw.dropLast(1), if (sure) 0.5 else 1.2, true)
            else if (bare && decimals == 0 && raw.length >= 3) texts += Triple(raw.dropLast(1), 1.2, true)
        }
        if (bare && decimals == 2 && which != Nutrient.SALT && two != null && two < 0.2) {
            texts.clear()
            texts += Triple(raw, W.longTail, false)
            texts += Triple(raw.dropLast(1), 0.1, true)
        }
        val k = if (n.unit == "mg") 0.001 else 1.0
        val out = ArrayList<Cand>()
        val ms = n.marks
        // "9" that may be a "g": the engine says how sure it was.
        val tail = ms?.last()
        for ((t, read, cut) in texts) {
            val cost = read + if (tail == null || !bare || raw.last() !in "0689") 0.0 else {
                val g = if (tail.alt == 'g') tail.altP else 0f
                if (cut) (if (g >= W.gSeen) -minOf(read, W.gBonus) else if (tail.p > 0.99) W.gSure else 0.0) else if (g >= W.gSeen) W.gBonus else 0.0
            }
            val v = (parse(t) ?: continue) * k
            val whole = t.trimEnd('.', ',').all { it.isDigit() }
            if (whole && t.length >= 2 && t[0] == '0') {
                // "05" is "0,5".
                "0.${t.drop(1).filter { it.isDigit() }}".toDoubleOrNull()?.let { out += Cand(it * k, cost + 0.1) }
                out += Cand(v, cost + 3)
                continue
            }
            out += Cand(v, cost, !whole)
            if (whole && t.length >= 2 && k == 1.0) {
                // The comma that vanished: "35" for "3,5".
                val ninth = bare && !cut && raw.endsWith("9")
                val c = cost + if (ninth) 1.2 else if (v > 100) 0.2 else if (which == Nutrient.SALT) 0.7 else W.lost
                val cents = two != null && two > 0.6
                // A comma that nearly was: its probability after each digit.
                fun comma(after: Int): Double = ms?.getOrNull(after)?.let { m -> if (m.comma >= W.commaSeen) -W.commaGain else if (m.comma < 0.001) W.commaSure else 0.0 } ?: 0.0
                out += Cand(v / 10, max(0.05, c + (if (cents) 0.4 else 0.0) + comma(t.length - 2)))
                if (t.length >= 3) out += Cand(v / 100, max(0.05, c + (if (which == Nutrient.SALT || cents) 0.0 else 0.5) + comma(t.length - 3)))
            }
        }
        // A digit the engine was not sure of: its second choice too.
        if (ms != null) for ((i, m) in ms.withIndex()) if (m != null && raw[i].isDigit() && m.alt.isDigit() && m.altP >= W.altSeen && (i > 0 || m.alt != '0' || raw.length == 1)) {
            val v = (parse(raw.substring(0, i) + m.alt + raw.substring(i + 1)) ?: continue) * k
            out += Cand(v, W.alt + 0.3 * kotlin.math.ln(m.p / m.altP.toDouble()).coerceAtLeast(0.0), raw.any { !it.isDigit() })
        }
        return out.filter { it.v <= 100.5 }.map { if (which == Nutrient.SALT && it.v > 6) Cand(it.v, it.cost + (if (n.unit == "g" || it.comma) W.bigSalt else 1.0) + if (it.v > 20) W.hugeSalt else 0.0, it.comma) else it }
    }
    private fun List<Cand>.dedupe(): List<Cand> =
        groupBy { round(it.v) }.map { (v, c) -> c.minByOrNull { it.cost }!!.let { Cand(v, it.cost, it.comma, it.src) } }.sortedBy { it.cost }.take(6)

    private fun round(v: Double) = (v * 1000).roundToInt() / 1000.0

    private fun solve(cands: Map<Nutrient, List<Cand>>, rows: List<String>, bias: Double = 0.0, polyols: Boolean = false): LabelResult {
        val keys = Nutrient.entries.filter { !cands[it].isNullOrEmpty() }
        val low = keys.associateWith { k -> cands.getValue(k).minOf { it.cost } }
        val rest = DoubleArray(keys.size + 1)
        for (i in keys.indices.reversed()) rest[i] = rest[i + 1] + low.getValue(keys[i])
        var bestCost = Double.MAX_VALUE
        var best = emptyMap<Nutrient, Cand>()
        val pick = LinkedHashMap<Nutrient, Cand>()
        fun go(i: Int, cost: Double) {
            if (cost + rest[i] >= bestCost) return // what is left can only add its cheapest options
            if (i == keys.size) {
                val used = pick.values.mapNotNull { it.src }
                val c = cost + penalty(pick.mapValues { it.value.v }, polyols) + (used.size - used.toSet().size) * W.reuse
                if (c < bestCost) {
                    bestCost = c
                    best = LinkedHashMap(pick)
                }
                return
            }
            for (c in cands.getValue(keys[i])) {
                pick[keys[i]] = c
                go(i + 1, cost + c.cost)
            }
            pick.remove(keys[i])
        }
        go(0, 0.0)

        val v = LinkedHashMap(best.mapValues { it.value.v })
        val gap = energyGap(v, polyols)
        val doubtful = best.filter { it.value.cost >= 1.4 }.keys.toMutableSet()
        if (gap != null && gap > 1) doubtful += listOf(Nutrient.KCAL, Nutrient.FAT, Nutrient.CARB, Nutrient.PROTEIN)
        doubtful += LabelResult.MANDATORY.filter { it !in v }
        val found = LabelResult.MANDATORY.count { it in v }
        return LabelResult(v, doubtful, gap?.let { it <= 1 }, if (v.isEmpty()) -1.0 else found * 3 - bestCost - bias, rows)
    }

    /** 1.0 is the largest mismatch that rounding and label tolerances explain. */
    private fun energyGap(v: Map<Nutrient, Double>, polyols: Boolean): Double? {
        val kcal = v[Nutrient.KCAL] ?: return null
        val e = 9 * (v[Nutrient.FAT] ?: return null) + 4 * (v[Nutrient.CARB] ?: return null) +
            4 * (v[Nutrient.PROTEIN] ?: return null) + 2 * (v[Nutrient.FIBER] ?: 0.0)
        // Sugar alcohols count as carbohydrate but give only 2,4 kcal/g (erythritol none).
        if (polyols && e > kcal) return max(0.0, e - 2 * v.getValue(Nutrient.CARB) - kcal) / max(9.0, 0.07 * kcal)
        val gap = abs(e - kcal) / max(9.0, 0.07 * kcal)
        // Some labels count the fibre inside the carbohydrates: "Hidratos 26 g, fibra 14 g" are 12 g with 4 kcal.
        val fiber = v[Nutrient.FIBER] ?: 0.0
        if (fiber < 3 || fiber > v.getValue(Nutrient.CARB)) return gap
        return minOf(gap, abs(e - 4 * fiber - kcal) / max(9.0, 0.07 * kcal) + W.fiberInside)
    }

    private fun penalty(v: Map<Nutrient, Double>, polyols: Boolean): Double {
        var p = 0.0
        energyGap(v, polyols)?.let { p += if (it > 1) minOf(W.sumMax, W.sumBase + it) else it * W.slope }
        fun sub(a: Nutrient, b: Nutrient) {
            val x = v[a] ?: return
            val y = v[b] ?: return
            if (x > y + 0.1) p += 5
        }
        sub(Nutrient.SAT, Nutrient.FAT)
        sub(Nutrient.SUGAR, Nutrient.CARB)
        val sum = listOf(Nutrient.FAT, Nutrient.CARB, Nutrient.PROTEIN, Nutrient.SALT).sumOf { v[it] ?: 0.0 }
        if (sum > 103) p += 8
        return p
    }
}
