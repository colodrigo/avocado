package com.nutrigym

import com.nutrigym.training.tr

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.nutrigym.training.Backup
import com.nutrigym.training.Body
import com.nutrigym.training.Day
import com.nutrigym.training.Exercise
import com.nutrigym.training.Food
import com.nutrigym.training.Foods
import com.nutrigym.training.Meal
import com.nutrigym.training.Folder
import com.nutrigym.training.History
import com.nutrigym.training.Item
import com.nutrigym.training.Sex
import com.nutrigym.training.Library
import com.nutrigym.training.Measure
import com.nutrigym.training.Prefs
import com.nutrigym.training.Recipe
import com.nutrigym.training.Routine
import com.nutrigym.training.Session
import com.nutrigym.training.Settings
import com.nutrigym.training.Goal
import com.nutrigym.training.Supplement
import com.nutrigym.training.Workout
import com.nutrigym.training.json
import kotlinx.serialization.KSerializer
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/** One table of JSON documents: a new field in the model never needs a migration. */
class Db(c: Context) : SQLiteOpenHelper(c, "nutrigym.db", null, 1) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.enableWriteAheadLogging()
        db.execSQL("PRAGMA synchronous=NORMAL")
    }
    override fun onCreate(db: SQLiteDatabase) = db.execSQL("CREATE TABLE doc(kind TEXT NOT NULL, id TEXT NOT NULL, json TEXT NOT NULL, PRIMARY KEY(kind, id))")
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit

    fun put(kind: String, id: String, text: String) {
        writableDatabase.insertWithOnConflict("doc", null, ContentValues(3).apply { put("kind", kind); put("id", id); put("json", text) }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun delete(kind: String, id: String) { writableDatabase.delete("doc", "kind=? AND id=?", arrayOf(kind, id)) }
    /** Many writes as one: one trip to the disk instead of one each (an import of 500 workouts). */
    fun together(f: () -> Unit) { val d = writableDatabase; d.beginTransaction(); try { f(); d.setTransactionSuccessful() } finally { d.endTransaction() } }

    /** Every document at once, by kind: one reading of the table when the app opens. */
    fun everything(): Map<String, List<String>> = readableDatabase.rawQuery("SELECT kind, json FROM doc", null).use { c ->
        val out = HashMap<String, MutableList<String>>(); while (c.moveToNext()) out.getOrPut(c.getString(0)) { ArrayList() } += c.getString(1); out
    }
    fun <T> parse(texts: List<String>?, s: KSerializer<T>): List<T> =
        buildList { for (t in texts.orEmpty()) runCatching { json.decodeFromString(s, t) }.onFailure { broken = true }.getOrNull()?.let { add(it) } }

    /** Something could not be read: then nothing is cleaned, in case it can be read by a later version. */
    var broken = false; private set

    /** A document that cannot be read is skipped, not fatal. */
    fun <T> all(kind: String, s: KSerializer<T>): List<T> = readableDatabase.rawQuery("SELECT json FROM doc WHERE kind=?", arrayOf(kind)).use { c ->
        buildList { while (c.moveToNext()) runCatching { json.decodeFromString(s, c.getString(0)) }.onFailure { broken = true }.getOrNull()?.let { add(it) } }
    }
}

/**
 * All the data of the training part. The screens read it as state; every change is applied at once in memory and
 * written by a single thread, in order.
 */
object Store {
    private lateinit var db: Db
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "store") }
    private val thinker = Executors.newSingleThreadExecutor { Thread(it, "history") }

    var ready by mutableStateOf(false); private set
    /** The same as [ready], safe to read from any thread. */
    @Volatile var opened = false; private set
    var library: List<Exercise> = emptyList(); private set
    var programs: List<Library.Program> = emptyList(); private set
    @Volatile private var byId: Map<String, Exercise> = emptyMap()

    var exercises by mutableStateOf<List<Exercise>>(emptyList()); private set
    var history by mutableStateOf(History(emptyList(), ::exercise)); private set
    var routines by mutableStateOf<List<Routine>>(emptyList()); private set
    var folders by mutableStateOf<List<Folder>>(emptyList()); private set
    /** The foods of the user, and what was eaten each day ("2026-12-17"). */
    var foods by mutableStateOf<List<Food>>(emptyList()); private set
    var recipes by mutableStateOf<List<Recipe>>(emptyList()); private set
    var diary by mutableStateOf<Map<String, Day>>(emptyMap()); private set
    var body by mutableStateOf<List<Body>>(emptyList()); private set
    var supplements by mutableStateOf<List<Supplement>>(emptyList()); private set
    var goals by mutableStateOf<List<Goal>>(emptyList()); private set
    var settings by mutableStateOf(Settings()); private set
    /** The workout being done. It survives the app being closed. */
    var live by mutableStateOf<Workout?>(null); private set

    fun open(c: Context) = writer.execute {
        load(c.applicationContext)
        Files.figure(c, "")
        runCatching { Scan.forget(c) }
        // The body chart, read now and not when a screen shows it.
        runCatching { com.nutrigym.ui.Chart.figure(c, if (settings.profile?.sex == Sex.WOMAN) "f" else "m") }
        android.os.Handler(c.mainLooper).post { Rest.recover(c); if (live != null || Rest.end > 0) Rest.show(c); Reminders.arm(c) }
    }

    fun load(c: Context) {
        fun asset(name: String) = c.assets.open(name).use { it.readBytes().toString(Charsets.UTF_8) }
        db = Db(c)
        val docs = db.everything()
        val own = db.parse(docs["exercise"], Exercise.serializer())
        // The first time, the language of the phone if it is not Spanish: it can be changed in the first steps.
        val set = db.parse(docs["settings"], Settings.serializer()).firstOrNull() ?: Settings(language = if (java.util.Locale.getDefault().language == "es") "es" else "en")
        texts(c, set.language)
        val weights = db.parse(docs["body"], Body.serializer()).sortedByDescending { it.at }
        index(own); Languages.apply(set)
        val h = make(db.parse(docs["workout"], Workout.serializer()), weights, set)
        val r = db.parse(docs["routine"], Routine.serializer()).sortedBy { it.order }
        val f = db.parse(docs["folder"], Folder.serializer()).sortedBy { it.order }
        val eaten = db.parse(docs["day"], Day.serializer()).associateBy { it.date }; val list = db.parse(docs["food"], Food.serializer()); val dishes = db.parse(docs["recipe"], Recipe.serializer())
        val now = db.parse(docs["live"], Workout.serializer()).firstOrNull()
        val pills = db.parse(docs["supplement"], Supplement.serializer()).sortedBy { it.id }; val aims = db.parse(docs["goal"], Goal.serializer()).sortedByDescending { it.start }
        Snapshot.withMutableSnapshot { supplements = pills; goals = aims; exercises = own + library; settings = set; body = weights; history = h; made = h; routines = r; folders = f; foods = list; recipes = dishes; diary = eaten; live = now; ready = true }
        opened = true
        // Photos of things already deleted. A day of margin, for what is being written now.
        val used = (h.workouts.mapNotNull { it.photo } + weights.mapNotNull { it.photo } + listOfNotNull(now?.photo)).toSet()
        if (!db.broken) for (f in java.io.File(c.filesDir, "photos").listFiles().orEmpty()) if (f.name !in used && System.currentTimeMillis() - f.lastModified() > History.DAY) f.delete()
    }

    /** For the tests, and to leave nothing half written. */
    fun flush() { writer.submit {}.get(); thinker.submit {}.get(); if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) made?.let { if (history !== it) { history = it; saving.clear() } } }

    // The exercises and programmes come in the language of the app. Before the rest is read.
    private fun texts(c: Context, language: String) {
        fun asset(name: String) = runCatching { c.assets.open(com.nutrigym.ui.Tr.asset(name, language)).use { it.readBytes().toString(Charsets.UTF_8) } }.getOrElse { c.assets.open(name).use { it.readBytes().toString(Charsets.UTF_8) } }
        com.nutrigym.ui.Tr.load(c, language)
        library = Library.exercises(asset("exercises.txt")); programs = Library.programs(asset("programs.txt"))
    }
    /** Another language: the texts, the exercises and the programmes, at once. */
    fun language(c: Context, l: String) {
        if (l == settings.language) return
        texts(c, l); val own = exercises.filter { it.custom }; index(own)
        exercises = own + library; change { it.copy(language = l) }; rebuild({ it })
    }
    private fun index(own: List<Exercise>) { byId = (library + own).associateBy { it.id } }
    fun exercise(id: String): Exercise = byId[id] ?: Exercise(id, tr("Ejercicio borrado"), custom = true)

    private fun make(w: List<Workout>, b: List<Body>, s: Settings): History {
        val kilos = b.mapNotNull { x -> x.values[Measure.WEIGHT]?.let { x.at to it } }
        return History(w, ::exercise, { at -> if (!s.bodyweightVolume || kilos.isEmpty()) null else (kilos.firstOrNull { it.first <= at } ?: kilos.last()).second }, mondayFirst = s.mondayFirst, both = s.bothDumbbells)
    }
    // The history is made apart and handed to the screens on the main thread. [made] is the newest, for the next
    // change to start from it even before the screens have it. [saving]: workouts not yet in the history shown.
    @Volatile private var made: History? = null
    val saving = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private fun rebuild(change: (List<Workout>) -> List<Workout>, then: () -> Unit = {}) = thinker.execute {
        // Only the ones this history has: another one may be on its way.
        val ids = HashSet(saving)
        val h = make(change((made ?: history).workouts), body, settings); made = h
        main.post { history = h; saving.removeAll(ids); then() }
    }

    /** Changes written since the app started, for the daily copy. */
    @Volatile var writes = 0; private set
    private fun <T> put(kind: String, id: String, s: KSerializer<T>, x: T) { writes++; writer.execute { db.put(kind, id, json.encodeToString(s, x)) } }
    private fun drop(kind: String, id: String) { writes++; writer.execute { db.delete(kind, id) } }
    private fun <T> putAll(kind: String, l: List<Pair<String, T>>, s: KSerializer<T>) { writes++; writer.execute { db.together { for ((id, x) in l) db.put(kind, id, json.encodeToString(s, x)) } } }

    fun newId(): String = java.lang.Long.toString(System.currentTimeMillis(), 36) + java.lang.Long.toString((Math.random() * 46656).toLong(), 36)

    // --- Workouts

    private val none = Workout("", "", 0)
    private val waiting = AtomicReference<Workout?>()
    /** Called at every touch. If the disk is slower than the fingers, only the last version is written. */
    fun keepLive(w: Workout?) {
        live = w
        if (waiting.getAndSet(w ?: none) == null) writer.execute {
            val x = waiting.getAndSet(null)
            if (x === none) db.delete("live", "now") else if (x != null) db.put("live", "now", json.encodeToString(Workout.serializer(), x))
        }
    }

    fun startRoutine(r: Routine, easy: Boolean = false): Workout = Session.start(r).let { if (easy) Session.lighter(it) else it }.let { begin(Workout("live", r.title, System.currentTimeMillis(), items = it, routine = r.id.takeIf { id -> routines.any { it.id == id } }, deload = easy)) }.also { w ->
        // The warm-ups asked for in the routine, worked out from the weight of today. Without a known weight there are none yet.
        if (!easy && w.items.any { it.warm }) com.nutrigym.ui.Editor.live(w).let { ed -> for ((i, x) in w.items.withIndex()) if (x.warm && x.sets.none { it.type == com.nutrigym.training.SetType.WARMUP }) ed.warmups(i).takeIf { it.isNotEmpty() }?.let { ed.addWarmups(i, it) } }
    }
    fun startEmpty() = begin(Workout("live", "", System.currentTimeMillis()))
    fun startAgain(w: Workout) = begin(Workout("live", w.title, System.currentTimeMillis(), items = Session.repeat(w), routine = w.routine))
    private fun begin(w: Workout): Workout { keepLive(w); return w }

    fun saveWorkout(w: Workout, then: () -> Unit = {}) {
        saving += w.id
        put("workout", w.id, Workout.serializer(), w)
        rebuild({ l -> l.filter { it.id != w.id } + w }, then)
    }
    fun saveWorkouts(w: List<Workout>, then: () -> Unit = {}) {
        putAll("workout", w.map { it.id to it }, Workout.serializer())
        val ids = w.map { it.id }.toSet()
        rebuild({ l -> l.filter { it.id !in ids } + w }, then)
    }
    fun deleteWorkout(id: String) { drop("workout", id); rebuild({ l -> l.filter { it.id != id } }) }

    // --- Routines

    fun saveRoutine(r: Routine) {
        val x = if (routines.any { it.id == r.id }) r else r.copy(order = (routines.maxOfOrNull { it.order } ?: 0) + 1)
        routines = (routines.filter { it.id != r.id } + x).sortedBy { it.order }
        put("routine", x.id, Routine.serializer(), x)
    }
    fun deleteRoutine(id: String) { routines = routines.filter { it.id != id }; drop("routine", id) }

    /** Within one folder: the routine at [from] goes to [to]; the others keep their places. */
    fun reorderRoutines(folder: String?, from: Int, to: Int) {
        val near = routines.filter { it.folder == folder }.toMutableList()
        if (from !in near.indices || to !in near.indices) return
        near.add(to, near.removeAt(from))
        var k = 0
        routines = routines.map { if (it.folder == folder) near[k++] else it }.mapIndexed { i, x -> x.copy(order = i) }
        putAll("routine", routines.map { it.id to it }, Routine.serializer())
    }

    /** New order inside its folder. */
    fun moveRoutine(r: Routine, by: Int) {
        val near = routines.filter { it.folder == r.folder }
        val other = near.getOrNull(near.indexOfFirst { it.id == r.id } + by) ?: return
        val all = routines.mapIndexed { i, x -> x.copy(order = i) }
        val a = all.first { it.id == r.id }; val b = all.first { it.id == other.id }
        routines = all.map { if (it.id == a.id) a.copy(order = b.order) else if (it.id == b.id) b.copy(order = a.order) else it }.sortedBy { it.order }
        putAll("routine", routines.map { it.id to it }, Routine.serializer())
    }

    fun saveFolder(f: Folder) { folders = (folders.filter { it.id != f.id } + f).sortedBy { it.order }; put("folder", f.id, Folder.serializer(), f) }
    /** The routines stay, without folder, unless asked. */
    fun deleteFolder(id: String, routinesToo: Boolean = false) {
        for (r in routines.filter { it.folder == id }) if (routinesToo) deleteRoutine(r.id) else saveRoutine(r.copy(folder = null))
        folders = folders.filter { it.id != id }; drop("folder", id)
    }
    fun addFolder(title: String, list: List<Routine>): Folder {
        val f = Folder(newId(), title, (folders.minOfOrNull { it.order } ?: 0) - 1)
        saveFolder(f)
        list.forEachIndexed { n, r -> saveRoutine(r.copy(id = newId() + n, folder = f.id)) }
        return f
    }

    // --- Exercises, body and settings

    fun saveExercise(e: Exercise) = saveExercises(listOf(e))
    fun saveExercises(l: List<Exercise>) {
        val ids = l.map { it.id }.toSet()
        val own = exercises.filter { it.custom && it.id !in ids } + l
        index(own); exercises = own.sortedBy { it.name } + library
        putAll("exercise", l.map { it.id to it }, Exercise.serializer())
        rebuild({ it })
    }
    /** Only possible while nothing uses it. */
    fun deleteExercise(id: String) {
        val own = exercises.filter { it.custom && it.id != id }
        index(own); exercises = own + library
        drop("exercise", id)
    }
    /** Everything done with [from] is now of [into]: workouts, routines, the one going on and goals. Then [from] goes. */
    fun mergeExercise(from: String, into: String) {
        if (from == into) return
        fun fix(l: List<Item>) = l.map { if (it.exercise == from) it.copy(exercise = into) else it }
        // The newest history, which may hold a workout just saved and not yet on the screens.
        val changed = (made ?: history).workouts.filter { w -> w.items.any { it.exercise == from } }.map { it.copy(items = fix(it.items)) }
        // Its note, weight steps and bar go with it when the other has none of its own.
        settings.prefs[from]?.let { p -> change { s -> s.copy(prefs = (if (into in s.prefs) s.prefs else s.prefs + (into to p)) - from) } }
        for (r in routines.filter { r -> r.items.any { it.exercise == from } }) saveRoutine(r.copy(items = fix(r.items)))
        live?.let { w -> if (w.items.any { it.exercise == from }) keepLive(w.copy(items = fix(w.items))) }
        for (g in goals.filter { it.exercise == from }) saveGoal(g.copy(exercise = into))
        // The workouts first, and the exercise gone only after: never a moment with "deleted exercise" on the screen.
        if (changed.isNotEmpty()) saveWorkouts(changed) { deleteExercise(from) } else deleteExercise(from)
    }
    fun uses(id: String) = history.of(id).isNotEmpty() || routines.any { r -> r.items.any { it.exercise == id } } || live?.items?.any { it.exercise == id } == true || goals.any { it.exercise == id }

    fun saveBody(b: Body) { body = (body.filter { it.id != b.id } + b).sortedByDescending { it.at }; put("body", b.id, Body.serializer(), b); if (settings.bodyweightVolume) rebuild({ it })
        // A goal of a measure made before any was written down starts from the first one.
        for (g in goals) if (g.kind == com.nutrigym.training.GoalKind.MEASURE && g.from == g.target && g.measure != null) b.values[g.measure]?.let { if (it != g.target) saveGoal(g.copy(from = it)) }
    }
    fun deleteBody(id: String) { body = body.filter { it.id != id }; drop("body", id); if (settings.bodyweightVolume) rebuild({ it }) }

    // --- Supplements and challenges. Whoever changes a reminder calls Reminders.arm.

    fun saveSupplement(s: Supplement) { supplements = (supplements.filter { it.id != s.id } + s).sortedBy { it.id }; put("supplement", s.id, Supplement.serializer(), s) }
    fun deleteSupplement(id: String) { supplements = supplements.filter { it.id != id }; drop("supplement", id) }
    fun saveGoal(g: Goal) { goals = (goals.filter { it.id != g.id } + g).sortedByDescending { it.start }; put("goal", g.id, Goal.serializer(), g) }
    fun deleteGoal(id: String) { goals = goals.filter { it.id != id }; drop("goal", id) }

    // --- Food

    fun day(d: LocalDate) = diary[d.toString()] ?: Day(d.toString())
    fun saveDay(d: Day) { if (d.entries.isEmpty()) { diary = diary - d.date; drop("day", d.date) } else { diary = diary + (d.date to d); put("day", d.date, Day.serializer(), d) } }
    fun saveFood(f: Food) { foods = foods.filter { it.id != f.id } + f; put("food", f.id, Food.serializer(), f) }
    /** The recipes that have it keep it as it was. */
    fun deleteFood(id: String) { for (r in recipes) if (r.parts.any { it.food == id }) saveRecipe(r); foods = foods.filter { it.id != id }; drop("food", id) }
    fun food(id: String?): Food? = foods.firstOrNull { it.id == id }
    fun saveRecipe(r: Recipe) { val x = r.keep(::food); recipes = recipes.filter { it.id != r.id } + x; put("recipe", r.id, Recipe.serializer(), x) }
    fun deleteRecipe(id: String) { recipes = recipes.filter { it.id != id }; drop("recipe", id) }
    /** A food or a recipe seen as food, whichever has that id. */
    fun edible(id: String?): Food? = food(id) ?: recipes.firstOrNull { it.id == id }?.food(::food)
    /** Nothing done yet and the first steps not seen. */
    val fresh get() = !settings.started && live == null && history.workouts.isEmpty() && routines.isEmpty() && foods.isEmpty() && recipes.isEmpty() && diary.isEmpty() && body.isEmpty()
    fun eat(d: LocalDate, f: Food, grams: Double, meal: Meal) { saveDay(day(d).add(listOf(Foods.entry(f, grams, meal)))); recipes.firstOrNull { it.id == f.id }?.let { saveRecipe(it.copy(last = grams, used = System.currentTimeMillis(), times = it.times + 1)); return }; saveFood(f.copy(last = grams, used = System.currentTimeMillis(), times = f.times + 1)) }
    fun dropEntry(d: LocalDate, key: Int) = day(d).let { x -> saveDay(x.copy(entries = x.entries.filter { it.key != key })) }

    fun change(f: (Settings) -> Settings) {
        val old = settings
        settings = f(old)
        if (old.labelsOff != settings.labelsOff || old.ownLabels != settings.ownLabels) Languages.apply(settings)
        put("settings", "all", Settings.serializer(), settings)
        if (old.bodyweightVolume != settings.bodyweightVolume || old.bothDumbbells != settings.bothDumbbells || old.mondayFirst != settings.mondayFirst) rebuild({ it })
    }
    fun prefs(exercise: String) = settings.prefs[exercise] ?: Prefs()
    fun setPrefs(exercise: String, p: Prefs) = change { it.copy(prefs = if (p == Prefs()) it.prefs - exercise else it.prefs + (exercise to p)) }

    // --- Copies

    fun backup() = Backup("Avocado", at = System.currentTimeMillis(), workouts = history.workouts, routines = routines, folders = folders, exercises = exercises.filter { it.custom }, body = body, settings = settings, foods = foods.sortedBy { it.id }, recipes = recipes.sortedBy { it.id }, days = diary.values.sortedBy { it.date }, supplements = supplements, goals = goals)

    /** Puts a copy in the place of everything. Either all of it or nothing. Call it outside the main thread. */
    fun restore(b: Backup) {
        val set = (b.settings ?: settings).copy(backupFolder = settings.backupFolder, started = true, language = settings.language)
        writer.submit {
            val w = db.writableDatabase
            w.beginTransaction()
            try {
                w.delete("doc", null, null)
                for (x in b.workouts) db.put("workout", x.id, json.encodeToString(Workout.serializer(), x))
                for (x in b.routines) db.put("routine", x.id, json.encodeToString(Routine.serializer(), x))
                for (x in b.folders) db.put("folder", x.id, json.encodeToString(Folder.serializer(), x))
                for (x in b.exercises) db.put("exercise", x.id, json.encodeToString(Exercise.serializer(), x))
                for (x in b.body) db.put("body", x.id, json.encodeToString(Body.serializer(), x))
                for (x in b.foods) db.put("food", x.id, json.encodeToString(Food.serializer(), x))
                for (x in b.recipes) db.put("recipe", x.id, json.encodeToString(Recipe.serializer(), x))
                for (x in b.days) db.put("day", x.date, json.encodeToString(Day.serializer(), x))
                for (x in b.supplements) db.put("supplement", x.id, json.encodeToString(Supplement.serializer(), x))
                for (x in b.goals) db.put("goal", x.id, json.encodeToString(Goal.serializer(), x))
                db.put("settings", "all", json.encodeToString(Settings.serializer(), set))
                live?.let { db.put("live", "now", json.encodeToString(Workout.serializer(), it)) }
                w.setTransactionSuccessful()
            } finally { w.endTransaction() }
        }.get()
        thinker.submit {
            index(b.exercises)
            Languages.apply(set)
            val weights = b.body.sortedByDescending { it.at }
            val h = make(b.workouts, weights, set)
            Snapshot.withMutableSnapshot {
                exercises = b.exercises + library; settings = set; body = weights; history = h; made = h; routines = b.routines.sortedBy { it.order }; folders = b.folders.sortedBy { it.order }; foods = b.foods; recipes = b.recipes; diary = b.days.associateBy { it.date }; supplements = b.supplements.sortedBy { it.id }; goals = b.goals.sortedByDescending { it.start }
            }
        }.get()
    }

    /** The routine that comes now: the next one of the folder used last, or the one not done for longest. */
    fun suggested(): Routine? {
        if (routines.isEmpty()) return null
        val last = history.workouts.firstOrNull { w -> routines.any { it.id == w.routine } } ?: return routines.first()
        val r = routines.first { it.id == last.routine }
        val near = routines.filter { it.folder == r.folder }
        return near[(near.indexOf(r) + 1) % near.size]
    }
    fun lastTime(routine: String) = history.workouts.firstOrNull { it.routine == routine }?.start

    fun names(items: List<Item>) = items.joinToString(", ") { exercise(it.exercise).name }
}
