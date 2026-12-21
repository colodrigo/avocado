package com.nutrigym.training

import kotlinx.serialization.Serializable
import kotlin.math.log10
import kotlin.math.roundToInt

enum class Sex(private val es0: String) { MAN("Hombre"), WOMAN("Mujer"), OTHER("Prefiero no decirlo"); val es get() = tr(es0) }
/** Outside training. */
enum class Life(private val es0: String, private val text0: String, val factor: Double) {
    SIT("Sentado casi todo el día", "Oficina, estudio, coche", 1.3), MOVE("De pie o andando bastante", "Tienda, aula, muchos paseos", 1.5), WORK("Trabajo físico", "Obra, reparto, hostelería", 1.7); val es get() = tr(es0); val text get() = tr(text0)
}

/** What the user says of themselves for the plan. Everything may be missing. */
@Serializable
data class Profile(
    val sex: Sex? = null, val born: Int? = null, val height: Double? = null, val life: Life = Life.SIT,
    val goal: Planner.Goal = Planner.Goal.MUSCLE, val level: Planner.Level = Planner.Level.NEW, val days: Int = 3, val minutes: Int = 60,
    val gear: Set<Gear> = emptySet(), val split: Planner.Split = Planner.Split.AUTO, val focus: Set<Muscle> = emptySet(), val cardio: Boolean = false, val abs: Boolean = true, val warm: Boolean = true,
    /** The measures that are followed, and each how many days. */
    val track: List<Measure> = emptyList(), val every: Int = 14,
)

/** What to eat in a day. [own]: written by the user, so the app does not change it. */
@Serializable
data class Diet(
    val kcal: Int, val protein: Int, val carbs: Int, val fat: Int, val own: Boolean = false,
    /** Optional: at least this fibre, at most this sugar and salt (0: none). */
    val fiber: Int = 0, val sugar: Int = 0, val salt: Double = 0.0,
) {
    /** These numbers again, with the optional goals of [old] kept. */
    fun keeping(old: Diet?) = if (old == null) this else copy(fiber = old.fiber, sugar = old.sugar, salt = old.salt)
}

object Energy {
    const val KCAL_KG = 7700.0
    class Sum(val rest: Int, val spent: Int, val diet: Diet, val weekly: Double, val notes: List<String>)

    fun bmi(kg: Double, cm: Double) = kg / (cm / 100 * (cm / 100))

    /** Mifflin-St Jeor. Without sex, the middle of both. */
    fun resting(sex: Sex?, kg: Double, cm: Double, age: Int) = 10 * kg + 6.25 * cm - 5 * age + when (sex) { Sex.MAN -> 5; Sex.WOMAN -> -161; else -> -78 }

    /** Null with data missing or under 18: a growing body should not have its calories counted by an app. */
    fun diet(p: Profile, kg: Double?, year: Int): Sum? {
        val age = year - (p.born ?: return null); val cm = p.height ?: return null
        if (kg == null || age !in 18..100 || cm !in 120.0..230.0 || kg !in 30.0..300.0) return null
        val rest = resting(p.sex, kg, cm, age)
        // Weights spend about three times what resting does, pauses included.
        val spent = rest * p.life.factor + 3.0 * kg * p.minutes / 60 * p.days / 7
        return plan(p.goal, kg, cm, rest, spent)
    }

    fun plan(goal: Planner.Goal, kg: Double, cm: Double, rest: Double, spent: Double): Sum {
        val bmi = bmi(kg, cm)
        val notes = ArrayList<String>()
        var d = when (goal) { Planner.Goal.MUSCLE -> minOf(spent * .08, 300.0); Planner.Goal.RECOMP -> -minOf(spent * .08, 250.0); Planner.Goal.LOSE -> -minOf(spent * .2, 500.0); else -> 0.0 }
        if (d < 0 && bmi < 18.5) { d = 0.0; notes += tr("Tu peso ya está por debajo de lo saludable para tu altura, así que no te proponemos comer menos. Coméntalo con un profesional.") }
        else if (goal == Planner.Goal.LOSE && bmi < 20) { d = maxOf(d, -200.0); notes += tr("Tu peso ya es bajo para tu altura: el recorte es pequeño a propósito.") }
        // Never less than what the body spends resting.
        if (d < 0 && spent + d < rest) d = minOf(0.0, rest - spent)
        val kcal = spent + d
        // With a lot of weight to lose, the protein goes by a weight nearer to the healthy one.
        val by = minOf(kg, 27 * (cm / 100) * (cm / 100))
        val protein = by * when (goal) { Planner.Goal.MUSCLE -> 1.8; Planner.Goal.RECOMP, Planner.Goal.LOSE -> 2.0; Planner.Goal.STRENGTH -> 1.6; Planner.Goal.FITNESS -> 1.2 }
        val fat = maxOf(by * .8, kcal * .28 / 9)
        val carbs = ((kcal - protein * 4 - fat * 9) / 4).coerceAtLeast(0.0)
        fun ten(x: Double) = (x / 10).roundToInt() * 10
        fun five(x: Double) = (x / 5).roundToInt() * 5
        return Sum(rest.roundToInt(), ten(spent), Diet(ten(kcal), five(protein), five(carbs), five(fat)), d * 7 / KCAL_KG, notes)
    }

    /** Kilos a week, by the straight line that fits best: one odd day does not move it. */
    fun trend(points: List<Pair<Long, Double>>): Double? {
        if (points.size < 4 || points.maxOf { it.first } - points.minOf { it.first } < 13 * 86_400_000L) return null
        val x = points.map { it.first / 604_800_000.0 }; val mx = x.average(); val my = points.map { it.second }.average()
        return x.indices.sumOf { (x[it] - mx) * (points[it].second - my) } / x.sumOf { (it - mx) * (it - mx) }
    }

    /** What the user really spends: what was eaten, less what went to (or came from) the body. Needs four weeks well noted. */
    fun real(kcal: List<Double>, weights: List<Pair<Long, Double>>): Int? {
        if (kcal.size < 14) return null
        val t = trend(weights) ?: return null
        return ((kcal.average() - t * KCAL_KG / 7) / 10).roundToInt().times(10).takeIf { it in 1000..6000 }
    }

    /** Body fat by the tape (US Navy), with 3 or 4 points of error. Centimetres. */
    fun fat(sex: Sex?, cm: Double, neck: Double, waist: Double, hips: Double?): Double? {
        val i = 2.54
        val x = when (sex) {
            Sex.MAN -> if (waist <= neck) return null else 86.010 * log10((waist - neck) / i) - 70.041 * log10(cm / i) + 36.76
            Sex.WOMAN -> if (hips == null || waist + hips <= neck) return null else 163.205 * log10((waist + hips - neck) / i) - 97.684 * log10(cm / i) - 78.387
            else -> return null
        }
        return round(x, .1).takeIf { it in 3.0..60.0 }
    }
}

// --- Food

/** Of 100 g, or of what was eaten. What is not known stays null and is not added. */
@Serializable
data class Nutrients(val kcal: Double = 0.0, val protein: Double = 0.0, val carbs: Double = 0.0, val fat: Double = 0.0, val sugar: Double? = null, val sat: Double? = null, val fiber: Double? = null, val salt: Double? = null) {
    private fun add(a: Double?, b: Double?) = if (a == null && b == null) null else (a ?: 0.0) + (b ?: 0.0)
    operator fun plus(o: Nutrients) = Nutrients(kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat, add(sugar, o.sugar), add(sat, o.sat), add(fiber, o.fiber), add(salt, o.salt))
    operator fun times(k: Double) = Nutrients(kcal * k, protein * k, carbs * k, fat * k, sugar?.times(k), sat?.times(k), fiber?.times(k), salt?.times(k))
    /** The calories that the rest adds up to. */
    val sum get() = protein * 4 + carbs * 4 + fat * 9 + (fiber ?: 0.0) * 2
}
fun List<Nutrients>.sum() = fold(Nutrients()) { a, b -> a + b }

/** A food of the user: scanned, written or a dish made of others. */
@Serializable
data class Food(
    val id: String, val name: String, val brand: String = "", val per: Nutrients = Nutrients(), val liquid: Boolean = false,
    /** Grams (or ml) of a unit: a yoghurt, a slice, the whole dish. */
    val serving: Double? = null, val servingName: String = "",
    /** The amount of the last time. */
    val last: Double? = null, val used: Long = 0, val times: Int = 0,
) { val unit get() = if (liquid) "ml" else "g" }

/** An ingredient of a recipe. [last] is the food as it was when the recipe was saved: it is used only if the food is deleted. */
@Serializable
data class Part(val food: String, val grams: Double, val last: Food)

/** Made of the foods of the user. Its numbers are always worked out from them: correcting a food corrects the recipe. */
@Serializable
data class Recipe(
    val id: String, val name: String, val parts: List<Part> = emptyList(), val portions: Int = 1,
    /** What it all weighs once cooked, if weighed: the water that goes or comes changes the weight and not the calories. */
    val cooked: Double? = null,
    /** The grams of the last time. */
    val last: Double? = null, val used: Long = 0, val times: Int = 0,
) {
    val raw get() = parts.sumOf { it.grams }
    val weight get() = cooked?.takeIf { it > 0 } ?: raw
    fun total(find: (String) -> Food?) = parts.map { (find(it.food) ?: it.last).per * (it.grams / 100) }.sum()
    /** To eat it like any other food. Null while it weighs nothing. */
    fun food(find: (String) -> Food?): Food? = if (weight <= 0) null else Food(id, name, per = total(find) * (100 / weight), serving = weight / portions.coerceAtLeast(1), servingName = tr("ración"), last = last, used = used, times = times)
    /** With the foods as they are now kept inside. */
    fun keep(find: (String) -> Food?) = copy(parts = parts.map { p -> p.copy(last = find(p.food) ?: p.last) })
}

enum class Meal(private val es0: String) { BREAKFAST("Desayuno"), LUNCH("Comida"), SNACK("Merienda"), DINNER("Cena"), OTHER("Entre horas"); val es get() = tr(es0) }

/** Something eaten. It keeps its own numbers: changing the food later does not change the past. */
@Serializable
data class Entry(val key: Int, val meal: Meal, val name: String, val total: Nutrients, val grams: Double? = null, val food: String? = null, val liquid: Boolean = false)

/** [date]: 2026-12-17. */
@Serializable
data class Day(val date: String, val entries: List<Entry> = emptyList()) {
    val total get() = entries.map { it.total }.sum()
    fun of(m: Meal) = entries.filter { it.meal == m }
    fun add(l: List<Entry>): Day { var k = entries.maxOfOrNull { it.key } ?: 0; return copy(entries = entries + l.map { it.copy(key = ++k) }) }
}

object Foods {
    fun entry(f: Food, grams: Double, meal: Meal) = Entry(0, meal, f.name, f.per * (grams / 100), grams, f.id, f.liquid)

    /** Those that have all the words; the most used first. */
    fun search(l: List<Food>, text: String): List<Food> {
        val words = Library.plain(text.trim()).split(' ').filter { it.isNotEmpty() }
        return l.filter { f -> val n = Library.plain(f.name + " " + f.brand); words.all { it in n } }.sortedWith(compareByDescending<Food> { f -> words.isNotEmpty() && Library.plain(f.name).startsWith(words[0]) }.thenByDescending { it.used }.thenBy { it.name })
    }

    /** A recipe of what there is in a meal; a recipe inside is opened in its ingredients. Null without all the weights. */
    fun recipe(id: String, name: String, l: List<Entry>, food: (String) -> Food?, recipe: (String) -> Recipe?): Recipe? {
        val parts = l.flatMap { e ->
            val g = e.grams?.takeIf { it > 0 } ?: return null
            val r = e.food?.let(recipe)
            if (r != null && r.weight > 0) r.parts.map { it.copy(grams = round(it.grams * g / r.weight, .1)) }
            else listOf(Part(e.food.orEmpty(), g, e.food?.let(food) ?: Food(e.food.orEmpty(), e.name, per = e.total * (100 / g), liquid = e.liquid)))
        }
        // The same food twice is one ingredient.
        val one = parts.groupBy { it.food.ifEmpty { it.last.name } }.values.map { x -> x[0].copy(grams = x.sumOf { it.grams }) }
        return if (one.isEmpty()) null else Recipe(id, name, one).keep(food)
    }
}
