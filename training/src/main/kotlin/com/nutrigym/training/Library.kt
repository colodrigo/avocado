package com.nutrigym.training

import java.text.Normalizer

/** Reads the text files the app carries: exercises.txt and programs.txt. */
object Library {
    private val GEAR = mapOf("B" to Gear.BARBELL, "D" to Gear.DUMBBELL, "M" to Gear.MACHINE, "C" to Gear.CABLE, "K" to Gear.KETTLEBELL, "P" to Gear.PLATE, "N" to Gear.NONE, "R" to Gear.BAND, "S" to Gear.SUSPENSION, "O" to Gear.OTHER)
    private val MUSCLE = mapOf(
        "ch" to Muscle.CHEST, "sh" to Muscle.SHOULDERS, "tri" to Muscle.TRICEPS, "bi" to Muscle.BICEPS, "fo" to Muscle.FOREARMS, "la" to Muscle.LATS, "ub" to Muscle.UPPER_BACK,
        "tr" to Muscle.TRAPS, "lb" to Muscle.LOWER_BACK, "ne" to Muscle.NECK, "ab" to Muscle.ABS, "qu" to Muscle.QUADS, "ha" to Muscle.HAMS, "gl" to Muscle.GLUTES, "ca" to Muscle.CALVES,
        "ad" to Muscle.ADDUCTORS, "abd" to Muscle.ABDUCTORS, "car" to Muscle.CARDIO, "fb" to Muscle.FULL_BODY, "ot" to Muscle.OTHER,
    )
    private val KIND = mapOf("W" to Kind.WEIGHT_REPS, "R" to Kind.REPS, "+" to Kind.WEIGHTED, "-" to Kind.ASSISTED, "T" to Kind.TIME, "WT" to Kind.WEIGHT_TIME, "DT" to Kind.DISTANCE_TIME, "WD" to Kind.WEIGHT_DISTANCE)
    private val PATTERN = mapOf(
        "SQ" to Pattern.SQUAT, "HI" to Pattern.HINGE, "LU" to Pattern.LUNGE, "HP" to Pattern.HORIZONTAL_PUSH, "VP" to Pattern.VERTICAL_PUSH, "HL" to Pattern.HORIZONTAL_PULL,
        "VL" to Pattern.VERTICAL_PULL, "IS" to Pattern.ISOLATION, "CO" to Pattern.CORE, "CA" to Pattern.CARDIO, "OT" to Pattern.OTHER,
    )

    fun exercises(text: String): List<Exercise> = text.lineSequence().filter { it.isNotBlank() && it[0] != '#' }.map { line ->
        val f = line.split('|')
        Exercise(
            f[0], f[1], GEAR.getValue(f[2]), MUSCLE.getValue(f[3]), f[4].split(',').filter { it.isNotEmpty() }.map { MUSCLE.getValue(it) },
            KIND.getValue(f[5]), PATTERN.getValue(f[6]), f[7].toInt(), f[8].split(';'),
        )
    }.toList()

    class Program(val id: String, val title: String, val level: String, val goal: String, val place: String, val text: String, val routines: List<Routine>) {
        val days get() = routines.size
    }

    /**
     * A program starts with "= id | title | level | goal | place | text", each day with "- title" and each exercise is
     * "exercise sets x reps", with reps "8", "8-12", "30s" or "2km", and then, if wanted, "r90" (rest), "s1" (superset).
     */
    fun programs(text: String): List<Program> {
        val out = ArrayList<Program>()
        var head: List<String>? = null
        val days = ArrayList<Routine>()
        fun close() { head?.let { h -> out += Program(h[0], h[1], h[2], h[3], h[4], h[5], days.toList()) }; days.clear() }
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line[0] == '#') continue
            when {
                line.startsWith("= ") -> { close(); head = line.drop(2).split('|').map { it.trim() } }
                line.startsWith("- ") -> days += Routine("${head!![0]}-${days.size + 1}", line.drop(2), order = days.size)
                else -> days[days.lastIndex] = days.last().let { it.copy(items = it.items + item(line, it.items.size + 1)) }
            }
        }
        close()
        return out
    }

    fun item(line: String, key: Int): Item {
        val w = line.split(' ').filter { it.isNotEmpty() }
        val (n, reps) = w[1].split('x')
        val rest = w.drop(2).firstOrNull { it[0] == 'r' }?.drop(1)?.toInt()
        val sup = w.drop(2).firstOrNull { it[0] == 's' }?.drop(1)?.toInt()
        val set = when {
            reps.endsWith("km") -> WorkSet(meters = reps.dropLast(2).toDouble() * 1000)
            reps.endsWith("s") -> WorkSet(seconds = reps.dropLast(1).toInt())
            '-' in reps -> reps.split('-').let { WorkSet(reps = it[0].toInt(), repsMax = it[1].toInt()) }
            else -> WorkSet(reps = reps.toInt())
        }
        return Item(w[0], List(n.toInt()) { set.copy(key = it + 1) }, rest = rest, superset = sup, key = key)
    }

    /** Without accents nor capitals, to search. */
    private val ACCENTS = Regex("\\p{M}+")
    fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(ACCENTS, "")

    /** Every word must appear, in any order; a name that starts like the search goes first. */
    /** [say]: the muscles and the gear as the app shows them, to find them also in another language. */
    fun search(all: List<Exercise>, words: String, gear: Set<Gear> = emptySet(), muscles: Set<Muscle> = emptySet(), used: Map<String, Int> = emptyMap(), say: (String) -> String = { it }): List<Exercise> {
        val w = plain(words).split(' ').filter { it.isNotEmpty() }
        return all.filter { e ->
            (gear.isEmpty() || e.gear in gear) && (muscles.isEmpty() || e.main in muscles) &&
                (w.isEmpty() || plain("${e.name} ${e.gear.es} ${e.main.es} ${say(e.gear.es)} ${say(e.main.es)} ${ALIAS[e.id].orEmpty()}").let { t -> w.all { it in t } })
        }.sortedWith(compareByDescending<Exercise> { w.isNotEmpty() && plain(it.name).startsWith(w[0]) }.thenByDescending { used[it.id] ?: 0 }.thenBy { it.tier }.thenBy { plain(it.name) })
    }

    /** Other names people search for. Also used to recognise exercises of other apps. */
    val ALIAS = mapOf(
        "bench" to "bench press barbell press plano", "bench-db" to "bench press dumbbell", "bench-incline" to "incline bench press barbell", "bench-incline-db" to "incline bench press dumbbell",
        "squat" to "squat barbell back squat", "squat-front" to "front squat barbell", "deadlift" to "deadlift barbell convencional", "deadlift-sumo" to "sumo deadlift barbell", "rdl" to "romanian deadlift barbell rdl", "rdl-db" to "romanian deadlift dumbbell rdl",
        "ohp" to "overhead press barbell shoulder press barbell ohp", "ohp-db" to "shoulder press dumbbell overhead press dumbbell", "pullup" to "pull up pullup", "chinup" to "chin up chinup", "lat-pulldown" to "lat pulldown cable jalon dorsal",
        "row-barbell" to "bent over row barbell", "row-db" to "dumbbell row one arm row", "row-cable" to "seated cable row seated row remo gironda", "row-tbar" to "t bar row", "row-machine" to "seated row machine", "face-pull" to "face pull",
        "lateral-db" to "lateral raise dumbbell", "lateral-cable" to "lateral raise cable", "lateral-machine" to "lateral raise machine", "front-raise-db" to "front raise dumbbell", "rear-fly-db" to "rear delt fly dumbbell reverse fly", "rear-fly-machine" to "rear delt reverse fly machine",
        "curl-bb" to "bicep curl barbell", "curl-db" to "bicep curl dumbbell", "curl-hammer" to "hammer curl dumbbell", "curl-ez" to "ez bar biceps curl", "curl-preacher" to "preacher curl barbell", "curl-cable" to "bicep curl cable", "curl-incline" to "incline curl dumbbell seated incline curl",
        "pushdown" to "triceps pushdown", "pushdown-rope" to "triceps rope pushdown", "skullcrusher" to "skullcrusher barbell lying triceps extension rompecraneos", "overhead-cable" to "overhead triceps extension cable", "overhead-db" to "triceps extension dumbbell",
        "dips-chest" to "chest dip", "dips-triceps" to "triceps dip", "pushup" to "push up pushup lagartijas", "fly-cable" to "cable fly crossover", "fly-db" to "chest fly dumbbell", "pec-deck" to "chest fly machine butterfly pec deck", "chest-press" to "chest press machine",
        "leg-press" to "leg press", "leg-extension" to "leg extension machine", "leg-curl-lying" to "lying leg curl machine", "leg-curl-seated" to "seated leg curl machine", "squat-hack" to "hack squat machine", "bulgarian" to "bulgarian split squat", "lunge-db" to "lunge dumbbell estocadas", "goblet" to "goblet squat",
        "hip-thrust" to "hip thrust barbell empuje de cadera", "hip-thrust-machine" to "hip thrust machine", "glute-bridge" to "glute bridge", "abduction-machine" to "hip abduction machine", "adduction-machine" to "hip adduction machine", "kickback-cable" to "glute kickback",
        "calf-standing" to "standing calf raise pantorrillas", "calf-seated" to "seated calf raise pantorrillas", "calf-press" to "calf press leg press pantorrillas", "plank" to "plank", "crunch" to "crunch", "crunch-cable" to "cable crunch", "leg-raise-hang" to "hanging leg raise", "russian-twist" to "russian twist", "ab-wheel" to "ab wheel",
        "shrug-bb" to "shrug barbell", "shrug-db" to "shrug dumbbell", "back-extension" to "back extension hyperextension hiperextensiones", "good-morning" to "good morning barbell", "farmer" to "farmers walk", "swing" to "kettlebell swing", "burpee" to "burpee",
        "run" to "running", "treadmill" to "treadmill", "walk" to "walking", "bike" to "cycling", "bike-static" to "stationary bike spinning", "elliptical" to "elliptical", "rower" to "rowing machine", "jump-rope" to "jump rope", "stairs" to "stair machine climber", "swim" to "swimming",
        "arnold" to "arnold press dumbbell", "upright-row" to "upright row barbell", "pullover-cable" to "straight arm pulldown", "curl-concentration" to "concentration curl", "bench-close" to "close grip bench press barbell", "ohp-machine" to "shoulder press machine", "pullup-assisted" to "pull up assisted", "dips-assisted" to "dip assisted",
    )

    /** What can replace an exercise: same muscle and, better, the same movement with other equipment. */
    fun substitutes(e: Exercise, all: List<Exercise>, used: Map<String, Int> = emptyMap()): List<Exercise> = all.filter { it.id != e.id && it.main == e.main && it.kind.reps == e.kind.reps }
        .sortedWith(compareByDescending<Exercise> { it.pattern == e.pattern }.thenByDescending { it.gear != e.gear }.thenByDescending { (used[it.id] ?: 0) > 0 }.thenBy { it.tier }).take(12)
}
