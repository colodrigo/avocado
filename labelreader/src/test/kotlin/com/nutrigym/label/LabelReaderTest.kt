package com.nutrigym.label

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals

class LabelReaderTest {
    /** Cells are placed at column x; every cell is its own OCR line, as ML Kit tends to do in tables. */
    private fun page(rows: List<List<Pair<Int, String>>>, warp: (Double, Double) -> Pair<Double, Double> = { x, y -> x to y }): List<OcrWord> {
        val out = ArrayList<OcrWord>()
        var line = 0
        rows.forEachIndexed { r, cells ->
            for ((x, text) in cells) {
                var px = x.toDouble()
                for (w in text.split(' ')) {
                    val x1 = px + w.length * 11
                    val y = r * 34.0
                    val c = listOf(px to y, x1 to y, x1 to y + 22, px to y + 22).map { warp(it.first, it.second) }
                    out += OcrWord(w, c.flatMap { listOf(it.first.toFloat(), it.second.toFloat()) }.toFloatArray(), line)
                    px = x1 + 8
                }
                line++
            }
        }
        return out
    }

    private val table = listOf(
        listOf(0 to "Información nutricional", 420 to "Por 30 g", 600 to "Por 100 g"),
        listOf(0 to "Valor energético", 420 to "465 kJ / 111 kcal", 620 to "1550 kJ / 367 kcal"),
        listOf(0 to "Grasas", 420 to "1,1 g", 620 to "3,5 g"),
        listOf(0 to "de las cuales saturadas", 420 to "0,2 g", 620 to "0,5 g"),
        listOf(0 to "Hidratos de carbono", 420 to "19 g", 620 to "63 g"),
        listOf(0 to "de los cuales azúcares", 420 to "0,3 g", 620 to "1,0 g"),
        listOf(0 to "Fibra alimentaria", 420 to "3,0 g", 620 to "10 g"),
        listOf(0 to "Proteínas", 420 to "3,6 g", 620 to "12 g"),
        listOf(0 to "Sal", 420 to "0,01 g", 620 to "0,02 g"),
    )
    private val want = listOf(367.0, 3.5, 0.5, 63.0, 1.0, 10.0, 12.0, 0.02)

    private fun check(words: List<OcrWord>, expected: List<Double> = want) {
        val r = LabelReader.read(words)
        assertEquals(expected, Nutrient.entries.map { r.values[it] }, r.rows.joinToString("\n"))
    }

    @Test fun picksThePer100Column() = check(page(table))

    @Test fun tilted() = check(page(table) { x, y ->
        val a = 12 * PI / 180
        (x * cos(a) - y * sin(a)) to (x * sin(a) + y * cos(a))
    })

    @Test fun bentLikeACan() = check(page(table) { x, y -> x to y + 60 * ((x - 400) / 400) * ((x - 400) / 400) })

    @Test fun runningText() = check(page(listOf(
        listOf(0 to "Valores medios por 100 g: Valor energético 1550 kJ /"),
        listOf(0 to "367 kcal; Grasas 3,5 g, de las cuales saturadas"),
        listOf(0 to "0,5 g; Hidratos de carbono 63 g, de los cuales azúcares"),
        listOf(0 to "1,0 g; Fibra 10 g; Proteínas 12 g; Sal 0,02 g."),
    )))

    @Test fun damagedLetters() = check(page(listOf(
        listOf(0 to "Va1or energét1co", 420 to "1550 kJ / 367 kcal"),
        listOf(0 to "Gra5as", 420 to "3,59"),
        listOf(0 to "de 1as cua1es saturada5", 420 to "O,5 g"),
        listOf(0 to "Hidrat0s de carbon0", 420 to "63 g"),
        listOf(0 to "azucaies", 420 to "1,0 g"),
        listOf(0 to "Fibia", 420 to "10 g"),
        listOf(0 to "Proteinos", 420 to "12 g"),
        listOf(0 to "Sal", 420 to "0,02 g"),
    )))

    private fun values(words: List<OcrWord>) = LabelReader.read(words).values

    @Test fun negligibleAmountsAreZero() {
        val v = values(page(listOf(
            listOf(0 to "Valor energético", 420 to "90 kJ / 21 kcal"),
            listOf(0 to "Hidratos de carbono", 420 to "3,7 g"),
            listOf(0 to "de los cuales azúcares", 420 to "2,9 g"),
            listOf(0 to "Proteínas", 420 to "0,9 g"),
            listOf(0 to "Sal", 420 to "0,3 g"),
            listOf(0 to "Contiene cantidades insignificantes de"),
            listOf(0 to "grasas y grasas saturadas."),
        )))
        assertEquals(0.0, v[Nutrient.FAT])
        assertEquals(0.0, v[Nutrient.SAT])
        assertEquals(2.9, v[Nutrient.SUGAR])
    }

    @Test fun addedSugarsAndSodium() {
        val v = values(page(listOf(
            listOf(0 to "Por 100 g", 420 to "100 g"),
            listOf(0 to "Valor energético", 420 to "1805 kJ / 428 kcal"),
            listOf(0 to "Grasas", 420 to "11,6 g"),
            listOf(0 to "saturadas", 420 to "11,3 g"),
            listOf(0 to "Hidratos de carbono", 420 to "71,8 g"),
            listOf(0 to "Azúcares", 420 to "52,7 g"),
            listOf(0 to "Azúcares añadidos", 420 to "41,3 g"),
            listOf(0 to "Proteínas", 420 to "7,3 g"),
            listOf(0 to "Sodio", 420 to "1000 mg"),
        )))
        assertEquals(52.7, v[Nutrient.SUGAR])
        assertEquals(2.5, v[Nutrient.SALT])
    }

    /** A can of cola: no fibre on the label, "0 g" read as "0 6", almost no energy. */
    @Test fun colaCanHasNoFibreAndNoDoubts() {
        val can = page(listOf(
            listOf(0 to "Por:", 420 to "100 ml", 640 to "330 ml"),
            listOf(0 to "Valor energético:", 420 to "0.9 kJ /", 640 to "3 kJ /"),
            listOf(420 to "0.2 kcal", 640 to "1 kcal"),
            listOf(0 to "Grasas:", 420 to "0 g", 640 to "0 g"),
            listOf(0 to "de las cuales saturadas:", 420 to "0 6", 640 to "0 8"),
            listOf(0 to "Hidratos de carbono:", 420 to "0 6", 640 to "0 6"),
            listOf(0 to "de los cuales azúcares:", 420 to "0 g", 640 to "0 6"),
            listOf(0 to "Proteínas:", 420 to "0 6", 640 to "0 g"),
            listOf(0 to "Sal:", 420 to "0.02 g", 640 to "0.07 g"),
        ))
        val r = LabelReader.best(listOf(can, can, can, can), listOf(1.0, 1.0, 2.0, 2.0))
        assertEquals(null, r.values[Nutrient.FIBER])
        assertEquals(0.2, r.values[Nutrient.KCAL])
        assertEquals(0.02, r.values[Nutrient.SALT])
        assertEquals(emptySet<Nutrient>(), r.doubtful)
    }

    private val beer = page(listOf(
        listOf(0 to "CERVEZA EXTRA. Ingredientes: agua, malta de cebada, arroz,"),
        listOf(0 to "maíz, almidón de maíz y lúpulo. Alc. 7,2% Vol."),
        listOf(0 to "Valor energético por 100 ml: 276 kJ / 66 kcal"),
    ))

    @Test fun beerCarriesOnlyItsEnergy() {
        assertEquals(true, Region.find(beer) != null)
        assertEquals(mapOf(Nutrient.KCAL to 66.0), LabelReader.onlyEnergy(listOf(beer, beer))?.values)
        assertEquals(null, LabelReader.onlyEnergy(listOf(beer)))
        assertEquals(null, LabelReader.onlyEnergy(listOf(beer, beer, page(table))))
    }

    /** Anis: no word "energy", and the glass comes first. */
    @Test fun spiritsCountPer100ml() {
        val anis = page(listOf(
            listOf(0 to "RECICLA", 420 to "ANÍS"),
            listOf(0 to "=388kj/92Kcal"),
            listOf(0 to "100ml=1293kj/308Kcal"),
            listOf(0 to "70cle35%vol"),
        ))
        assertEquals(mapOf(Nutrient.KCAL to 308.0), LabelReader.onlyEnergy(listOf(anis, anis))?.values)
    }

    /** Cheese in narrow letters: "23 g" read as "Bg", "2,8 g" as "280". */
    @Test fun touchingDigitsAreSolvedByTheSum() {
        val p = page(listOf(
            listOf(0 to "Valores Nutricionales Medios por 100 g"),
            listOf(0 to "Valor Energético", 420 to "1762 kl/425 Kcal"),
            listOf(0 to "Grasas", 420 to "360"),
            listOf(0 to "De las cuales saturadas", 420 to "Bg"),
            listOf(0 to "Proteinas", 420 to "Bq"),
            listOf(0 to "Hidratos de carbono", 420 to "280"),
            listOf(0 to "De los cuales azúcares", 420 to "<050"),
            listOf(0 to "Sal", 420 to "1.80"),
        ))
        val r = LabelReader.best(listOf(p, p, p), listOf(2.0, 2.0, 2.0))
        assertEquals(listOf(425.0, 36.0, 23.0, 2.8, 0.5, 23.0), listOf(Nutrient.KCAL, Nutrient.FAT, Nutrient.SAT, Nutrient.CARB, Nutrient.SUGAR, Nutrient.PROTEIN).map { r.values[it] })
        assertEquals(true, Nutrient.SAT in r.doubtful)
    }

    @Test fun fibreCountedInsideCarbohydrates() {
        val v = values(page(listOf(
            listOf(420 to "100 g"),
            listOf(0 to "Valor Energético", 420 to "2364 kJ / 565 kcal"),
            listOf(0 to "Grasas", 420 to "48 g"),
            listOf(0 to "Saturadas", 420 to "7,0 g"),
            listOf(0 to "Hidratos de Carbono", 420 to "26 g"),
            listOf(0 to "Azúcares", 420 to "0,3 g"),
            listOf(0 to "Fibra alimentaria", 420 to "14 g"),
            listOf(0 to "Proteínas", 420 to "17 g"),
            listOf(0 to "Sal", 420 to "0,028 g"),
        )))
        assertEquals(17.0, v[Nutrient.PROTEIN])
        assertEquals(14.0, v[Nutrient.FIBER])
    }

    @Test fun anchoviesAreThatSalty() {
        val p = page(listOf(
            listOf(0 to "INFORMACIÓN NUTRICIONAL", 420 to "100 g de producto"),
            listOf(0 to "Valor energético", 420 to "892 kJ / 213 kcal"),
            listOf(0 to "Grasas", 420 to "11 g"),
            listOf(0 to "de las cuales saturadas", 420 to "1,7 g"),
            listOf(0 to "Hidratos de carbono", 420 to "0,5 g"),
            listOf(0 to "de los cuales azúcares", 420 to "0 g"),
            listOf(0 to "Proteínas", 420 to "28 g"),
            listOf(0 to "Sal", 420 to "12 g"),
        ))
        assertEquals(12.0, LabelReader.best(listOf(p, p, p, p), listOf(1.0, 1.0, 2.0, 2.0)).values[Nutrient.SALT])
    }

    @Test fun asSoldNotPrepared() {
        for (order in listOf(0, 1)) {
            val a = if (order == 0) 420 else 640
            val b = if (order == 0) 640 else 420
            fun row(name: String, sold: String, cooked: String) = listOf(0 to name, a to sold, b to cooked).sortedBy { it.first }
            val v = values(page(listOf(
                row("Información nutricional", "Por 100 g", "Por 100 g"),
                listOf(b to "preparado"),
                row("Valor energético", "1523 kJ / 360 kcal", "638 kJ / 152 kcal"),
                row("Grasas", "3,2 g", "3,8 g"),
                row("de las cuales saturadas", "0,7 g", "0,6 g"),
                row("Hidratos de carbono", "66,2 g", "23,4 g"),
                row("de los cuales azúcares", "9,6 g", "3,4 g"),
                row("Fibra alimentaria", "5,5 g", "1,9 g"),
                row("Proteínas", "13,8 g", "4,9 g"),
                row("Sal", "3,1 g", "1,1 g"),
            )))
            assertEquals(listOf(360.0, 3.2, 66.2, 13.8, 3.1), listOf(Nutrient.KCAL, Nutrient.FAT, Nutrient.CARB, Nutrient.PROTEIN, Nutrient.SALT).map { v[it] })
        }
    }

    /** Brazil before 2022: only the serving, and the sodium in mg with its unit beside the name. */
    @Test fun onlyTheServing() {
        val rows = listOf(
            listOf(0 to "Porção de 25 g (3 quadrados)"), listOf(0 to "Quantidade por porção", 620 to "%VD"),
            listOf(0 to "Valor energético", 420 to "141 kcal = 592 kJ", 700 to "7%"), listOf(0 to "Carboidratos", 420 to "10 g", 700 to "3%"),
            listOf(0 to "Açúcares", 420 to "9,0 g"), listOf(0 to "Proteínas", 420 to "1,5 g", 700 to "2%"), listOf(0 to "Gorduras totais", 420 to "10 g", 700 to "18%"),
            listOf(0 to "Gorduras saturadas", 420 to "6,3 g", 700 to "29%"), listOf(0 to "Gorduras trans", 420 to "0 g"), listOf(0 to "Fibra alimentar", 420 to "2,4 g", 700 to "10%"),
            listOf(0 to "Sódio (mg)", 420 to "8", 700 to "0%"))
        check(page(rows), listOf(564.0, 40.0, 25.2, 40.0, 36.0, 9.6, 6.0, 0.08))
        assertEquals(25.0, LabelReader.read(page(rows)).portion)
        // With a "100 g" column nothing is converted.
        assertEquals(null, LabelReader.read(page(table)).portion)
    }

    /** The salt comes from the sodium and is also among the insignificant amounts: it used to crash. */
    @Test fun sodiumAndInsignificantSalt() {
        val r = LabelReader.read(page(listOf(
            listOf(0 to "Informação nutricional", 620 to "100 ml"), listOf(0 to "Valor energético (kcal)", 620 to "30"), listOf(0 to "Carboidratos (g)", 620 to "7,4"), listOf(0 to "Açúcares totais (g)", 620 to "7,4"),
            listOf(0 to "Sódio (mg)", 620 to "4"), listOf(0 to "Não contém quantidades significativas de proteínas, gorduras totais, gorduras saturadas e sal."))))
        assertEquals(listOf(30.0, 0.0, 0.0, 7.4, 7.4, 0.0), listOf(Nutrient.KCAL, Nutrient.FAT, Nutrient.SAT, Nutrient.CARB, Nutrient.SUGAR, Nutrient.PROTEIN).map { r.values[it] })
        assertEquals(true, (r.values[Nutrient.SALT] ?: 9.0) <= 0.01)
    }

    /** Italy: "g 27", "g7" and "go", with the unit first. */
    @Test fun unitFirst() = check(page(listOf(
        listOf(0 to "Valori medi per", 620 to "100 g"), listOf(0 to "Energia", 620 to "kJ 2111 / kcal 494"), listOf(0 to "Grassi", 620 to "g27"), listOf(0 to "di cui saturi", 620 to "g17"),
        listOf(0 to "Carboidrati", 620 to "g 54"), listOf(0 to "di cui zuccheri", 620 to "g 50"), listOf(0 to "Fibre", 620 to "g 2"), listOf(0 to "Proteine", 620 to "g7"), listOf(0 to "Sale", 620 to "go"))),
        listOf(494.0, 27.0, 17.0, 54.0, 50.0, 2.0, 7.0, 0.0))

    /** The cut lost the "100 g" heading and its first column is the serving: the pass that read it decides. */
    @Test fun lostHeading() {
        val lost = page(table.drop(1))
        val r = LabelReader.best(listOf(page(table), lost))
        assertEquals(want, Nutrient.entries.map { r.values[it] })
    }

    /** "varav mättat fett": the second word is not the total fat. */
    @Test fun swedish() = check(page(listOf(
        listOf(0 to "Näringsvärde", 620 to "100 g"), listOf(0 to "Energi", 620 to "1550 kJ / 367 kcal"), listOf(0 to "Fett", 620 to "3,5 g"), listOf(0 to "varav mättat fett", 620 to "0,5 g"),
        listOf(0 to "Kolhydrat", 620 to "63 g"), listOf(0 to "varav sockerarter", 620 to "1,0 g"), listOf(0 to "Fiber", 620 to "10 g"), listOf(0 to "Protein", 620 to "12 g"), listOf(0 to "Salt", 620 to "0,02 g"))))
}
