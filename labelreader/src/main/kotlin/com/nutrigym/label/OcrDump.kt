package com.nutrigym.label

/** Text format for saved OCR results: "#pass name" starts a pass, then line, text and 8 corner values per word. */
object OcrDump {
    fun write(name: String, words: List<OcrWord>): String = buildString {
        append("#pass ").append(name).append('\n')
        for (w in words) {
            append(w.line).append('\t').append(w.text.replace(Regex("\\s"), ""))
            for (c in w.corners) append('\t').append(c.toInt())
            if (w.marks != null && w.text.any { it.isDigit() }) append('\t').append(w.marks.joinToString(";") { "${(it.p * 1000).toInt()}:${it.alt}:${(it.altP * 1000).toInt()}:${(it.comma * 1000).toInt()}" })
            append('\n')
        }
    }

    private val MARK = Regex("(\\d+):(.):(\\d+):(\\d+)")

    fun read(s: String): List<Pair<String, List<OcrWord>>> {
        val out = ArrayList<Pair<String, MutableList<OcrWord>>>()
        for (l in s.lineSequence()) {
            if (l.startsWith("#pass ")) {
                out += l.substring(6) to ArrayList()
                continue
            }
            val c = l.split('\t')
            if (c.size !in 10..11) continue
            out.last().second += OcrWord(c[1], FloatArray(8) { c[it + 2].toFloat() }, c[0].toInt(), c.getOrNull(10)?.split(';')?.mapNotNull { MARK.matchEntire(it)?.destructured?.let { (p, a, q, k) -> Mark(p.toInt() / 1000f, a[0], q.toInt() / 1000f, k.toInt() / 1000f) } })
        }
        return out
    }
}
