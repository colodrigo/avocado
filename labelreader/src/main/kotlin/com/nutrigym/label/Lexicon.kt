package com.nutrigym.label

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.min

enum class Tag { ENERGY, FAT, SAT, CARB, SUGAR, FIBER, PROTEIN, SALT, SODIUM, OTHER, SERVING, PERCENT, IGNORE }

/**
 * The words of the labels of one language. A text file: one line for each kind of word, "fat: grasas grasa". The ones
 * of the app are in /diccionarios, and LEEME.md there says how to write another.
 */
class Dictionary private constructor(val id: String, val name: String, val text: String, internal val lines: Map<String, List<String>>) {
    internal val words: Map<String, Tag> = LinkedHashMap<String, Tag>().apply { for ((k, t) in TAGS) for (w in lines[k].orEmpty()) putIfAbsent(w, t) }

    companion object {
        internal val TAGS = linkedMapOf("energy" to Tag.ENERGY, "fat" to Tag.FAT, "saturated" to Tag.SAT, "carbohydrate" to Tag.CARB, "sugar" to Tag.SUGAR, "fiber" to Tag.FIBER,
            "protein" to Tag.PROTEIN, "salt" to Tag.SALT, "sodium" to Tag.SODIUM, "other" to Tag.OTHER, "serving" to Tag.SERVING, "percent" to Tag.PERCENT, "ignore" to Tag.IGNORE)
        private val MORE = setOf("added", "traces", "prepared", "negligible")
        private val NEEDED = listOf("energy", "fat", "saturated", "carbohydrate", "sugar", "protein", "salt")
        const val MOST = 64 * 1024

        /** Throws IllegalArgumentException, with what is wrong in Spanish, if it is not a dictionary. */
        fun parse(id: String, text: String): Dictionary {
            require(text.length <= MOST) { "El archivo es demasiado grande para ser un diccionario" }
            var name = ""
            val lines = LinkedHashMap<String, List<String>>()
            text.removePrefix("\uFEFF").lines().forEachIndexed { n, raw ->
                val l = raw.trim()
                if (l.isEmpty() || l.startsWith("#")) return@forEachIndexed
                val key = l.substringBefore(':', "").trim().lowercase()
                require(key == "name" || key in TAGS || key in MORE) { "No se entiende la línea ${n + 1}" }
                val rest = l.substringAfter(':').trim()
                if (key == "name") name = rest.take(40) else lines[key] = lines[key].orEmpty() + rest.split(Regex("\\s+")).map(Lexicon::normalize).filter { it.length in 2..40 }
            }
            require(name.isNotEmpty()) { "Falta la línea «name», con el nombre del idioma" }
            val missing = NEEDED.filter { lines[it].isNullOrEmpty() }
            require(missing.isEmpty()) { "Faltan palabras en: ${missing.joinToString()}" }
            return Dictionary(id, name, text, lines)
        }
    }
}

/** What the words of a label mean, in the languages in use. Matching tolerates OCR slips. */
object Lexicon {
    /** Those inside the app. */
    val IDS = listOf("es", "ca", "eu", "gl", "en", "pt", "fr", "it", "de", "nl", "no", "sv", "da", "fi", "pl", "cs", "hu", "ro", "hr", "tr")
    private val read = java.util.concurrent.ConcurrentHashMap<String, Dictionary>()
    fun inside(id: String): Dictionary? = if (id !in IDS) null else read.getOrPut(id) { Dictionary.parse(id, Lexicon::class.java.getResourceAsStream("/labels/$id.txt")!!.use { it.readBytes() }.decodeToString()) }

    private class Words(private val l: List<Dictionary>) {
        val words = LinkedHashMap<String, Tag>().apply {
            // The same word in two languages: what matters wins, then the first language.
            for (d in l) for ((w, t) in d.words) { val old = this[w]; if (old == null || old > Tag.SODIUM && t <= Tag.SODIUM) this[w] = t }
        }
        val byLength = words.entries.groupBy { it.key.length }
        private fun all(k: String) = l.flatMap { it.lines[k].orEmpty() }.distinct()
        val added = all("added").toSet(); val traces = all("traces").toSet(); val prepared = all("prepared"); val negligible = all("negligible")
        /** The words already looked for, with what they were (-1: nothing): every frame of the camera reads them again. */
        val seen = java.util.concurrent.ConcurrentHashMap<String, Int>()
    }
    @Volatile private var now: Words? = null
    private fun set() = now ?: Words(IDS.mapNotNull(::inside)).also { now = it }
    fun useAll() { now = null }
    /** From now on only these languages. */
    fun use(l: List<Dictionary>) { now = Words(l) }

    private val MARKS = Regex("\\p{M}+")
    fun normalize(s: String): String {
        val n = Normalizer.normalize(s.lowercase(java.util.Locale.ROOT).replace("ß", "ss"), Normalizer.Form.NFD).replace(MARKS, "")
        if (n.all { it.code < 128 }) return n
        // Letters that are not a letter and a mark.
        return buildString { for (ch in n) when (ch) { 'ł' -> append('l'); 'ø' -> append('o'); 'đ' -> append('d'); 'ı' -> append('i'); 'æ' -> append("ae"); 'œ' -> append("oe"); else -> append(ch) } }
    }

    /** "añadidos": a part of the sugars. */
    internal fun added(word: String) = normalize(word) in set().added
    internal fun traces(word: String) = normalize(word) in set().traces
    /** The start of "preparado", "cocinado". */
    internal fun prepared(word: String) = normalize(word).let { w -> set().prepared.any { w.startsWith(it) } }
    /** Where "insignificante" ends in a text already normalized, or -1. */
    internal fun negligible(text: String): Int = set().negligible.mapNotNull { w -> text.indexOf(w).takeIf { it >= 0 }?.let { it + w.length } }.minOrNull() ?: -1

    private fun allowed(len: Int) = when {
        len <= 4 -> 0
        len <= 6 -> 1
        len <= 9 -> 2
        else -> 3
    }

    fun tag(word: String): Tag? {
        val s = set()
        val w = normalize(word).trim { !it.isLetterOrDigit() }
            .replace('0', 'o').replace('1', 'l').replace('5', 's').replace('|', 'l')
        if (w.length < 2) return null
        s.words[w]?.let { return it }
        if (w == "sai" && s.words["sal"] == Tag.SALT) return Tag.SALT
        s.seen[w]?.let { return if (it < 0) null else Tag.entries[it] }
        return near(s, w).also { if (s.seen.size > 4096) s.seen.clear(); s.seen[w] = it?.ordinal ?: -1 }
    }

    private fun near(s: Words, w: String): Tag? {
        var best: Tag? = null
        var bestScore = 1.0
        for (len in (w.length - 3)..(w.length + 3)) {
            for ((k, t) in s.byLength[len] ?: continue) {
                val max = min(allowed(k.length), allowed(w.length))
                if (max == 0 || abs(k.length - w.length) > max) continue
                val d = distance(w, k, max)
                if (d > max) continue
                val score = d.toDouble() / k.length
                if (score < bestScore) {
                    bestScore = score
                    best = t
                }
            }
        }
        return best
    }

    private fun distance(a: String, b: String, max: Int): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            var low = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                low = min(low, cur[j])
            }
            if (low > max) return max + 1
            prev = cur
        }
        return prev[b.length]
    }
}
