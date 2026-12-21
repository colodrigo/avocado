package com.nutrigym.training

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class Best(private val es0: String) {
    WEIGHT("Mayor peso"), ONE_RM("Mejor 1RM"), VOLUME("Mejor serie"), REPS("Más repeticiones"), TIME("Más tiempo"), DISTANCE("Más distancia"); val es get() = tr(es0)
}

/** The marks of one exercise up to some moment. */
class Marks {
    val best = HashMap<Best, Double>()
    var times = 0

    /** What a set is worth in each kind of record. */
    fun beaten(kind: Kind, s: WorkSet): List<Best> = values(kind, s).filter { (b, v) -> v > (best[b] ?: 0.0) + 1e-6 }.map { it.first }
    fun add(kind: Kind, s: WorkSet) { for ((b, v) in values(kind, s)) if (v > (best[b] ?: 0.0)) best[b] = v }
    fun copy() = Marks().also { it.best.putAll(best); it.times = times }

    companion object {
        fun values(kind: Kind, s: WorkSet): List<Pair<Best, Double>> {
            if (!s.done || s.type.light) return emptyList()
            val kg = s.kg ?: 0.0
            val reps = s.reps ?: 0
            return buildList {
                when (kind) {
                    Kind.WEIGHT_REPS, Kind.WEIGHTED -> if (reps > 0) {
                        if (kg > 0) { add(Best.WEIGHT to kg); add(Best.VOLUME to kg * reps) }
                        OneRm.of(kg, reps)?.let { add(Best.ONE_RM to it) }
                        if (kind == Kind.WEIGHTED && kg == 0.0) add(Best.REPS to reps.toDouble())
                    }
                    Kind.REPS -> if (reps > 0) add(Best.REPS to reps.toDouble())
                    Kind.ASSISTED -> if (reps > 0 && kg == 0.0) add(Best.REPS to reps.toDouble())
                    Kind.TIME -> s.seconds?.let { add(Best.TIME to it.toDouble()) }
                    Kind.WEIGHT_TIME -> { if (kg > 0) add(Best.WEIGHT to kg); s.seconds?.let { add(Best.TIME to it.toDouble()) } }
                    Kind.DISTANCE_TIME -> { s.meters?.let { add(Best.DISTANCE to it) }; s.seconds?.let { add(Best.TIME to it.toDouble()) } }
                    Kind.WEIGHT_DISTANCE -> { if (kg > 0) add(Best.WEIGHT to kg); s.meters?.let { add(Best.DISTANCE to it) } }
                }
            }
        }
    }
}

/** A record: in which set of which exercise of a workout. */
/** A mark beaten: [was] is the best before this workout. */
data class Record(val item: Int, val set: Int, val exercise: String, val best: Best, val value: Double, val was: Double = 0.0)

class Summary(val sets: Int, val reps: Int, val volume: Double, val seconds: Long, val exercises: Int, val records: List<Record>)

/** All the workouts, with everything the screens ask about them. Immutable: a change makes a new one. */
class History(workouts: List<Workout>, val exercise: (String) -> Exercise, private val bodyAt: (Long) -> Double? = { null }, private val zone: ZoneId = ZoneId.systemDefault(), val mondayFirst: Boolean = true, private val both: Boolean = false) {
    // With [both], a dumbbell exercise counts the two of them.
    private fun times(e: Exercise) = if (both && e.gear == Gear.DUMBBELL && e.id !in ONE_DUMBBELL) 2.0 else 1.0
    /** Newest first. */
    val workouts: List<Workout> = workouts.sortedByDescending { it.start }
    private val marks = HashMap<String, Marks>()
    private val summaries = HashMap<String, Summary>()
    private val byExercise = HashMap<String, MutableList<Pair<Workout, Item>>>()
    private val number = HashMap<String, Int>()

    init {
        this.workouts.asReversed().forEachIndexed { n, w ->
            summaries[w.id] = summary(w)
            number[w.id] = n + 1
            for (i in w.items) {
                val kind = exercise(i.exercise).kind
                val m = marks.getOrPut(i.exercise) { Marks() }
                for (s in i.sets) m.add(kind, s)
                byExercise.getOrPut(i.exercise) { ArrayList() }.add(w to i)
            }
            for (e in w.items.map { it.exercise }.distinct()) marks[e]!!.times++
        }
        for (l in byExercise.values) l.reverse()
    }

    fun day(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    fun summary(id: String) = summaries[id]
    fun number(id: String) = number[id] ?: 0
    fun marks(exercise: String) = marks[exercise] ?: Marks()
    /** Every time an exercise was done, newest first. */
    fun of(exercise: String): List<Pair<Workout, Item>> = byExercise[exercise].orEmpty()
    fun used(): Map<String, Int> = byExercise.mapValues { it.value.size }

    fun summary(w: Workout): Summary {
        var sets = 0
        var reps = 0
        var vol = 0.0
        val records = ArrayList<Record>()
        val now = HashMap<String, Marks>()
        val body = bodyAt(w.start)
        w.items.forEachIndexed { x, i ->
            val kind = exercise(i.exercise).kind
            val before = marks[i.exercise]
            val m = now.getOrPut(i.exercise) { before?.copy() ?: Marks() }
            i.sets.forEachIndexed { y, s ->
                if (s.done) {
                    if (!s.type.light) { sets++; reps += s.reps ?: 0 }
                    vol += volume(kind, s, body) * times(exercise(i.exercise))
                    // The first time of an exercise sets the marks; it does not break them.
                    if (before != null && before.times > 0) for (b in m.beaten(kind, s)) {
                        records.removeAll { it.exercise == i.exercise && it.best == b }
                        records += Record(x, y, i.exercise, b, Marks.values(kind, s).first { it.first == b }.second, before.best[b] ?: 0.0)
                    }
                    m.add(kind, s)
                }
            }
        }
        return Summary(sets, reps, vol, w.seconds, w.items.count { i -> i.sets.any { it.done } }, records)
    }

    /** The sets of the last time, to show and copy next to today's. Better the last time with the same routine. */
    fun previous(exercise: String, routine: String? = null): Item? {
        val all = of(exercise).let { l -> l.filter { !it.first.deload }.ifEmpty { l } }
        return (all.firstOrNull { routine != null && it.first.routine == routine && it.first.start > (all[0].first.start - 45L * DAY) } ?: all.firstOrNull())?.second
    }

    /** What was done and when, for the advice: easy weeks left out. */
    fun recent(exercise: String, n: Int = 3): List<Pair<Long, List<WorkSet>>> = of(exercise).filter { !it.first.deload }.take(n).map { it.first.start to it.second.sets }

    fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(if (mondayFirst) DayOfWeek.MONDAY else DayOfWeek.SUNDAY))

    private val days: Map<LocalDate, List<Workout>> by lazy { this.workouts.groupBy { day(it.start) } }
    fun on(d: LocalDate) = days[d].orEmpty()
    fun between(from: LocalDate, to: LocalDate) = this.workouts.filter { day(it.start) in from..to }
    private val weeks: Map<LocalDate, Int> by lazy { days.entries.groupBy { weekStart(it.key) }.mapValues { it.value.size } }
    /** Days with training in the week of [d]. */
    fun daysInWeek(d: LocalDate) = weeks[weekStart(d)] ?: 0

    /** Weeks in a row that reach [goal] days. The present week adds, but does not break the streak before it ends. */
    fun streak(today: LocalDate, goal: Int = 1): Int {
        var w = weekStart(today)
        var n = if ((weeks[w] ?: 0) >= goal) 1 else 0
        while (true) { w = w.minusWeeks(1); if ((weeks[w] ?: 0) >= goal) n++ else return n }
    }

    fun bestStreak(goal: Int = 1): Int {
        var best = 0
        var n = 0
        var last: LocalDate? = null
        for ((w, c) in weeks.toSortedMap()) {
            n = if (c < goal) 0 else if (last == w.minusWeeks(1)) n + 1 else 1
            last = if (c < goal) null else w
            best = maxOf(best, n)
        }
        return best
    }

    /** Hard sets of each muscle: one for the main muscle, half for the others. */
    fun muscles(list: List<Workout>): Map<Muscle, Double> {
        val out = HashMap<Muscle, Double>()
        for (w in list) for (i in w.items) {
            val e = exercise(i.exercise)
            val n = i.sets.sumOf { (if (!it.done || it.type.light) 0.0 else if (it.type == SetType.DROP) .5 else 1.0) }
            if (n == 0.0) continue
            out.merge(e.main, n, Double::plus)
            for (m in e.also) out.merge(m, n * .5, Double::plus)
        }
        return out
    }

    class Total(val workouts: Int, val seconds: Long, val volume: Double, val sets: Int, val reps: Int, val records: Int)
    fun total(list: List<Workout>): Total {
        val s = list.mapNotNull { summaries[it.id] }
        return Total(s.size, s.sumOf { it.seconds }, s.sumOf { it.volume }, s.sumOf { it.sets }, s.sumOf { it.reps }, s.sumOf { it.records.size })
    }

    /** One value for each of the last [count] weeks, the oldest first. */
    fun <T> byWeek(today: LocalDate, count: Int, of: (List<Workout>) -> T): List<Pair<LocalDate, T>> {
        val first = weekStart(today).minusWeeks(count - 1L)
        val g = between(first, today.plusDays(7)).groupBy { weekStart(day(it.start)) }
        return (0 until count).map { first.plusWeeks(it.toLong()) }.map { it to of(g[it].orEmpty()) }
    }

    fun <T> byMonth(last: YearMonth, count: Int, of: (List<Workout>) -> T): List<Pair<YearMonth, T>> {
        val first = last.minusMonths(count - 1L)
        val g = between(first.atDay(1), last.atEndOfMonth()).groupBy { YearMonth.from(day(it.start)) }
        return (0 until count).map { first.plusMonths(it.toLong()) }.map { it to of(g[it].orEmpty()) }
    }

    /** Weeks since the first workout, the present one included. */
    fun weeksSinceStart(today: LocalDate) = this.workouts.lastOrNull()?.let { ChronoUnit.WEEKS.between(weekStart(day(it.start)), weekStart(today)).toInt() + 1 } ?: 0

    /** 0: just trained hard; 1: rested. Bigger muscles and more sets take longer, 72 h at most. */
    fun freshness(now: Long): Map<Muscle, Double> {
        val tired = HashMap<Muscle, Double>()
        for (w in this.workouts.takeWhile { now - it.start < 4 * DAY }) for ((m, sets) in muscles(listOf(w))) {
            val hours = (now - maxOf(w.end, w.start)) / 3600_000.0
            val need = 24 + 48 * (sets / 10).coerceAtMost(1.0)
            tired.merge(m, ((1 - hours / need).coerceIn(0.0, 1.0)) * (sets / 6).coerceAtMost(1.0), Double::plus)
        }
        return Muscle.BODY.associateWith { 1 - (tired[it] ?: 0.0).coerceIn(0.0, 1.0) }
    }

    enum class Metric(private val es0: String, val unit: String) {
        WEIGHT("Peso máximo", "kg"), ONE_RM("1RM estimado", "kg"), SET("Mejor serie", "kg"), VOLUME("Volumen", "kg"),
        REPS("Repeticiones", "reps"), MOST_REPS("Más repeticiones", "reps"), TIME("Duración", "min"), DISTANCE("Distancia", "km"); val es get() = tr(es0)
    }
    fun metrics(kind: Kind) = when (kind) {
        Kind.WEIGHT_REPS, Kind.WEIGHTED -> listOf(Metric.WEIGHT, Metric.ONE_RM, Metric.SET, Metric.VOLUME, Metric.REPS)
        Kind.REPS, Kind.ASSISTED -> listOf(Metric.MOST_REPS, Metric.REPS)
        Kind.TIME -> listOf(Metric.TIME)
        Kind.WEIGHT_TIME -> listOf(Metric.WEIGHT, Metric.TIME)
        Kind.DISTANCE_TIME -> listOf(Metric.DISTANCE, Metric.TIME)
        Kind.WEIGHT_DISTANCE -> listOf(Metric.WEIGHT, Metric.DISTANCE)
    }

    /** The oldest first; times without that data are left out. */
    fun series(exercise: String, m: Metric): List<Pair<Long, Double>> {
        val kind = exercise(exercise).kind
        return of(exercise).asReversed().mapNotNull { (w, i) ->
            val s = i.sets.filter { it.done && !it.type.light }
            val v: Double? = when (m) {
                Metric.WEIGHT -> s.mapNotNull { it.kg }.maxOrNull()
                Metric.ONE_RM -> s.mapNotNull { OneRm.of(it.kg, it.reps) }.maxOrNull()
                Metric.SET -> s.maxOfOrNull { (it.kg ?: 0.0) * (it.reps ?: 0) }
                Metric.VOLUME -> s.sumOf { volume(kind, it, bodyAt(w.start)) } * times(this.exercise(exercise))
                Metric.REPS -> s.sumOf { it.reps ?: 0 }.toDouble()
                Metric.MOST_REPS -> s.mapNotNull { it.reps }.maxOrNull()?.toDouble()
                Metric.TIME -> s.sumOf { it.seconds ?: 0 } / 60.0
                Metric.DISTANCE -> s.sumOf { it.meters ?: 0.0 } / 1000
            }
            v?.takeIf { it > 0 }?.let { w.start to it }
        }
    }

    /** The heaviest weight lifted for each number of repetitions, and when. */
    fun repMaxes(exercise: String): List<Triple<Int, Double, Long>> {
        val best = java.util.TreeMap<Int, Pair<Double, Long>>()
        // With help, the best is the least help.
        val help = exercise(exercise).kind == Kind.ASSISTED
        for ((w, i) in of(exercise)) for (s in i.sets) if (s.done && !s.type.light && s.kg != null && (s.reps ?: 0) in 1..15) {
            val was = best[s.reps!!]?.first
            if (if (help) was == null || s.kg < was else s.kg > (was ?: 0.0)) best[s.reps] = s.kg to w.start
        }
        return best.map { Triple(it.key, it.value.first, it.value.second) }
    }

    companion object { const val DAY = 86_400_000L }
}

/** "Like lifting..." for the closing screen. */
fun compare(kg: Double): String? {
    // Whole sentences, each one as it is said, so that they can be translated.
    val n: (Double) -> String = { w -> short(kg / w, if (kg / w < 10) 1 else 0) }
    val things: List<Triple<Double, String, (String) -> String>> = listOf(
        Triple(4.5, tr("Como levantar un gato")) { tr("Como levantar {0} gatos", it) }, Triple(30.0, tr("Como levantar un perro labrador")) { tr("Como levantar {0} perros labradores", it) },
        Triple(75.0, tr("Como levantar una lavadora")) { tr("Como levantar {0} lavadoras", it) }, Triple(190.0, tr("Como levantar un gorila")) { tr("Como levantar {0} gorilas", it) },
        Triple(450.0, tr("Como levantar un piano de cola")) { tr("Como levantar {0} pianos de cola", it) }, Triple(1200.0, tr("Como levantar un coche pequeño")) { tr("Como levantar {0} coches pequeños", it) },
        Triple(5000.0, tr("Como levantar un elefante")) { tr("Como levantar {0} elefantes", it) }, Triple(12000.0, tr("Como levantar un autobús")) { tr("Como levantar {0} autobuses", it) },
        Triple(41000.0, tr("Como levantar un avión de pasajeros vacío")) { tr("Como levantar {0} aviones de pasajeros vacíos", it) },
    )
    val (w, one, many) = things.lastOrNull { kg >= it.first } ?: return null
    return if (kg / w < 1.5) one else many(n(w))
}

/** Dumbbell exercises done with one only: "count both dumbbells" does not double them. */
val ONE_DUMBBELL = setOf("pullover-db", "row-db", "curl-concentration", "overhead-db", "kickback", "goblet", "side-bend", "rdl-one", "wrist-curl-db", "wrist-extension")
