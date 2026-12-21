package com.nutrigym.training

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How the progress of a challenge is known. [auto]: from what is already written down in the app. */
enum class GoalKind(private val es0: String, private val text0: String, val auto: Boolean) {
    BEST_REPS("Repeticiones seguidas", "Por ejemplo, 100 flexiones sin parar", true),
    BEST_KG("Peso en un ejercicio", "Por ejemplo, 100 kg en press de banca", true),
    TOTAL_REPS("Repeticiones en total", "Por ejemplo, 1.000 dominadas en un mes", true),
    WORKOUTS("Número de entrenos", "Por ejemplo, 50 entrenos antes de verano", true),
    MEASURE("Una medida del cuerpo", "Peso, cintura, brazo…", true),
    COUNT("Otra cosa que se cuenta", "Kilómetros, libros, días sin azúcar…", false),
    STEPS("Proyecto por pasos", "Una lista de pasos que vas tachando", false); val es get() = tr(es0); val text get() = tr(text0)
}

@Serializable data class Mark(val at: Long, val value: Double)
@Serializable data class Step(val text: String, val done: Boolean = false)

/** A challenge or a project. */
@Serializable
data class Goal(
    val id: String, val title: String, val kind: GoalKind, val target: Double = 0.0,
    /** Where it was at the beginning: only for the measures of the body, that may go down. */
    val from: Double = 0.0,
    val start: Long = 0, val until: String? = null, val exercise: String? = null, val measure: Measure? = null, val unit: String = "",
    /** Written by hand: marks for the best, amounts for the totals. */
    val log: List<Mark> = emptyList(), val steps: List<Step> = emptyList(), val notes: String = "",
)

object Goals {
    /** How it goes, the oldest first. Totals come already added up. */
    fun line(g: Goal, h: History, body: List<Body>): List<Pair<Long, Double>> {
        fun hard(f: (WorkSet) -> Double?) = h.of(g.exercise.orEmpty()).asReversed().map { (w, i) -> w.start to i.sets.filter { it.done && !it.type.light }.mapNotNull(f) }.filter { it.second.isNotEmpty() }
        fun best(l: List<Pair<Long, Double>>): List<Pair<Long, Double>> { var top = 0.0; return l.sortedBy { it.first }.map { top = maxOf(top, it.second); it.first to top } }
        fun sum(l: List<Pair<Long, Double>>): List<Pair<Long, Double>> { var all = 0.0; return l.filter { it.first >= g.start }.sortedBy { it.first }.map { all += it.second; it.first to all } }
        val own = g.log.map { it.at to it.value }
        return when (g.kind) {
            GoalKind.BEST_REPS -> best(hard { it.reps?.toDouble() }.map { it.first to it.second.max() } + own)
            GoalKind.BEST_KG -> best(hard { s -> s.kg?.takeIf { (s.reps ?: 1) > 0 } }.map { it.first to it.second.max() } + own)
            GoalKind.TOTAL_REPS -> sum(hard { it.reps?.toDouble() }.map { it.first to it.second.sum() } + own)
            GoalKind.WORKOUTS -> sum(h.workouts.map { it.start to 1.0 })
            GoalKind.MEASURE -> body.filter { it.at >= g.start - History.DAY }.mapNotNull { b -> b.values[g.measure]?.let { b.at to it } }.sortedBy { it.first }
            GoalKind.COUNT -> sum(own)
            GoalKind.STEPS -> emptyList()
        }
    }

    fun target(g: Goal) = if (g.kind == GoalKind.STEPS) g.steps.size.toDouble() else g.target
    fun now(g: Goal, line: List<Pair<Long, Double>>): Double = if (g.kind == GoalKind.STEPS) g.steps.count { it.done }.toDouble() else line.lastOrNull()?.second ?: g.from

    /** 0 to 1. With a measure that has to go down, what has gone down of what had to. */
    fun part(g: Goal, now: Double): Double {
        val to = target(g)
        return when {
            // No measure yet to start from: nothing done.
            g.kind == GoalKind.MEASURE -> if (to == g.from) 0.0 else (now - g.from) / (to - g.from)
            to <= 0 -> 0.0
            else -> now / to
        }.coerceIn(0.0, 1.0)
    }

    /** What to do each week to arrive in time. Null without a date, when done or when it is over. */
    fun weekly(g: Goal, now: Double, today: LocalDate): Double? {
        val end = g.until?.let(LocalDate::parse) ?: return null
        val days = ChronoUnit.DAYS.between(today, end) + 1
        if (days <= 0 || part(g, now) >= 1) return null
        return (target(g) - now) / (days / 7.0).coerceAtLeast(1.0)
    }
}