package com.nutrigym.label

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A round pack: the names in one view, the amounts in another, and something in common between both. */
class StitchTest {
    private val rows = listOf(
        listOf("Información", "nutricional", "por", "100g"), listOf("Energía", "", "1890kJ", "450kcal"), listOf("Grasas", "totales", "", "20,4g"),
        listOf("saturadas", "", "", "8,1g"), listOf("Hidratos", "carbono", "", "50,2g"), listOf("azúcares", "", "", "30,3g"),
        listOf("Proteínas", "", "", "16,4g"), listOf("Sal", "", "", "1,25g"))
    private val xs = listOf(20, 180, 420, 560)

    /** The columns [from]..[to] of the table, moved, at another size, and with the rows of [skip] lost. */
    private fun view(columns: IntRange, k: Float = 1f, dx: Float = 0f, dy: Float = 0f, skip: Set<Int> = emptySet(), words: List<List<String>> = rows): List<OcrWord> {
        val out = ArrayList<OcrWord>()
        for ((i, r) in words.withIndex()) for (c in columns) {
            if (r[c].isEmpty() || i in skip) continue
            val x = (xs[c] * k + dx); val y = (60 + 40 * i) * k + dy; val w = r[c].length * 10 * k; val h = 20 * k
            out += OcrWord(r[c], floatArrayOf(x, y, x + w, y, x + w, y + h, x, y + h), i * 10 + c)
        }
        return out
    }
    private val full = mapOf(Nutrient.KCAL to 450.0, Nutrient.FAT to 20.4, Nutrient.SAT to 8.1, Nutrient.CARB to 50.2, Nutrient.SUGAR to 30.3, Nutrient.PROTEIN to 16.4, Nutrient.SALT to 1.25)
    /** Names whole; their end and some amounts; the amounts. */
    private val middle = rows.map { r -> listOf(r[0].takeLast(7), r[1], r[2], r[3]) }

    @Test fun threeViewsMakeOneTable() {
        val (words, n) = assertNotNull(Stitch.join(listOf(view(0..1), view(0..3, 1.1f, -90f, 14f, setOf(2, 5), middle), view(1..3, 0.95f, -200f, 5f))))
        assertEquals(3, n)
        assertEquals(full, LabelReader.read(words).values)
    }

    @Test fun nothingInCommonNoJoin() {
        assertNull(Stitch.join(listOf(view(0..0), view(3..3))))
        assertNull(Stitch.join(listOf(view(0..3))))
    }

    @Test fun aRowOutOfPlaceIsNotAccepted() {
        // Two amounts in each other's row: another label, or another column.
        val moved = rows.mapIndexed { i, r -> listOf(r[0], r[1], r[2], when (i) { 2 -> rows[5][3]; 5 -> rows[2][3]; else -> r[3] }) }
        assertNull(Stitch.join(listOf(view(0..3), view(3..3, words = moved))))
    }

    @Test fun twiceTheSameAndAlwaysToCheck() {
        val t = Turning()
        val poor = LabelResult(emptyMap(), emptySet(), null, 0.0, emptyList())
        val join = view(0..3, 1.1f, -90f, 14f, setOf(2, 5), middle)
        t.add(view(0..1), poor); t.add(join, poor); t.add(view(1..3), poor)
        assertNull(t.result) // Only once.
        t.add(view(1..3, 1.05f, -190f, 9f), poor)
        val r = assertNotNull(t.result)
        assertEquals(full, r.values)
        assertTrue(r.joined >= 3)
        assertEquals(full.keys, r.doubtful)
    }

    @Test fun notNeededWhenOneViewIsEnough() {
        val t = Turning()
        val good = LabelReader.read(view(0..3))
        assertTrue(good.complete)
        repeat(5) { t.add(view(0..3), good) }
        assertNull(t.result)
    }
}
