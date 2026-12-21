package com.nutrigym.ui

import com.nutrigym.training.tr

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nutrigym.Rest
import com.nutrigym.Store
import com.nutrigym.training.Exercise
import com.nutrigym.training.Gear
import com.nutrigym.training.Item
import com.nutrigym.training.Kind
import com.nutrigym.training.Plates
import com.nutrigym.training.Progression
import com.nutrigym.training.Routine
import com.nutrigym.training.Session
import com.nutrigym.training.SetType
import com.nutrigym.training.Units
import com.nutrigym.training.WorkSet
import com.nutrigym.training.Workout
import com.nutrigym.training.clock
import com.nutrigym.training.round
import com.nutrigym.training.short
import com.nutrigym.training.warmup

enum class Mode { LIVE, PAST, ROUTINE }
enum class Cell { KG, REPS, TIME, DIST }

fun cells(k: Kind): List<Cell> = when (k) {
    Kind.WEIGHT_REPS, Kind.WEIGHTED, Kind.ASSISTED -> listOf(Cell.KG, Cell.REPS)
    Kind.REPS -> listOf(Cell.REPS)
    Kind.TIME -> listOf(Cell.TIME)
    Kind.WEIGHT_TIME -> listOf(Cell.KG, Cell.TIME)
    Kind.DISTANCE_TIME -> listOf(Cell.DIST, Cell.TIME)
    Kind.WEIGHT_DISTANCE -> listOf(Cell.KG, Cell.DIST)
}
fun heading(c: Cell, k: Kind) = when (c) { Cell.KG -> (if (k == Kind.WEIGHTED) "+" else if (k == Kind.ASSISTED) "−" else "") + unit.uppercase(); Cell.REPS -> "REPS"; Cell.TIME -> tr("TIEMPO"); Cell.DIST -> if (k == Kind.WEIGHT_DISTANCE) tr("METROS") else "KM" }

/** What is written in a cell. */
fun shown(c: Cell, k: Kind, s: WorkSet): String = when (c) {
    Cell.KG -> s.kg?.let(::kg)
    Cell.REPS -> s.reps?.let { if (s.repsMax != null && s.repsMax != it) "$it-${s.repsMax}" else "$it" }
    Cell.TIME -> s.seconds?.let { clock(it.toLong()) }
    Cell.DIST -> s.meters?.let { if (k == Kind.WEIGHT_DISTANCE) short(it) else short(it / 1000) }
}.orEmpty()

/** "80 kg × 8", "5 km · 25:00"... */
fun phrase(k: Kind, s: WorkSet, withUnit: Boolean = true): String {
    val u = if (withUnit) " $unit" else ""
    return when (k) {
        Kind.WEIGHT_REPS -> "${kg(s.kg ?: 0.0)}$u × ${s.reps ?: 0}"
        Kind.REPS -> "${s.reps ?: 0}" + if (withUnit) " reps" else ""
        Kind.WEIGHTED -> if ((s.kg ?: 0.0) > 0) "+${kg(s.kg!!)}$u × ${s.reps ?: 0}" else "${s.reps ?: 0} reps"
        Kind.ASSISTED -> if ((s.kg ?: 0.0) > 0) "−${kg(s.kg!!)}$u × ${s.reps ?: 0}" else "${s.reps ?: 0} reps"
        Kind.TIME -> clock((s.seconds ?: 0).toLong())
        Kind.WEIGHT_TIME -> "${kg(s.kg ?: 0.0)}$u · ${clock((s.seconds ?: 0).toLong())}"
        Kind.DISTANCE_TIME -> listOfNotNull(s.meters?.let { "${short(it / 1000)} km" }, s.seconds?.let { clock(it.toLong()) }).joinToString(" · ")
        Kind.WEIGHT_DISTANCE -> "${kg(s.kg ?: 0.0)}$u · ${short(s.meters ?: 0.0)} m"
    }
}

/** "3 × 8-12" */
fun target(i: Item, k: Kind): String {
    val s = i.sets.filter { it.type != SetType.WARMUP }.map { it.plan ?: it }
    val f = s.firstOrNull() ?: return ""
    val each = when { k.reps -> f.reps?.let { if (f.repsMax != null && f.repsMax != it) "$it-${f.repsMax} reps" else "$it reps" }; k.time && f.seconds != null -> clock(f.seconds!!.toLong()); k.distance && f.meters != null -> if (k == Kind.WEIGHT_DISTANCE) "${short(f.meters!!)} m" else "${short(f.meters!! / 1000)} km"; else -> null }
    return if (each == null) (if (s.size == 1) tr("1 serie") else tr("{0} series", s.size)) else "${s.size} × $each"
}

/** A list of exercises being changed: the workout of now, an old one or a routine. */
@Stable
class Editor(first: Workout, val mode: Mode, val routine: Routine? = null, val fresh: Boolean = false) {
    private var own by mutableStateOf(first)
    val start = first
    var workout: Workout
        get() = if (mode == Mode.LIVE) Store.live ?: own else own
        set(w) { own = w; if (mode == Mode.LIVE) Store.keepLive(w) }
    val changed get() = own != start

    data class Focus(val set: Int, val cell: Cell)
    var focus by mutableStateOf<Focus?>(null); private set
    /** What has been typed since the cell was touched; null: nothing yet, so the first digit replaces what there was. */
    private var typed by mutableStateOf<String?>(null)
    var plates by mutableStateOf(false)
    /** The set that comes now: the list moves until it is seen. */
    var follow by mutableStateOf<Int?>(null)
    /** Moment (of the phone clock that never jumps) when the stopwatch of a timed set began; 0: stopped. */
    var watch by mutableLongStateOf(0L); private set

    fun edit(f: (List<Item>) -> List<Item>) { workout = workout.copy(items = f(workout.items)) }
    private fun find(key: Int): Pair<Int, Int>? { workout.items.forEachIndexed { i, x -> x.sets.forEachIndexed { j, s -> if (s.key == key) return i to j } }; return null }
    private fun set(key: Int, f: (WorkSet) -> WorkSet) { find(key)?.let { (i, j) -> edit { Session.replaceSet(it, i, j, f) } } }
    val current: Triple<Int, Int, Exercise>? get() = focus?.let { f -> find(f.set)?.let { (i, j) -> Triple(i, j, Store.exercise(workout.items[i].exercise)) } }

    /** Its place in the list of the screen: title (only routines), and for each exercise head, columns, sets and foot. */
    fun rowOf(key: Int): Int? {
        var at = if (mode == Mode.ROUTINE) 1 else 0
        for (x in workout.items) { val n = x.sets.indexOfFirst { it.key == key }; if (n >= 0) return at + 2 + n; at += x.sets.size + 3 }
        return null
    }

    // --- What to show in grey

    fun before(i: Item): Item? = if (mode == Mode.ROUTINE) null else Store.history.previous(i.exercise, workout.routine)
    fun advice(i: Item): Progression.Advice? {
        if (mode != Mode.LIVE || !i.progress || workout.deload) return null
        val p = i.sets.firstOrNull { it.type == SetType.NORMAL || it.type == SetType.FAILURE }?.plan ?: return null
        val low = p.reps ?: return null
        val e = Store.exercise(i.exercise)
        return Progression.advise(e, low, p.repsMax ?: low, Store.history.recent(i.exercise), workout.start, jump(e))?.let { a -> if (pounds && (a.why == Progression.Why.DELOAD || a.why == Progression.Why.BACK)) Progression.Advice(a.why, plain(a.kg), a.reps, a.text) else a }
    }
    // Every set row asks for these, and the rows of an exercise are drawn again with each key pressed: they are
    // worked out once per exercise and kept while its sets, its last time and its advice stay the same.
    private val memo = HashMap<Int, Pair<List<Any?>, Any?>>()
    private fun <T> kept(key: Int, on: List<Any?>, make: () -> T): T {
        memo[key]?.let { (k, v) -> if (k.size == on.size && k.indices.all { k[it] === on[it] }) { @Suppress("UNCHECKED_CAST") return v as T } }
        return make().also { memo[key] = on to it }
    }
    fun adviceOf(i: Item, prefs: Any?, pounds: Boolean): Progression.Advice? = kept(i.key * 2, listOf(i.sets, prefs, pounds, i.progress, Store.history, i.exercise)) { advice(i) }
    fun hintsOf(i: Item, before: Item?, advice: Progression.Advice?): List<WorkSet> = kept(i.key * 2 + 1, listOf(i.sets, before, advice)) { hints(i, before, advice) }

    fun hints(i: Item, before: Item?, advice: Progression.Advice?): List<WorkSet> {
        val k = Store.exercise(i.exercise).kind
        return Session.hints(k, i.sets, before, advice, workout.deload)
    }
    /** The set as it would be written down if it were ticked now. Null: something is missing. */
    fun planned(i: Int, j: Int): WorkSet? = Session.tick(Store.exercise(workout.items[i].exercise).kind, workout.items[i].sets[j], hint(i, j))
    private fun hint(i: Int, j: Int): WorkSet = workout.items[i].let { hints(it, before(it), advice(it))[j] }

    // --- The keypad

    fun touch(set: Int, cell: Cell) { if (watch > 0) stopWatch(); focus = Focus(set, cell); typed = null; if (cell != Cell.KG) plates = false }
    fun leave() { if (watch > 0) stopWatch(); focus = null; typed = null; plates = false }

    /** The text of the cell being written, as typed ("82," has to stay so). */
    fun typing(set: Int, cell: Cell): String? = if (focus?.set == set && focus?.cell == cell) typed else null

    fun press(k: Char) {
        val f = focus ?: return
        val t = (typed ?: "").replace('.', ',')
        val n = when {
            k == ',' -> if (f.cell != Cell.KG && f.cell != Cell.DIST || ',' in t) t else t.ifEmpty { "0" } + ","
            k == '-' -> if (f.cell != Cell.REPS || '-' in t || t.isEmpty()) t else "$t-"
            f.cell == Cell.TIME -> (t + k).trimStart('0').takeLast(6)
            (t + k).substringAfter(',', "").length > 2 || t.filter { it.isDigit() }.length >= 6 -> t
            else -> if (t == "0") "$k" else t + k
        }
        typed = n
        commit(f, n)
    }
    fun erase() {
        val f = focus ?: return
        val now = current ?: return
        val t = (typed ?: shown(f.cell, now.third.kind, workout.items[now.first].sets[now.second]).let { if (f.cell == Cell.TIME) it.filter { c -> c.isDigit() } else it }).replace('.', ',')
        typed = t.dropLast(1)
        commit(f, typed!!)
    }
    fun clear() { typed = ""; focus?.let { commit(it, "") } }

    private fun commit(f: Focus, t: String) = set(f.set) { s ->
        val x = t.trimEnd(',', '-').replace(',', '.')
        when (f.cell) {
            Cell.KG -> s.copy(kg = x.toDoubleOrNull()?.let { Units.stored(it, pounds) })
            Cell.REPS -> { val p = x.split('-').mapNotNull { it.toIntOrNull() }; s.copy(reps = p.minOrNull(), repsMax = if (p.size > 1 && p[0] != p[1]) p.max() else null) }
            Cell.TIME -> { val d = x.padStart(6, '0'); s.copy(seconds = if (x.isEmpty()) null else d.substring(0, 2).toInt() * 3600 + d.substring(2, 4).toInt() * 60 + d.substring(4).toInt()) }
            Cell.DIST -> s.copy(meters = x.toDoubleOrNull()?.let { if (current?.third?.kind == Kind.WEIGHT_DISTANCE) it else it * 1000 })
        }
    }

    /** A round number of pounds. */
    private fun plain(kg: Double) = Units.stored(round(Units.shown(kg, true), 2.5), true)

    fun jump(e: Exercise): Double = Store.prefs(e.id).step ?: if (pounds) (if (e.gear == Gear.BARBELL && e.main.upper == false) 10.0 else 5.0) * Units.LB else Progression.step(e)

    /** The + and − keys, from what is written or from what was going to be. */
    fun step(up: Int) {
        val f = focus ?: return
        val (i, j, e) = current ?: return
        val s = workout.items[i].sets[j]
        val h = hint(i, j)
        typed = null
        set(f.set) {
            when (f.cell) {
                Cell.KG -> it.copy(kg = (((s.kg ?: h.kg ?: 0.0) + up * jump(e)).coerceAtLeast(0.0)).let { x -> if (pounds) x else round(x, .01) })
                Cell.REPS -> { val r = ((s.reps ?: h.reps ?: 0) + up).coerceAtLeast(0); it.copy(reps = r, repsMax = s.repsMax?.plus(up)?.takeIf { m -> m > r }) }
                Cell.TIME -> it.copy(seconds = ((s.seconds ?: h.seconds ?: 0) + up * 5).coerceAtLeast(0))
                Cell.DIST -> it.copy(meters = ((s.meters ?: h.meters ?: 0.0) + up * (if (e.kind == Kind.WEIGHT_DISTANCE) 5 else 100)).coerceAtLeast(0.0))
            }
        }
    }

    /** True when this is the last cell of the set, and so the key ticks it. */
    val last: Boolean get() = current?.let { (_, _, e) -> cells(e.kind).last() == focus!!.cell } ?: false
    fun next(c: Context) {
        val f = focus ?: return
        val (i, j, e) = current ?: return
        val l = cells(e.kind)
        val n = l.indexOf(f.cell) + 1
        if (n < l.size) touch(f.set, l[n])
        else if (mode == Mode.ROUTINE) { val s = workout.items[i].sets.getOrNull(j + 1); if (s != null) touch(s.key, l[0]) else leave() }
        else if (workout.items[i].sets[j].done) leave() else tick(c, f.set)
    }

    /** Plates for the weight written, or the one in grey. */
    fun plateLoad(): Plates.Load? {
        val (i, j, e) = current ?: return null
        val want = workout.items[i].sets[j].kg ?: hint(i, j).kg ?: return null
        return loadFor(want, e.id)
    }

    fun startWatch() { watch = SystemClock.elapsedRealtime() }
    fun stopWatch() {
        val n = ((SystemClock.elapsedRealtime() - watch) / 1000).toInt()
        watch = 0; typed = null
        focus?.let { f -> set(f.set) { it.copy(seconds = n) } }
    }

    // --- Sets

    /** Ticks or unticks. False: something is missing, and its cell gets the cursor. */
    fun tick(c: Context, key: Int): Boolean {
        // Ticking a set is training again.
        if (mode == Mode.LIVE && workout.pausedAt > 0) workout = Session.resume(workout, System.currentTimeMillis())
        if (watch > 0) stopWatch()
        val (i, j) = find(key) ?: return false
        val item = workout.items[i]
        val e = Store.exercise(item.exercise)
        val s = item.sets[j]
        if (s.done) { edit { l -> Session.replaceSet(l, i, j) { it.copy(done = false) } }; return true }
        val full = Session.tick(e.kind, s, hint(i, j))
        if (full == null) {
            val missing = cells(e.kind).firstOrNull { shown(it, e.kind, s).isEmpty() && shown(it, e.kind, hint(i, j)).isEmpty() } ?: cells(e.kind).last()
            touch(key, missing)
            return false
        }
        val broke = Store.history.summary(workout).records.map { it.exercise to it.best }.toSet()
        workout = workout.copy(items = Session.replaceSet(workout.items, i, j) { full }, touched = if (mode == Mode.LIVE) System.currentTimeMillis() else 0, at = 0)
        if (mode == Mode.LIVE) workout = workout.copy(at = Session.next(workout.items, i, j)?.let { (x, y) -> workout.items[x].sets[y].key } ?: 0)
        leave()
        if (mode != Mode.LIVE) return true
        Store.history.summary(workout).records.filter { it.item == i && it.set == j }.maxByOrNull { if (it.exercise to it.best in broke) 0 else 1 }?.let { r ->
            Snack.show(tr("¡Récord! {0}: {1}", r.best.es, recordText(r.best, r.value)), good = true)
        }
        val n = Session.next(workout.items, i, j)
        follow = n?.let { (x, y) -> workout.items[x].sets[y].key }
        Rest.start(c, Session.rest(workout.items, i, j, Store.settings), n?.let { (x, y) -> nextText(x, y) } ?: tr("Has terminado todas las series"))
        return true
    }

    fun nextText(i: Int, j: Int): String {
        val it = workout.items[i]
        val e = Store.exercise(it.exercise)
        val h = hint(i, j)
        val s = it.sets[j]
        val full = Session.tick(e.kind, s, h)
        return tr("Sigue: {0}", e.name) + if (full != null) " · ${phrase(e.kind, full)}" else ""
    }

    /** [back] puts only that thing again, so that what was done in between stays. */
    private fun undoable(text: String, f: (List<Item>) -> List<Item>, back: (List<Item>) -> List<Item>) {
        leave(); edit(f)
        Snack.show(text, tr("Deshacer")) { if (mode != Mode.LIVE || Store.live?.start == start.start) edit(back) }
    }
    fun addSet(i: Int) = edit { l -> Session.addSet(l, i) }
    fun dropSet(key: Int) = find(key)?.let { (i, j) -> 
        val item = workout.items[i].key; val s = workout.items[i].sets[j]
        undoable(tr("Serie quitada"), { l -> Session.replace(l, i) { it.copy(sets = it.sets.filterIndexed { y, _ -> y != j }) } }) { l -> l.map { if (it.key == item) it.copy(sets = it.sets.toMutableList().apply { add(minOf(j, size), s.copy(key = Session.nextKey(l))) }) else it } }
    }
    fun setType(key: Int, t: SetType) = set(key) { it.copy(type = t) }
    fun setRpe(key: Int, x: Double?) = set(key) { it.copy(rpe = x) }
    /** Writes what was done the last time in the same set. */
    fun copyBefore(key: Int) {
        val (i, j) = find(key) ?: return
        val p = Session.previous(before(workout.items[i]), workout.items[i].sets, j) ?: return
        typed = null
        set(key) { it.copy(kg = p.kg, reps = p.reps, seconds = p.seconds, meters = p.meters) }
    }

    // --- Exercises

    fun add(list: List<Exercise>) = edit { l ->
        var out = l
        for (e in list) {
            val k = Session.nextKey(out)
            val last = if (mode == Mode.ROUTINE) null else Store.history.previous(e.id)
            val n = last?.sets?.count { it.type != SetType.WARMUP }?.coerceIn(1, 6) ?: if (mode == Mode.ROUTINE && e.kind.reps) 3 else 1
            out = out + Item(e.id, List(n) { WorkSet(key = k + 1 + it) }, rest = last?.rest, progress = mode == Mode.ROUTINE && e.kind.kg && e.kind.reps, key = k)
        }
        out
    }
    fun remove(i: Int) = workout.items.let { old ->
        val groups = old.associate { it.key to it.superset }
        undoable(tr("Ejercicio quitado"), { l -> Session.split(l, i).filterIndexed { x, _ -> x != i } }) { l -> var k = Session.nextKey(l); (l.toMutableList().apply { add(minOf(i, size), old[i].copy(key = k++, sets = old[i].sets.map { it.copy(key = k++) })) }).map { if (old[i].superset != null && groups[it.key] == old[i].superset) it.copy(superset = old[i].superset) else it } }
    }
    fun replace(i: Int, e: Exercise) { leave(); edit { all ->
        // What was already done stays with the exercise it was done with; the rest goes on with the new one.
        val done = all[i].sets.filter { it.done }
        val l = if (done.isEmpty() || mode != Mode.LIVE) all else { val k = Session.nextKey(all); Session.replace(all, i) { it.copy(key = k, sets = it.sets.filter { s -> !s.done }.ifEmpty { listOf(WorkSet(key = k + 1)) }) } }
        val same = Store.exercise(l[i].exercise).kind == e.kind
        Session.replace(l, i) { it.copy(exercise = e.id, note = "", sets = it.sets.map { s -> if (s.done) (if (same) s else s.copy(done = false, kg = s.kg.takeIf { e.kind.kg }, reps = s.reps.takeIf { e.kind.reps }, seconds = s.seconds.takeIf { e.kind.time }, meters = s.meters.takeIf { e.kind.distance })) else WorkSet(s.type, key = s.key, plan = if (same) s.plan?.copy(kg = null) else null, reps = if (same && mode == Mode.ROUTINE) s.reps else null, repsMax = if (same && mode == Mode.ROUTINE) s.repsMax else null) }) }.let { x -> if (l === all) x else { val at = all[i].superset?.let { g -> x.indexOfFirst { it.superset == g } }?.takeIf { it >= 0 } ?: i; x.take(at) + all[i].copy(sets = done, superset = null) + x.drop(at) } }
    } }
    fun join(i: Int, with: Int) = edit { l ->
        val g = Session.superset(l, i, with)
        val k = g[i].superset
        // Those that go together are next to each other.
        val at = g.indexOfFirst { it.superset == k }
        g.take(at) + g.filter { it.superset == k } + g.drop(at).filter { it.superset != k }
    }
    fun change(i: Int, f: (Item) -> Item) = edit { Session.replace(it, i, f) }

    fun warmups(i: Int): List<WorkSet> {
        val it = workout.items[i]
        val e = Store.exercise(it.exercise)
        val j = it.sets.indexOfFirst { s -> s.type != SetType.WARMUP }.takeIf { it >= 0 } ?: return emptyList()
        val w = it.sets[j].kg ?: hint(i, j).kg ?: return emptyList()
        return warmup(Units.shown(w, pounds), Store.settings.warmup, e.gear, Units.shown(barOf(e.id), pounds), if (pounds) 5.0 else null).map { it.copy(kg = Units.stored(it.kg!!, pounds)) }
    }
    /** The sets still to do become the ones of last time, as they were; what is done stays. */
    fun copyLast(i: Int, b: Item) {
        val was = workout.items.getOrNull(i) ?: return
        leave()
        edit { l -> val k = Session.nextKey(l); Session.replace(l, i) { x ->
            // What is left of last time: each set done today takes one of the same kind, and once the real work has begun
            // the warm-ups of last time are not wanted any more.
            val left = b.sets.filter { it.done }.toMutableList()
            for (s in x.sets) if (s.done) left.indexOfFirst { it.type == s.type }.let { if (it >= 0) left.removeAt(it) }
            if (x.sets.any { it.done && !it.type.light }) left.removeAll { it.type == SetType.WARMUP }
            // The sets still to do keep their key and what the routine asked for; only the numbers come from last time.
            val open = x.sets.filter { !it.done }
            x.copy(sets = x.sets.filter { it.done } + left.mapIndexed { n, s -> (open.getOrNull(n) ?: WorkSet(key = k + n)).copy(type = s.type, kg = s.kg, reps = s.reps, seconds = s.seconds, meters = s.meters, rpe = null) } + open.drop(left.size))
        } }
        Snack.show(tr("Copiado de la última vez"), tr("Deshacer")) { if (mode != Mode.LIVE || Store.live?.start == start.start) { val n = workout.items.indexOfFirst { it.key == was.key }; if (n >= 0) change(n) { was } } }
    }
    fun addWarmups(i: Int, sets: List<WorkSet>) = edit { l -> val k = Session.nextKey(l); Session.replace(l, i) { x -> x.copy(sets = sets.mapIndexed { n, s -> s.copy(key = k + n) } + x.sets.filter { it.type != SetType.WARMUP || it.done }) } }

    companion object {
        private var now: Editor? = null
        /** Always the same one for the same workout, so that nothing is lost when going to another screen and back. */
        fun live(w: Workout): Editor = now?.takeIf { it.start.start == w.start } ?: Editor(w, Mode.LIVE).also { now = it }
        fun routine(r: Routine?): Editor {
            var k = 1
            val items = r?.items?.map { i -> i.copy(key = k++, sets = i.sets.map { it.copy(key = k++) }) }.orEmpty()
            return Editor(Workout(r?.id ?: "", r?.title ?: "", 0, items = items, notes = r?.notes ?: ""), Mode.ROUTINE, r, r == null)
        }
        fun past(w: Workout, fresh: Boolean = false) = Editor(w, Mode.PAST, fresh = fresh)
    }
}

fun recordText(b: com.nutrigym.training.Best, v: Double): String = when (b) {
    com.nutrigym.training.Best.WEIGHT -> kilos(v)
    com.nutrigym.training.Best.ONE_RM, com.nutrigym.training.Best.VOLUME -> kilos(round(v, .1))
    com.nutrigym.training.Best.REPS -> "${v.toInt()}"
    com.nutrigym.training.Best.TIME -> clock(v.toLong())
    com.nutrigym.training.Best.DISTANCE -> if (v < 1000) "${short(v)} m" else "${short(v / 1000)} km"
}

/** Machines with plates start from nothing unless the user says what the sledge weighs. */
fun barOf(exercise: String) = Store.prefs(exercise).bar ?: if (Store.exercise(exercise).gear == Gear.BARBELL) Store.settings.barKg else 0.0

/** The plates of the user are in the unit in use: the sum is made in it, so that 45 lb plates are exact. */
fun loadFor(kilos: Double, exercise: String): Plates.Load {
    val s = Store.settings
    return Plates.load(round(Units.shown(kilos, s.pounds), .01), round(Units.shown(barOf(exercise), s.pounds), .5), s.plates.mapKeys { it.key.toDouble() })
}
