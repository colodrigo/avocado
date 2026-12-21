package com.nutrigym.label

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The pieces that choose the frame, read the doubtful rows again and decide when to stop. */
class CarefulTest {
    private fun word(t: String, x: Int, y: Int, line: Int, marks: List<Mark>? = null): OcrWord {
        val w = t.length * 10f
        return OcrWord(t, floatArrayOf(x.toFloat(), y.toFloat(), x + w, y.toFloat(), x + w, y + 20f, x.toFloat(), y + 20f), line, marks)
    }
    private val rows = listOf("Energía" to "450kcal", "Grasas" to "20g", "saturadas" to "8g", "Hidratos" to "50g", "azúcares" to "30g", "Proteínas" to "10g", "Sal" to "1,2g")
    private val table = listOf(word("100g", 300, 60, 0)) + rows.flatMapIndexed { i, (n, v) -> listOf(word(n, 20, 100 + 40 * i, 1 + 2 * i), word(v, 300, 100 + 40 * i, 2 + 2 * i)) }

    @Test fun marksSurviveTheLog() {
        val m = listOf(Mark(0.991f, '8', 0.004f, 0.321f), Mark(0.5f, 'g', 0.48f, 0f))
        val back = OcrDump.read(OcrDump.write("p1", listOf(word("29", 1, 2, 3, m), word("sal", 1, 2, 4)))).single().second
        assertEquals("g", back[0].marks!![1].alt.toString())
        assertEquals(0.991f, back[0].marks!![0].p, 0.002f)
        assertEquals(0.321f, back[0].marks!![0].comma, 0.002f)
        assertNull(back[1].marks)
    }

    @Test fun blurIsLessSharp() {
        val crisp = List(20) { IntArray(400) { x -> if (x / 5 % 2 == 0) 0xffffff else 0 } }
        val soft = crisp.map { r -> IntArray(400) { x -> val g = (-4..4).map { r[(x + it).coerceIn(0, 399)] and 255 }.average().toInt(); g * 0x10101 } }
        val dim = crisp.map { r -> IntArray(400) { x -> if (r[x] == 0) 0 else 0x909090 } }
        assertTrue(sharpness(crisp) > 1.5 * sharpness(soft))
        assertEquals(sharpness(crisp), sharpness(dim), 0.05) // Less light is not less sharp.
        assertEquals(0.0, sharpness(List(5) { IntArray(100) { 0x808080 } }))
    }

    @Test fun stopsWhenNothingChanges() {
        fun r(salt: Double, ok: Boolean? = true) = LabelResult(mapOf(Nutrient.KCAL to 450.0, Nutrient.FAT to 20.0, Nutrient.SAT to 8.0, Nutrient.CARB to 50.0, Nutrient.SUGAR to 30.0, Nutrient.PROTEIN to 10.0, Nutrient.SALT to salt), setOf(Nutrient.SALT), ok, 1.0, emptyList())
        val s = Settled()
        assertFalse(s.add(r(1.2))); assertFalse(s.add(r(1.2))); assertTrue(s.add(r(1.2)))
        val t = Settled()
        assertFalse(t.add(r(1.2))); assertFalse(t.add(r(1.2))); assertFalse(t.add(r(12.0))); assertFalse(t.add(r(12.0))); assertTrue(t.add(r(12.0)))
        val u = Settled()
        repeat(5) { assertFalse(u.add(r(1.2, false))) } // What does not add up never ends by itself.
    }

    @Test fun onlyTheDoubtfulRowChanges() {
        val p = Picture(500, 420, IntArray(500 * 420) { 0xffffff })
        var strips = 0
        val out = Strips.again(p, table, setOf(Nutrient.SUGAR)) { s ->
            strips++
            // The middle of the strip, and a bit of the row above that must not count.
            val y = s.h / 2f
            fun w(t: String, x: Float, at: Float, l: Int) = OcrWord(t, floatArrayOf(x, at - 25, x + 60, at - 25, x + 60, at + 25, x, at + 25), l)
            listOf(w("azúcares", s.w * 0.05f, y, 0), w("3,0g", s.w * 0.85f, y, 0), w("99g", s.w * 0.85f, 12f, 1))
        }
        assertEquals(1, strips)
        val text = assertNotNull(out).map { it.text }
        assertTrue("3,0g" in text && "30g" !in text && "99g" !in text && "50g" in text && "10g" in text, text.toString())
        assertEquals(3.0, LabelReader.read(out).values[Nutrient.SUGAR])
    }

    @Test fun noStripsWhenMuchIsDoubtful() {
        val p = Picture(500, 420, IntArray(500 * 420))
        assertNull(Strips.again(p, table, setOf(Nutrient.FAT, Nutrient.SAT, Nutrient.CARB, Nutrient.SUGAR)) { emptyList() })
        assertNull(Strips.again(p, table, setOf(Nutrient.FIBER)) { emptyList() }) // That row is not there.
    }
}