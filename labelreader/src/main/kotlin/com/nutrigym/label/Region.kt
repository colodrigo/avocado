package com.nutrigym.label

import kotlin.math.max

/**
 * Where the nutrition table is, once straightened. The app cuts it out, undoes the bend of the pack and
 * reads it again at the letter size the OCR likes best.
 */
class Region(val frame: Frame, val x0: Double, val y0: Double, val x1: Double, val y1: Double, val letter: Double) {

    companion object {
        private val KCAL = Regex("\\d\\s?k(j|cal)", RegexOption.IGNORE_CASE)
        private val NAMES = setOf(Tag.ENERGY, Tag.FAT, Tag.SAT, Tag.CARB, Tag.SUGAR, Tag.FIBER, Tag.PROTEIN, Tag.SALT, Tag.SODIUM)

        fun find(words: List<OcrWord>): Region? {
            val (rows, frame) = Layout.straighten(words)
            // Rows that name nutrients, in groups that are close together; the group with most names is the table.
            val named = rows.map { r -> r to r.words.flatMap { w -> w.text.split('/', '-', ':', '.').mapNotNull { Lexicon.tag(it) } }.filter { it in NAMES }.toSet() }
                .filter { it.second.isNotEmpty() }
            val groups = ArrayList<MutableList<Pair<Row, Set<Tag>>>>()
            for (n in named) {
                val g = groups.lastOrNull()
                if (g != null && n.first.y - g.last().first.y < 6 * n.first.h) g += n else groups += mutableListOf(n)
            }
            val names = groups.maxByOrNull { l -> l.flatMap { it.second }.toSet().size } ?: return null
            // Beer prints only its energy, and in small print most names may be lost: the kJ/kcal pair gives the place away.
            val few = names.flatMap { it.second }.toSet().size < 3
            val g = if (!few) names else groups.firstOrNull { l -> l.any { (r, t) -> Tag.ENERGY in t && KCAL.containsMatchIn(r.toString()) } } ?: return null
            val h = g.flatMap { it.first.words }.map { it.h }.sorted().let { it[it.size / 2] }
            val top = g.first().first.y - (if (few) 7 else 3.5).toDouble() * h
            val bottom = g.last().first.y + (if (few) 9 else 3.5).toDouble() * h
            val inside = rows.filter { it.y in top..bottom }.flatMap { it.words }
            val x0 = inside.minOf { it.x0 } - h
            val x1 = inside.maxOf { it.x1 } + h
            // Numbers may have been missed altogether: leave room on the right.
            val room = if (inside.count { w -> w.text.any { it.isDigit() } } < 6) 0.5 * (x1 - x0) else 0.08 * (x1 - x0)
            return Region(frame, x0, top, max(x1 + room, x0 + 1), bottom, h)
        }
    }
}
