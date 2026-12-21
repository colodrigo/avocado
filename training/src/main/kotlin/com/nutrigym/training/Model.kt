package com.nutrigym.training

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * Everything the training part stores. Each thing is one JSON document: a new field needs a default value and
 * old data (or an old backup) keeps loading, without database migrations.
 */

/** Unknown fields are ignored, so that a backup of a newer version still opens. */
val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }

enum class Muscle(private val es0: String, val upper: Boolean?) {
    CHEST("Pecho", true), SHOULDERS("Hombros", true), TRICEPS("Tríceps", true), BICEPS("Bíceps", true),
    FOREARMS("Antebrazos", true), LATS("Dorsales", true), UPPER_BACK("Espalda alta", true), TRAPS("Trapecio", true),
    LOWER_BACK("Lumbares", true), NECK("Cuello", true), ABS("Abdominales", true),
    QUADS("Cuádriceps", false), HAMS("Isquiotibiales", false), GLUTES("Glúteos", false), CALVES("Gemelos", false),
    ADDUCTORS("Aductores", false), ABDUCTORS("Abductores", false),
    CARDIO("Cardio", null), FULL_BODY("Cuerpo entero", null), OTHER("Otro", null); val es get() = tr(es0);

    companion object { val BODY = entries.filter { it.upper != null } }
}

enum class Gear(private val es0: String) {
    BARBELL("Barra"), DUMBBELL("Mancuerna"), MACHINE("Máquina"), CABLE("Polea"), KETTLEBELL("Pesa rusa"),
    PLATE("Disco"), BAND("Banda"), SUSPENSION("Suspensión"), NONE("Sin equipo"), OTHER("Otro"); val es get() = tr(es0);
}

/** What is written down in each set. */
enum class Kind(private val es0: String) {
    WEIGHT_REPS("Peso y repeticiones"), REPS("Solo repeticiones"), WEIGHTED("Peso corporal con lastre"),
    ASSISTED("Peso corporal asistido"), TIME("Duración"), WEIGHT_TIME("Peso y duración"),
    DISTANCE_TIME("Distancia y duración"), WEIGHT_DISTANCE("Peso y distancia"); val es get() = tr(es0);

    val kg get() = this == WEIGHT_REPS || this == WEIGHTED || this == ASSISTED || this == WEIGHT_TIME || this == WEIGHT_DISTANCE
    val reps get() = this == WEIGHT_REPS || this == REPS || this == WEIGHTED || this == ASSISTED
    val time get() = this == TIME || this == WEIGHT_TIME || this == DISTANCE_TIME
    val distance get() = this == DISTANCE_TIME || this == WEIGHT_DISTANCE
}

/** The movement: what the planner mixes, and what makes a good substitute. */
enum class Pattern { SQUAT, HINGE, LUNGE, HORIZONTAL_PUSH, VERTICAL_PUSH, HORIZONTAL_PULL, VERTICAL_PULL, ISOLATION, CORE, CARDIO, OTHER }

@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val gear: Gear = Gear.OTHER,
    val main: Muscle = Muscle.OTHER,
    val also: List<Muscle> = emptyList(),
    val kind: Kind = Kind.WEIGHT_REPS,
    val pattern: Pattern = Pattern.OTHER,
    /** 1: everybody's basics, 2: common, 3: less usual. */
    val tier: Int = 3,
    val steps: List<String> = emptyList(),
    val custom: Boolean = false,
)

enum class SetType(private val es0: String, private val es1: String, private val en1: String = es1) {
    NORMAL("Serie normal", ""), WARMUP("Calentamiento", "C", "W"), DROP("Serie descendente", "D"), FAILURE("Serie al fallo", "F"), DELOAD("Serie de descarga", "L"); val es get() = tr(es0);
    val letter get() = if (Numbers.english) en1 else es1
    /** Warm-ups and deload sets: done light on purpose, so they never count in records, volume or charts. */
    val light get() = this == WARMUP || this == DELOAD
}

@Serializable
data class WorkSet(
    val type: SetType = SetType.NORMAL,
    val kg: Double? = null,
    val reps: Int? = null,
    val seconds: Int? = null,
    val meters: Double? = null,
    val rpe: Double? = null,
    val done: Boolean = false,
    /** Only in plans: "8 to 12". [reps] is then the lower end. */
    val repsMax: Int? = null,
    /** Stays the same while the set is moved or edited. */
    val key: Int = 0,
    /** During a workout: what the routine asked for. */
    val plan: WorkSet? = null,
) {
    val blank get() = kg == null && reps == null && seconds == null && meters == null
}

/** An exercise inside a workout or a routine. */
@Serializable
data class Item(
    val exercise: String,
    val sets: List<WorkSet> = emptyList(),
    val note: String = "",
    /** Seconds; 0: no timer; null: the one in the settings. */
    val rest: Int? = null,
    /** Exercises with the same number are done in turns. */
    val superset: Int? = null,
    /** Raise the weight by itself when every set reaches the top of the range. */
    val progress: Boolean = false,
    /** Warm-up sets are put in by themselves when the workout starts, from the weight of the first hard set. */
    val warm: Boolean = false,
    val key: Int = 0,
)

@Serializable
data class Workout(
    val id: String,
    val title: String,
    val start: Long,
    val end: Long = 0,
    val items: List<Item> = emptyList(),
    val notes: String = "",
    val routine: String? = null,
    val photo: String? = null,
    /** How it felt, 1 to 5. */
    val feel: Int? = null,
    /** An easy week: it does not count as the last time nor as a failure. */
    val deload: Boolean = false,
    /** While it is going on: when the last set was ticked. */
    val touched: Long = 0,
    /** While it is going on: the key of the set chosen on the lock screen. 0: the one that comes. */
    val at: Int = 0,
    /** Time stopped with "Pausar", in ms, and while stopped, since when. The start stays the real one. */
    val paused: Long = 0,
    val pausedAt: Long = 0,
) {
    val seconds get() = ((end - start - paused) / 1000).coerceAtLeast(0)
    /** The moment from which the clock of a workout going on counts, as if it had never stopped. */
    val clockFrom get() = start + paused
}

@Serializable
data class Routine(
    val id: String,
    val title: String,
    val items: List<Item> = emptyList(),
    val folder: String? = null,
    val order: Int = 0,
    val notes: String = "",
)

@Serializable
data class Folder(val id: String, val title: String, val order: Int = 0, val open: Boolean = true)

enum class Measure(private val es0: String, val unit: String) {
    WEIGHT("Peso corporal", "kg"), FAT("Grasa corporal", "%"), WAIST("Cintura", "cm"), HIPS("Cadera", "cm"), CHEST("Pecho", "cm"),
    SHOULDERS("Hombros", "cm"), NECK("Cuello", "cm"), ABDOMEN("Abdomen", "cm"),
    LEFT_ARM("Bíceps izquierdo", "cm"), RIGHT_ARM("Bíceps derecho", "cm"), LEFT_FOREARM("Antebrazo izquierdo", "cm"), RIGHT_FOREARM("Antebrazo derecho", "cm"),
    LEFT_THIGH("Muslo izquierdo", "cm"), RIGHT_THIGH("Muslo derecho", "cm"), LEFT_CALF("Gemelo izquierdo", "cm"), RIGHT_CALF("Gemelo derecho", "cm"); val es get() = tr(es0)
}

/** The measurements of one day. */
@Serializable
data class Body(val id: String, val at: Long, val values: Map<Measure, Double> = emptyMap(), val photo: String? = null)

@Serializable
data class Settings(
    val rest: Int = 120,
    val sound: Boolean = true,
    val vibrate: Boolean = true,
    val keepScreenOn: Boolean = true,
    val mondayFirst: Boolean = true,
    val weeklyGoal: Int = 3,
    val showRpe: Boolean = false,
    val pounds: Boolean = false,
    val barKg: Double = 20.0,
    /** Pairs of each plate, in the unit in use. */
    val plates: Map<String, Int> = PLATES_KG,
    /** Percentage of the working weight to repetitions; 0 %: the empty bar. */
    val warmup: List<WarmupStep> = listOf(WarmupStep(0, 10), WarmupStep(50, 6), WarmupStep(70, 4), WarmupStep(85, 2)),
    /** Add the body weight to the volume of pull-ups, dips and the like. */
    val bodyweightVolume: Boolean = false,
    /** The volume of a dumbbell exercise counts both: the weight written is that of one. */
    val bothDumbbells: Boolean = false,
    /** Reps in reserve instead of RPE (10 - RPE). */
    val rir: Boolean = false,
    val warmupRest: Int = 60,
    val dropRest: Int = 0,
    /** Own choices for each exercise. */
    val prefs: Map<String, Prefs> = emptyMap(),
    /** Folder the user chose for the automatic copies. */
    val backupFolder: String? = null,
    /** How much faster than usual the figures move. */
    val figureSpeed: Double = 1.0,
    /** The end of the rest sounds as music does: in the headphones, and with the phone silenced. */
    val asMusic: Boolean = false,
    /** A short beep or buzz 10 s before the rest ends. */
    val warn: Boolean = true,
    /** Numbers and lines on the body chart, to tell the muscles apart. Off: a cleaner picture. */
    val muscleNumbers: Boolean = false,
    val profile: Profile? = null,
    val diet: Diet? = null,
    /** The cards of the first screen, in order. Null: the usual ones. */
    val home: List<String>? = null,
    /** With the phone locked in the middle of a workout, a small menu to go on with it. */
    val lockMenu: Boolean = true,
    /** Languages of the labels turned off, and those added by the user: the name of the file and its text. */
    val labelsOff: Set<String> = emptySet(),
    val ownLabels: Map<String, String> = emptyMap(),
    /** The first steps were finished or skipped. */
    val started: Boolean = false,
    /** The colour of the buttons and marks: green, orange, yellow, red or blue. */
    val accent: String = "green",
    /** With it, the copies go sealed (Seal). Empty: as they are. */
    val backupPassword: String = "",
    /** Language of the app: "es" or "en". */
    val language: String = "es",
    /** Foods and recipes kept at the top when a meal is written. */
    val pinned: Set<String> = emptySet(),
)

/** [note] is seen every time the exercise is done; [step]: smallest jump of weight; [bar]: weight of its bar. */
@Serializable data class Prefs(val note: String = "", val step: Double? = null, val bar: Double? = null)

@Serializable data class WarmupStep(val percent: Int, val reps: Int)

val PLATES_KG = mapOf("25" to 4, "20" to 4, "15" to 2, "10" to 2, "5" to 2, "2.5" to 2, "1.25" to 2)
val PLATES_LB = mapOf("45" to 4, "35" to 2, "25" to 2, "10" to 2, "5" to 2, "2.5" to 2)

/** A whole copy of the data. */
@Serializable
data class Backup(
    /** Always written, to know a copy of this app from any other file. */
    val app: String = "",
    val version: Int = 1,
    val at: Long = 0,
    val workouts: List<Workout> = emptyList(),
    val routines: List<Routine> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    val body: List<Body> = emptyList(),
    val settings: Settings? = null,
    val foods: List<Food> = emptyList(),
    val recipes: List<Recipe> = emptyList(),
    val days: List<Day> = emptyList(),
    val supplements: List<Supplement> = emptyList(),
    val goals: List<Goal> = emptyList(),
)
