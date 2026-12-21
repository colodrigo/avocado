package com.nutrigym.label

import java.io.File
import kotlin.math.abs

/**
 * Scores the reader against the label library.
 * Usage: bench <bench folder> [code]   (with a code it prints that label in detail)
 *
 * sample.tsv holds the Open Food Facts values, which contain mistakes. truth.tsv holds the values
 * checked by eye against the photo and wins over them. excluded.tsv lists the photos no reader could use.
 */
fun main(args: Array<String>) {
    val dir = File(args[0])
    // -Dlang=es,en: only those dictionaries.
    System.getProperty("lang")?.let { l -> Lexicon.use(l.split(",").map { Lexicon.inside(it)!! }) }
    val order = Nutrient.entries
    if (args.getOrNull(1) == "regions") {
        // Labels whose table is not found in the first reading, as it is and with the phone held sideways.
        for (turn in listOf(0, 90, 180, 270)) {
            var all = 0; var lost = 0; val names = ArrayList<String>()
            for (f in File(dir, System.getProperty("ocr", "ocr")).listFiles()!!.filter { it.extension == "tsv" }) {
                val w = OcrDump.read(f.readText()).firstOrNull { it.first == "plain" }?.second ?: continue
                val t = w.map { o -> OcrWord(o.text, FloatArray(8) { i -> val x = o.corners[i / 2 * 2]; val y = o.corners[i / 2 * 2 + 1]
                    when (turn) { 0 -> if (i % 2 == 0) x else y; 90 -> if (i % 2 == 0) -y else x; 180 -> if (i % 2 == 0) -x else -y; else -> if (i % 2 == 0) y else -x } }, o.line) }
                all++
                if (Region.find(t) == null) { lost++; names += "${f.nameWithoutExtension}(${w.size}w ${LabelReader.read(w).values.size}v)" }
            }
            println("turn $turn: no table in $lost of $all" + if (turn == 0) "\n  " + names.joinToString(" ") else "")
        }
        return
    }
    if (args.getOrNull(1) == "pretend") {
        // What Main.kt of paddle leaves with "pretend": the flat label is the answer.
        val good = java.util.TreeMap<String, Int>(); var labels = 0; var plain = 0; var silly = 0; var joined = 0; var wrong = 0; var none = 0; var hasty = 0
        for (f in dir.listFiles()!!.filter { it.extension == "tsv" }) {
            val p = OcrDump.read(f.readText()).toMap()
            val want = LabelReader.read(p.getValue("flat"))
            if (!want.complete || want.consistent != true) continue
            labels++
            for (n in p.keys.filter { it.startsWith("s") }) if (LabelReader.read(p.getValue(n)).values == want.values) good.merge(n, 1, Int::plus)
            val views = p.filterKeys { it.startsWith("v") }.values.toList()
            val r = LabelReader.best(views)
            // Without turning: the pack still, facing the camera, or in the luckiest position.
            fun whole(x: LabelResult) = x.complete && x.consistent == true
            val one = views.map { LabelReader.read(it) }
            val still = one[one.size / 2]
            good.merge("quieto de frente: " + if (still.values == want.values) "perfecta" else if (whole(still)) "con error" else "incompleta", 1, Int::plus)
            good.merge("quieto en la mejor posicion: " + if (one.any { it.values == want.values }) "perfecta" else if (one.any(::whole)) "con error" else "incompleta", 1, Int::plus)
            good.merge("girando sin unir: " + if (r.values == want.values) "perfecta" else if (whole(r)) "con error" else "incompleta", 1, Int::plus)
            val w = if (whole(r)) r else Turning().let { q -> for ((k, v) in views.withIndex()) { q.add(v, LabelReader.best(views.take(k + 1).takeLast(5))); if (q.result != null) break }; q.result ?: r }
            good.merge("girando y uniendo: " + if (w.values == want.values) "perfecta" else if (whole(w)) "con error" else "incompleta", 1, Int::plus)
            if (r.complete && r.consistent == true) {
                if (r.values == want.values) plain++ else { silly++; println("${f.nameWithoutExtension} sin unir mal: ${order.filter { r.values[it] != want.values[it] }.map { "$it${if (it in r.doubtful) "?" else "!!"}" }}") }
                val early = Turning()
                for ((k, v) in views.withIndex()) { early.add(v, LabelReader.best(views.take(k + 1).takeLast(5))); if (early.result != null) { hasty++; if (early.result!!.values != r.values) println("${f.nameWithoutExtension} SE ADELANTA en la vista ${k + 1}: ${early.result!!.values} y esperando ${r.values}"); break } }
                continue
            }
            // As the app: view after view, until two joins say the same.
            val turning = Turning()
            for ((k, v) in views.withIndex()) { turning.add(v, LabelReader.best(views.take(k + 1).takeLast(5))); if (turning.result != null) break }
            val s = Stitch.join(views)
            val j = turning.result
            if (j == null || !j.complete || j.consistent != true) { none++; if (args.size > 2) println("${f.nameWithoutExtension} NO: ${s?.second} vistas, ${s?.let { LabelReader.read(it.first).values }} quiere ${want.values}" + if (args[2] == "filas") s?.let { "\n   " + Layout.rows(it.first).joinToString("\n   ") } else "") }
            else if (j.values == want.values) joined++ else { wrong++; println("${f.nameWithoutExtension} MAL: ${j.values} quiere ${want.values}") }
        }
        println("$labels etiquetas; letra: $good\ngirando: sin unir bien $plain, mal $silly; las demas, unidas bien $joined, unidas mal $wrong, sin resultado $none; se adelanta en $hasty")
        return
    }
    if (args.getOrNull(1) == "replay") {
        // A scan made with the camera, frame by frame, with the rules of Live.kt: when would it have ended?
        val searched = ArrayList<List<OcrWord>>()
        val google = ArrayList<Triple<String, List<OcrWord>, Double>>()
        val paddle = ArrayList<Triple<String, List<OcrWord>, Double>>()
        val rows = ArrayList<Triple<String, List<OcrWord>, Double>>()
        val settled = Settled()
        for ((n, w) in OcrDump.read(File(dir, "words.tsv").readText())) {
            if (n.startsWith("q")) searched += w
            if (n.startsWith("q")) println("$n " + LabelReader.onlyEnergy(paddle.map { it.second } + searched)?.values)
            if (n.startsWith("q") || n.startsWith("s")) continue
            val to = if (n.startsWith("p")) paddle else if (n.startsWith("z")) rows else google
            to += Triple(n, w, LabelReader.read(w).score)
            if (to.size > (if (to === paddle) 5 else if (to === rows) 3 else 6)) to.remove(to.minByOrNull { it.third }!!)
            if (to === google) continue
            val set = (google + rows + paddle).map { it.first to it.second }
            val only = if (paddle.size >= 2) LabelReader.onlyEnergy(paddle.map { it.second }) else null
            val r = only ?: vote(set)
            val end = paddle.size >= 2 && google.size >= 2 && r.complete && r.consistent == true && r.doubtful.isEmpty()
            println("$n ${if (end) "ENDS" else "    "} " + order.joinToString(" ") { (r.values[it]?.toString() ?: "-") + if (it in r.doubtful) "?" else "" })
            if (end) break
            if (settled.add(r)) { println("$n SAME"); break }
        }
        return
    }
    // -Docr=folders (joined, comma separated, inside the bench folder)  -Dpasses=names to use (turns are always used)
    val ocrDirs = System.getProperty("ocr", "ocr").split(",").map { File(dir, it) }
    val only = System.getProperty("passes")?.split(",")?.toSet()
    // Raw jobs (crops) hold a single pass called "plain": they take the name of their folder.
    fun passesOf(code: String) = ocrDirs.mapNotNull { File(it, "$code.tsv").takeIf { f -> f.exists() } }
        .flatMap { f -> OcrDump.read(f.readText()).map { (n, w) -> (if (n == "plain" && f.parentFile.name.startsWith("c")) f.parentFile.name else n) to w } }.distinctBy { it.first }
        .filter { only == null || it.first in only || it.first.startsWith("turn") }
    fun table(name: String, first: Int): Map<String, List<Double?>> = File(dir, name).takeIf { it.exists() }
        ?.readLines()?.drop(1)?.filter { it.isNotBlank() }?.associate { l ->
            val c = l.split('\t')
            c[0] to List(8) { i -> c.getOrNull(first + i)?.trim()?.toDoubleOrNull() }
        } ?: emptyMap()

    // sample.tsv: code image name category kcal kj fat sat carb sugar fiber protein salt
    val off = File(dir, "sample.tsv").readLines().drop(1).associate { l ->
        val c = l.split('\t')
        c[0] to listOf(4, 6, 7, 8, 9, 10, 11, 12).map { c[it].toDoubleOrNull() }
    }
    val truth = table("truth.tsv", 1)
    val excluded = File(dir, "excluded.tsv").takeIf { it.exists() }?.readLines()?.map { it.split('\t')[0] }?.toSet() ?: emptySet()

    // The first 300 of the random sample are for tuning; the other 200 are the exam, scored but never listed.
    val tuning = (if (System.getProperty("fresh") != null) emptySet() else off.keys.take(300).toSet())
    val exam = args.getOrNull(1) == "exam"

    if (args.size > 1 && !exam) {
        val want = (truth[args[1]] ?: off[args[1]])!!
        val passes = passesOf(args[1])
        val brief = System.getProperty("brief") != null
        val scored = passes.map { (n, w) -> Triple(n, LabelReader.read(w), w) }
        val best = scored.maxByOrNull { it.second.score }
        for ((n, r, _) in scored) {
            if (brief && n.startsWith("turn") && r.score < 8) continue
            if (!brief || n == best?.first) r.rows.forEach { println("   $it".take(130)) }
            println("%-9s%5.1f %-5s ".format(n, r.score, r.consistent) + order.joinToString(" ") { (r.values[it]?.toString() ?: "-").removeSuffix(".0").padEnd(6) })
        }
        val all = vote(passes)
        println("RESULT                " + order.joinToString(" ") { (all.values[it]?.toString() ?: "-").removeSuffix(".0").padEnd(6) })
        println("WANT                  " + want.joinToString(" ") { (it?.toString() ?: "-").removeSuffix(".0").padEnd(6) })
        return
    }
    System.getProperty("w")?.split(",")?.filter { it.isNotBlank() }?.forEach { LabelReader.W.set[it.substringBefore("=")] = it.substringAfter("=").toDouble() }

    if (System.getProperty("pick") != null) {
        // Which passes are worth making: drops them one at a time while the score holds.
        val set = tuning.filter { it !in excluded && File(ocrDirs[0], "$it.tsv").exists() }.map { c -> (truth[c] ?: off[c]!!) to passesOf(c) }
        val names = set.flatMap { it.second }.map { it.first }.filter { !it.startsWith("turn") && it != "plain" && it !in KEEP }.distinct().toMutableList()
        fun score(use: List<String>): Pair<Int, Int> {
            val l = set.parallelStream().map { (want, p) ->
                val r = vote(p.filter { it.first in use || it.first == "plain" || it.first in KEEP || it.first.startsWith("turn") })
                order.withIndex().count { (i, n) -> val w = want[i]; w != null && n != Nutrient.FIBER && (r.values[n]?.let { abs(it - w) <= if (n == Nutrient.KCAL) 1.01 else 0.011 } != true) }
            }.toList()
            return l.count { it == 0 } to l.sum()
        }
        println("all ${score(names)} $names")
        while (names.size > 0) {
            val (out, s) = names.map { n -> n to score(names - n) }.maxByOrNull { it.second.first * 4 - it.second.second }!!
            names -= out
            println("$s without $out -> ${names.joinToString(",")}")
        }
        return
    }

    if (args.getOrNull(1) == "tune" || System.getProperty("tune") != null) {
        // Coordinate search of the weights, on the tuning labels only.
        val set = tuning.filter { it !in excluded && File(ocrDirs[0], "$it.tsv").exists() }.map { c -> (truth[c] ?: off[c]!!) to passesOf(c) }
        fun score(): Pair<Int, Int> {
            val l = set.parallelStream().map { (want, p) ->
                val r = vote(p)
                order.withIndex().count { (i, n) -> val w = want[i]; w != null && n != Nutrient.FIBER && (r.values[n]?.let { abs(it - w) <= if (n == Nutrient.KCAL) 1.01 else 0.011 } != true) }
            }.toList()
            return l.count { it == 0 } to l.sum()
        }
        vote(set[0].second)
        var best = score()
        println("start $best ${LabelReader.W.set}")
        repeat(2) {
            for (k in LabelReader.W.set.keys.toList()) for (m in listOf(0.5, 0.7, 1.4, 2.0)) {
                val old = LabelReader.W.set.getValue(k)
                LabelReader.W.set[k] = old * m
                val s = score()
                if (s.first * 4 - s.second > best.first * 4 - best.second) { best = s; println("$best  $k=${old * m}") } else LabelReader.W.set[k] = old
            }
        }
        println("end $best " + LabelReader.W.set.map { (k, v) -> "$k=$v" }.joinToString(","))
        return
    }

    var labels = 0
    var good = 0
    var fields = 0
    var fieldsGood = 0
    var silent = 0
    var clean = 0 // right and nothing to check
    var marks = 0
    var silentFields = 0
    val report = StringBuilder("code\tstatus\tchecked\tconsistent\tdetail\n")
    for (f in ocrDirs[0].listFiles()!!.filter { it.extension == "tsv" }.sortedBy { it.name }) {
        val code = f.nameWithoutExtension
        if (code in excluded || (code in tuning) == exam) continue
        val want = truth[code] ?: off[code] ?: continue
        val r = System.getProperty("app")?.let { app(passesOf(code), it.split(",")) } ?: vote(passesOf(code))
        val wrong = ArrayList<String>()
        var hidden = false
        order.forEachIndexed { i, n ->
            val w = want[i] ?: return@forEachIndexed
            val g = r.values[n]
            if (n == Nutrient.FIBER && (g == null && w == 0.0 || code !in truth)) return@forEachIndexed
            fields++
            // The old values of the source went from salt to sodium with 2.54 and back with 2.5: "1,6 g" is kept as 1.575.
                val ok = g != null && (abs(g - w) <= (if (n == Nutrient.KCAL) 1.01 else 0.011) || n == Nutrient.SALT && System.getProperty("fresh") != null && abs(g * 2.5 / 2.54 - w) <= 0.006)
            if (ok) fieldsGood++ else {
                wrong += "$n=$g(want $w)"
                if (n !in r.doubtful) { hidden = true; silentFields++; wrong[wrong.size - 1] += "!!" }
            }
        }
        labels++
        marks += r.doubtful.size
        if (wrong.isEmpty() && r.doubtful.isEmpty()) clean++
        if (wrong.isEmpty()) good++ else if (hidden) silent++
        report.append("$code\t${if (wrong.isEmpty()) "OK" else "BAD"}\t${code in truth}\t${r.consistent}\t${wrong.joinToString(" ")}\n")
    }
    File(dir, if (exam) "report-exam.tsv" else "report.tsv").writeText(report.toString())
    println("labels fully right: $good / $labels = ${"%.1f".format(100.0 * good / labels)}%")
    println("values right:       $fieldsGood / $fields = ${"%.1f".format(100.0 * fieldsGood / fields)}%")
    if (System.getProperty("app") != null) println("passes per photo: ${"%.1f".format(made.toDouble() / labels)}")
    println("wrong without a warning to the user: $silent labels, $silentFields values; right with nothing to check: $clean; marks per label ${"%.2f".format(marks.toDouble() / labels)}")
}

private var made = 0

/** What the phone does: one pass after another until the label is clear. */
private fun app(passes: List<Pair<String, List<OcrWord>>>, order: List<String>): LabelResult {
    val least = System.getProperty("least")?.toInt() ?: 1
    val use = ArrayList<Pair<String, List<OcrWord>>>()
    var r: LabelResult? = null
    for (p in passes.filter { it.first == "plain" } + order.flatMap { n -> passes.filter { it.first == n || n == "turn" && it.first.startsWith("turn") } }) {
        use += p
        made++
        r = vote(use)
        if (use.size >= least && r.complete && r.consistent == true && r.doubtful.isEmpty()) break
    }
    return r ?: LabelReader.read(emptyList())
}

/** Passes of the second engine are named p1, p2... and count -Dtrust times as much. */
private val trust = System.getProperty("trust")?.toDouble() ?: 2.0
private fun trustOf(name: String) = if (Regex("p\\d+").matches(name)) trust else 1.0
private fun vote(p: List<Pair<String, List<OcrWord>>>) = LabelReader.best(p.map { it.second }, p.map { trustOf(it.first) })
private val KEEP = setOf("p1", "p2", "p3")
