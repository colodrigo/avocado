package com.nutrigym.training

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Tables of workouts: writes them, and reads the ones of Strong, Hevy and FitNotes. */
object Csv {
    fun parse(text: String): List<List<String>> {
        val t = text.removePrefix("﻿")
        val first = t.lineSequence().firstOrNull().orEmpty()
        val sep = listOf(',', ';', '\t').maxBy { c -> first.count { it == c } }
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() { row.add(cell.toString()); cell.clear() }
        fun endRow() { endCell(); if (row.any { it.isNotBlank() }) rows += row; row = ArrayList() }
        while (i < t.length) {
            val c = t[i]
            when {
                quoted && c == '"' && t.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                quoted -> cell.append(c)
                c == sep -> endCell()
                c == '\n' -> endRow()
                c != '\r' -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    private fun quote(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"${s.replace("\"", "\"\"")}\"" else s

    private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun write(workouts: List<Workout>, exercise: (String) -> Exercise, zone: ZoneId = ZoneId.systemDefault()): String {
        val out = StringBuilder("title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_kg,reps,distance_km,duration_seconds,rpe\n")
        fun time(at: Long) = STAMP.format(LocalDateTime.ofInstant(Instant.ofEpochMilli(at), zone))
        for (w in workouts.sortedBy { it.start }) for (i in w.items) i.sets.filter { it.done }.forEachIndexed { n, s ->
            val type = when (s.type) { SetType.NORMAL -> "normal"; SetType.WARMUP -> "warmup"; SetType.DROP -> "dropset"; SetType.FAILURE -> "failure"; SetType.DELOAD -> "deload" }
            out.append(listOf(w.title, time(w.start), time(w.end), w.notes, exercise(i.exercise).name, i.superset?.toString().orEmpty(), i.note, "$n", type,
                s.kg?.let { (Math.round(it * 1000) / 1000.0).toString() }.orEmpty(), s.reps?.toString().orEmpty(), s.meters?.let { (it / 1000).toString() }.orEmpty(), s.seconds?.toString().orEmpty(), s.rpe?.toString().orEmpty()).joinToString(",", transform = ::quote)).append('\n')
        }
        return out.toString()
    }

    /** Every food written, one row each, with the day and the meal. */
    fun food(days: Collection<Day>): String {
        val out = StringBuilder("date,meal,food,grams,kcal,protein_g,carbs_g,fat_g,saturated_g,sugar_g,fiber_g,salt_g\n")
        fun n(x: Double?) = x?.let { (Math.round(it * 10) / 10.0).toString() }.orEmpty()
        fun salt(x: Double?) = x?.let { (Math.round(it * 100) / 100.0).toString() }.orEmpty()
        for (d in days.sortedBy { it.date }) for (e in d.entries) out.append(listOf(d.date, e.meal.name.lowercase(), e.name, n(e.grams), n(e.total.kcal), n(e.total.protein), n(e.total.carbs), n(e.total.fat), n(e.total.sat), n(e.total.sugar), n(e.total.fiber), salt(e.total.salt)).joinToString(",", transform = ::quote)).append('\n')
        return out.toString()
    }

    /** Every measure, one row a day, a column a measure (kg and cm). */
    fun body(l: List<Body>, zone: ZoneId = ZoneId.systemDefault()): String {
        val used = Measure.entries.filter { m -> l.any { m in it.values } }
        val out = StringBuilder((listOf("date") + used.map { it.name.lowercase() + "_" + it.unit.replace("%", "pct") }).joinToString(",")).append('\n')
        for (b in l.sortedBy { it.at }) out.append((listOf(LocalDateTime.ofInstant(Instant.ofEpochMilli(b.at), zone).toLocalDate().toString()) + used.map { m -> b.values[m]?.let { (Math.round(it * 100) / 100.0).toString() }.orEmpty() }).joinToString(",")).append('\n')
        return out.toString()
    }

    /** [known]: names recognised, with the exercise; [created]: exercises that had to be made. */
    class Import(val workouts: List<Workout>, val created: List<Exercise>, val known: Map<String, Exercise>, val skipped: Int)

    private val MONTHS = mapOf("ene" to 1, "jan" to 1, "feb" to 2, "mar" to 3, "abr" to 4, "apr" to 4, "may" to 5, "jun" to 6, "jul" to 7, "ago" to 8, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dic" to 12, "dec" to 12)

    fun date(s: String): LocalDateTime? {
        val t = s.trim().lowercase()
        Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})(?:[ t](\\d{1,2}):(\\d{2})(?::(\\d{2}))?)?").find(t)?.destructured?.let { (y, m, d, h, n, c) ->
            return runCatching { LocalDateTime.of(y.toInt(), m.toInt(), d.toInt(), h.ifEmpty { "12" }.toInt(), n.ifEmpty { "0" }.toInt(), c.ifEmpty { "0" }.toInt()) }.getOrNull()
        }
        Regex("(\\d{1,2})[ /.-]([a-zé]{3})[a-zé.]*[ /.-](\\d{4}),? +(\\d{1,2}):(\\d{2})").find(t)?.destructured?.let { (d, m, y, h, n) ->
            return MONTHS[m]?.let { runCatching { LocalDateTime.of(y.toInt(), it, d.toInt(), h.toInt(), n.toInt()) }.getOrNull() }
        }
        return null
    }

    /** "1h 5m", "45m", "3600". */
    private fun length(s: String): Long {
        s.trim().toLongOrNull()?.let { return it }
        fun part(u: String) = Regex("(\\d+)\\s*$u").find(s)?.groupValues?.get(1)?.toLong() ?: 0
        return part("h") * 3600 + part("m") * 60 + part("s")
    }

    private val GEAR = mapOf("barbell" to Gear.BARBELL, "barra" to Gear.BARBELL, "dumbbell" to Gear.DUMBBELL, "mancuerna" to Gear.DUMBBELL, "mancuernas" to Gear.DUMBBELL, "machine" to Gear.MACHINE, "maquina" to Gear.MACHINE, "smith" to Gear.MACHINE,
        "cable" to Gear.CABLE, "polea" to Gear.CABLE, "kettlebell" to Gear.KETTLEBELL, "band" to Gear.BAND, "banda" to Gear.BAND, "plate" to Gear.PLATE, "disco" to Gear.PLATE, "bodyweight" to Gear.NONE, "suspension" to Gear.SUSPENSION)
    private val NOISE = setOf("de", "en", "con", "a", "the", "with", "la", "el", "al", "y", "-", "")
    private fun words(s: String) = Library.plain(s).split(Regex("[^a-z0-9]+")).filter { it !in NOISE }.map { it.removeSuffix("s") }.toSet()

    fun match(name: String, all: List<Exercise>): Exercise? {
        val plain = Library.plain(name)
        all.firstOrNull { Library.plain(it.name) == plain }?.let { return it }
        val w = words(name)
        val gear = Library.plain(name).split(Regex("[^a-z]+")).firstNotNullOfOrNull { GEAR[it] }
        fun alike(a: Set<String>) = if (a.isEmpty()) 0.0 else a.intersect(w).size.toDouble() / a.union(w).size
        return all.map { e ->
            val names = listOf(words(e.name), words(e.name + " " + e.gear.es)) + listOfNotNull(Library.ALIAS[e.id]?.let(::words))
            e to (names.maxOf(::alike) + if (gear != null && gear == e.gear) .15 else if (gear != null) -.25 else 0.0) - (if (e.custom) 0.0 else e.tier * .01)
        }.maxByOrNull { it.second }?.takeIf { it.second >= .62 }?.first
    }
    private operator fun Pair<Exercise, Double>.minus(x: Double) = first to second - x

    /** [there]: start times already stored, so that importing the same file twice adds nothing. Null: not a table of workouts. */
    fun read(text: String, all: List<Exercise>, there: Set<Long> = emptySet(), zone: ZoneId = ZoneId.systemDefault()): Import? {
        val rows = parse(text)
        val head = rows.firstOrNull()?.map { Library.plain(it).replace(Regex("[^a-z0-9]+"), "_").trim('_') } ?: return null
        fun col(vararg n: String) = n.firstNotNullOfOrNull { x -> head.indexOf(x).takeIf { it >= 0 } } ?: -1
        val cDate = col("start_time", "date"); val cName = col("exercise_title", "exercise_name", "exercise")
        if (cDate < 0 || cName < 0) return null
        val cTitle = col("title", "workout_name"); val cEnd = col("end_time"); val cLength = col("duration", "workout_duration"); val cNotes = col("description", "workout_notes")
        val cNote = col("exercise_notes", "notes", "comment"); val cType = col("set_type"); val cOrder = col("set_order"); val cSuper = col("superset_id")
        val cKg = col("weight_kg", "weight_kgs", "weight"); val cLb = col("weight_lbs", "weight_lb"); val cUnit = col("weight_unit"); val cReps = col("reps")
        val cKm = col("distance_km", "distance"); val cMiles = col("distance_miles"); val cDistUnit = col("distance_unit"); val cSec = col("duration_seconds", "seconds", "time"); val cRpe = col("rpe")
        val known = HashMap<String, Exercise>()
        val made = LinkedHashMap<String, Exercise>()
        var skipped = 0
        val groups = LinkedHashMap<String, MutableList<List<String>>>()
        for (r in rows.drop(1)) groups.getOrPut(r.getOrElse(cDate) { "" } + "|" + r.getOrElse(cTitle) { "" }) { ArrayList() } += r
        // The tables have no milliseconds.
        val have = there.map { it / 1000 }.toSet()
        // Superset numbers start at 0 in some apps and at 1 in this one.
        val zero = rows.drop(1).any { it.getOrNull(cSuper)?.trim() in setOf("0", "0.0") }
        val out = ArrayList<Workout>()
        for ((_, g) in groups) {
            fun List<String>.at(c: Int) = if (c < 0) "" else getOrElse(c) { "" }.trim()
            fun List<String>.num(c: Int) = at(c).replace(',', '.').toDoubleOrNull()
            val start = date(g[0].at(cDate))?.atZone(zone)?.toInstant()?.toEpochMilli()
            if (start == null || start / 1000 in have) { skipped++; continue }
            val end = date(g[0].at(cEnd))?.atZone(zone)?.toInstant()?.toEpochMilli() ?: (start + length(g[0].at(cLength)) * 1000)
            val items = ArrayList<Item>()
            var key = 1
            for (r in g) {
                val name = r.at(cName)
                if (name.isEmpty() || r.at(cOrder).equals("Rest Timer", true)) continue
                val pound = r.at(cUnit).startsWith("lb", true)
                val kg = (r.num(cKg)?.let { if (pound) it * Units.LB else it } ?: r.num(cLb)?.let { it * Units.LB })
                val reps = r.num(cReps)?.toInt()?.takeIf { it > 0 }
                val meters = (r.num(cKm)?.let { if (r.at(cDistUnit).startsWith("mi", true)) it * 1609.344 else if (r.at(cDistUnit).equals("m", true)) it else it * 1000 } ?: r.num(cMiles)?.let { it * 1609.344 })?.takeIf { it > 0 }
                val sec = (if (':' in r.at(cSec)) r.at(cSec).split(':').fold(0) { a, x -> a * 60 + (x.toIntOrNull() ?: 0) } else r.num(cSec)?.toInt())?.takeIf { it > 0 }
                val e = known[name] ?: made[name]?.let { m -> if (m.kind == Kind.REPS && (kg ?: 0.0) > 0) m.copy(kind = Kind.WEIGHT_REPS).also { made[name] = it } else m } ?: match(name, all)?.also { known[name] = it } ?: Exercise(
                    // Two names that give the same id (other alphabets, signs) get a number each.
                    ("x-" + Library.plain(name).replace(Regex("[^a-z0-9]+"), "-").trim('-')).let { id -> val free = { x: String -> x != "x-" && made.values.none { it.id == x } && all.none { it.id == x } }
                        if (free(id)) id else generateSequence(2) { it + 1 }.map { "$id-$it" }.first(free) }, name,
                    Library.plain(name).split(Regex("[^a-z]+")).firstNotNullOfOrNull { GEAR[it] } ?: Gear.OTHER,
                    kind = when { reps != null && (kg ?: 0.0) > 0 -> Kind.WEIGHT_REPS; reps != null -> Kind.REPS; meters != null -> Kind.DISTANCE_TIME; else -> Kind.TIME }, custom = true,
                ).also { made[name] = it }
                val mark = (r.at(cType) + " " + r.at(cOrder)).lowercase()
                val type = when { "warm" in mark || r.at(cOrder) == "W" -> SetType.WARMUP; "drop" in mark || r.at(cOrder) == "D" -> SetType.DROP; "fail" in mark || r.at(cOrder) == "F" -> SetType.FAILURE; "deload" in mark -> SetType.DELOAD; else -> SetType.NORMAL }
                val set = WorkSet(type, if (e.kind.kg) kg else null, reps, sec, meters, r.num(cRpe), done = true, key = key++)
                if (set.reps == null && set.seconds == null && set.meters == null) continue
                val group = r.num(cSuper)?.toInt()?.plus(if (zero) 1 else 0)
                // In a superset the rows go one exercise, the other, the first again: each set joins its exercise.
                val at = if (items.lastOrNull()?.exercise == e.id) items.lastIndex else if (group != null) items.indexOfLast { it.exercise == e.id && it.superset == group } else -1
                if (at >= 0) items[at] = items[at].copy(sets = items[at].sets + set)
                else items += Item(e.id, listOf(set), r.at(cNote), superset = group, key = key++)
            }
            if (items.isEmpty()) { skipped++; continue }
            out += Workout("i$start" + out.count { it.start == start }.let { if (it == 0) "" else "-$it" }, g[0].at(cTitle).ifEmpty { tr("Entreno") }, start, maxOf(end, start), items, g[0].at(cNotes))
        }
        return Import(out, made.values.toList(), known, skipped)
    }
}
