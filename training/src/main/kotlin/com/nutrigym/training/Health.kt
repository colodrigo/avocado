package com.nutrigym.training

import kotlin.math.roundToInt

/** Estimates about the body from the scale, the tape and the profile. All of them are for guidance, none is a diagnosis. */
object Health {
    /** [from]: where the band starts. [good]: the one to aim for. */
    class Band(val from: Double, val name: String, val good: Boolean = false)
    class Way(val name: String, val fat: Double, val uses: String)
    class State(
        val kg: Double, val height: Double, val age: Int, val bmi: Double, val healthy: ClosedFloatingPointRange<Double>,
        /** Body fat by each way possible, the best first. */
        val fat: List<Way>, val lean: Double?, val ffmi: Double?, val waistHeight: Double?,
        val resting: Int, val spent: Int, val pulse: Int,
    )

    val BMI get() = listOf(Band(0.0, tr("Bajo")), Band(18.5, tr("Saludable"), true), Band(25.0, tr("Sobrepeso")), Band(30.0, tr("Obesidad")))
    /** NICE NG246: the waist, less than half of the height. */
    val WAIST get() = listOf(Band(0.0, tr("Muy baja")), Band(.4, tr("Saludable"), true), Band(.5, tr("Aumentada")), Band(.6, tr("Alta")))
    /** American Council on Exercise. */
    fun fatBands(woman: Boolean) = if (woman) listOf(Band(0.0, tr("Muy baja")), Band(14.0, tr("Atleta"), true), Band(21.0, tr("En forma"), true), Band(25.0, tr("Media")), Band(32.0, tr("Alta")))
        else listOf(Band(0.0, tr("Muy baja")), Band(6.0, tr("Atleta"), true), Band(14.0, tr("En forma"), true), Band(18.0, tr("Media")), Band(25.0, tr("Alta")))
    fun band(l: List<Band>, v: Double) = l.last { v >= it.from }

    /** Relative fat mass (Woolcott and Bergman, 2018): only the waist and the height. */
    fun rfm(sex: Sex?, cm: Double, waist: Double): Double? = when (sex) {
        Sex.MAN -> 64 - 20 * cm / waist
        Sex.WOMAN -> 76 - 20 * cm / waist
        else -> null
    }?.let { round(it, .1) }?.takeIf { it in 3.0..60.0 }

    /** What is needed and is not there, to ask for it. */
    fun missing(p: Profile?, m: Map<Measure, Double>): List<Measure> = buildList {
        if (Measure.WEIGHT !in m) add(Measure.WEIGHT)
        if (Measure.WAIST !in m) add(Measure.WAIST)
        if (Measure.NECK !in m) add(Measure.NECK)
        if (Measure.ABDOMEN !in m && p?.sex != Sex.WOMAN) add(Measure.ABDOMEN)
        if (Measure.HIPS !in m && p?.sex == Sex.WOMAN) add(Measure.HIPS)
    }

    /** [m]: the last value of each measure. Null with the basic data missing, or under 18: these tables are for adults. */
    fun of(p: Profile?, m: Map<Measure, Double>, year: Int): State? {
        val age = year - (p?.born ?: return null); val cm = p.height ?: return null; val kg = m[Measure.WEIGHT] ?: return null
        if (age !in 18..100 || cm !in 120.0..230.0 || kg !in 30.0..300.0) return null
        val fat = buildList {
            val belly = if (p.sex == Sex.WOMAN) m[Measure.WAIST] else m[Measure.ABDOMEN] ?: m[Measure.WAIST]
            if (belly != null && m[Measure.NECK] != null) Energy.fat(p.sex, cm, m.getValue(Measure.NECK), belly, m[Measure.HIPS])?.let { add(Way(tr("Con cinta (Marina de EE. UU.)"), it, if (p.sex == Sex.WOMAN) tr("cuello, cintura, cadera") else if (Measure.ABDOMEN in m) tr("cuello, abdomen") else tr("cuello, cintura"))) }
            m[Measure.WAIST]?.let { w -> rfm(p.sex, cm, w)?.let { add(Way(tr("Cintura y altura (RFM)"), it, tr("cintura"))) } }
        }
        val h2 = (cm / 100) * (cm / 100)
        val lean = (fat.firstOrNull()?.fat)?.let { kg * (1 - it / 100) }
        val rest = Energy.resting(p.sex, kg, cm, age)
        return State(
            kg, cm, age, round(kg / h2, .1), round(18.5 * h2, .1)..round(25 * h2, .1), fat, lean?.let { round(it, .1) }, lean?.let { round(it / h2, .1) },
            m[Measure.WAIST]?.let { round(it / cm, .01) }, rest.roundToInt(), ((rest * p.life.factor + 3.0 * kg * p.minutes / 60 * p.days / 7) / 10).roundToInt() * 10, (208 - .7 * age).roundToInt(),
        )
    }
}