package com.nutrigym.training

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime

/** Something to take, with its reminders. */
@Serializable
data class Supplement(
    val id: String, val name: String, val icon: String = "PILL",
    /** "5 g", "2 cápsulas": what the user writes. */
    val amount: String = "",
    /** 1: Monday ... 7: Sunday. */
    val days: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7),
    /** Minutes since midnight. */
    val times: List<Int> = listOf(9 * 60),
    val on: Boolean = true,
    /** "2026-12-20@540": the doses taken, the newest last. */
    val taken: List<String> = emptyList(),
) {
    fun due(d: LocalDate) = if (on && d.dayOfWeek.value in days) times.sorted() else emptyList()
    fun has(d: LocalDate, minute: Int) = "$d@$minute" in taken
    /** Ticks a dose, or unticks it. */
    fun mark(d: LocalDate, minute: Int, done: Boolean): Supplement { val k = "$d@$minute"; return copy(taken = if (done) (taken - k + k).takeLast(800) else taken - k) }

    /** The first reminder after [t]. */
    fun next(t: LocalDateTime): LocalDateTime? {
        for (n in 0L..7L) { val d = t.toLocalDate().plusDays(n); for (m in due(d)) d.atTime(m / 60, m % 60).let { if (it > t && !has(d, m)) return it } }
        return null
    }

    /** Of the doses of the last [n] days, today left out, those taken. Only since it is noted. */
    fun kept(today: LocalDate, n: Int = 30): Pair<Int, Int> {
        val first = taken.minOfOrNull { it.substringBefore('@') }?.let(LocalDate::parse) ?: return 0 to 0
        var yes = 0; var all = 0
        for (k in 1L..n) { val d = today.minusDays(k); if (d < first) break; for (m in due(d)) { all++; if (has(d, m)) yes++ } }
        return yes to all
    }
}

fun hourOf(minute: Int) = "%d:%02d".format(minute / 60, minute % 60)

/** "Todos los días", "Entre semana", "L, X y V". */
fun daysText(days: Set<Int>, week: String = "LMXJVSD", and: String = " y "): String = when (days) {
    (1..7).toSet() -> tr("Todos los días"); (1..5).toSet() -> tr("De lunes a viernes"); setOf(6, 7) -> tr("Fines de semana"); emptySet<Int>() -> tr("Ningún día")
    else -> days.sorted().map { week[it - 1].toString() }.let { if (it.size == 1) it[0] else it.dropLast(1).joinToString(", ") + and + it.last() }
}