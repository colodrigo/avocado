package com.nutrigym.training

/** What happens during a workout, without a screen: everything takes a list of exercises and gives back another. */
object Session {
    fun nextKey(items: List<Item>) = (items.maxOfOrNull { i -> maxOf(i.key, i.sets.maxOfOrNull { it.key } ?: 0) } ?: 0) + 1

    /** From a routine: the sets start empty and remember what was planned. */
    fun start(r: Routine): List<Item> {
        var k = 1
        return r.items.map { i -> i.copy(key = k++, sets = i.sets.map { s -> WorkSet(type = s.type, key = k++, plan = s.copy(plan = null, key = 0, done = false)) }) }
    }

    /** The same workout again. */
    fun repeat(w: Workout): List<Item> = start(Routine("", w.title, w.items.map { i -> i.copy(note = "", sets = i.sets.map { it.copy(done = false, rpe = null) }) }))

    /** The set of the last time that goes with this one: warm-ups with warm-ups and hard sets with hard sets. */
    fun previous(last: Item?, sets: List<WorkSet>, index: Int): WorkSet? {
        val warm = sets[index].type == SetType.WARMUP
        val n = sets.take(index).count { (it.type == SetType.WARMUP) == warm }
        return last?.sets?.filter { it.done && (it.type == SetType.WARMUP) == warm }?.getOrNull(n)
    }

    /** What is shown in grey and written down when the set is ticked without typing anything. */
    fun hint(kind: Kind, s: WorkSet, before: WorkSet?, advice: Progression.Advice?, above: WorkSet? = null, easy: Boolean = false): WorkSet {
        val p = s.plan
        val hard = s.type == SetType.NORMAL || s.type == SetType.FAILURE
        val a = advice?.takeIf { hard }
        return WorkSet(
            kg = if (kind.kg) a?.kg ?: p?.kg ?: before?.kg?.let { if (easy) light(it) else it } ?: above?.kg else null,
            // With the same weight, never fewer than the last time in the same set.
            reps = if (kind.reps) a?.let { x -> if (before?.kg == x.kg) maxOf(x.reps, before.reps ?: 0) else x.reps } ?: p?.reps?.takeIf { p.repsMax == null } ?: before?.reps ?: p?.reps ?: above?.reps else null,
            seconds = if (kind.time) p?.seconds ?: before?.seconds ?: above?.seconds else null,
            meters = if (kind.distance) p?.meters ?: before?.meters ?: above?.meters else null,
        )
    }

    /**
     * The hints of all the sets of an exercise. When the user does a set with another weight, the ones after it that were
     * going to have the same weight follow it.
     */
    fun hints(kind: Kind, sets: List<WorkSet>, last: Item?, advice: Progression.Advice?, easy: Boolean = false): List<WorkSet> {
        var base: Double? = null
        var moved: Double? = null
        return sets.mapIndexed { j, s ->
            val warm = s.type == SetType.WARMUP
            val h = hint(kind, s, previous(last, sets, j), advice, sets.getOrNull(j - 1)?.takeIf { it.type != SetType.WARMUP || warm }, easy)
            if (warm || s.type == SetType.DROP) return@mapIndexed h
            val out = if (moved != null && h.kg == base) h.copy(kg = moved) else h
            if (s.kg != null && h.kg != null) { base = h.kg; moved = s.kg.takeIf { it != h.kg } }
            out
        }
    }

    /** Null when something needed is still missing. */
    fun tick(kind: Kind, s: WorkSet, hint: WorkSet): WorkSet? {
        val r = s.copy(kg = s.kg ?: hint.kg, reps = s.reps ?: hint.reps, seconds = s.seconds ?: hint.seconds, meters = s.meters ?: hint.meters, done = true)
        val ok = when (kind) {
            Kind.WEIGHT_REPS -> r.kg != null && (r.reps ?: 0) > 0
            Kind.REPS, Kind.WEIGHTED, Kind.ASSISTED -> (r.reps ?: 0) > 0
            Kind.TIME, Kind.WEIGHT_TIME -> (r.seconds ?: 0) > 0
            Kind.DISTANCE_TIME -> (r.seconds ?: 0) > 0 || (r.meters ?: 0.0) > 0
            Kind.WEIGHT_DISTANCE -> (r.meters ?: 0.0) > 0
        }
        return r.takeIf { ok }
    }

    private fun group(items: List<Item>, i: Int): List<Int> = items[i].superset?.let { g -> items.indices.filter { items[it].superset == g } } ?: listOf(i)

    /** The round of a superset a set belongs to: warm-ups and drops do not count. */
    private fun round(i: Item, j: Int) = i.sets.take(j + 1).count { it.type != SetType.WARMUP && it.type != SetType.DROP } - 1
    private fun inRound(i: Item, r: Int) = i.sets.indices.firstOrNull { i.sets[it].type != SetType.WARMUP && i.sets[it].type != SetType.DROP && round(i, it) == r }
    private fun warm(i: Item, j: Int) = i.sets[j].type == SetType.WARMUP
    /** The first set still to do. Warm-ups that were passed over are not asked for again. */
    private fun open(i: Item): Int? { val started = i.sets.any { it.done && it.type != SetType.WARMUP }; return i.sets.indices.firstOrNull { !i.sets[it].done && !(started && warm(i, it)) } }
    private fun dropAfter(i: Item, j: Int) = i.sets.getOrNull(j + 1)?.let { it.type == SetType.DROP && !it.done } == true

    /** The set to do after (i, j): in a superset, the same round of the next exercise. Null at the end. */
    fun next(items: List<Item>, i: Int, j: Int): Pair<Int, Int>? {
        val g = group(items, i)
        if (dropAfter(items[i], j)) return i to j + 1
        if (g.size > 1) {
            if (warm(items[i], j)) for (x in listOf(i) + g) items[x].sets.indexOfFirst { !it.done && it.type == SetType.WARMUP }.takeIf { it >= 0 && items[x].sets.none { s -> s.done && s.type != SetType.WARMUP } }?.let { return x to it }
            val now = if (warm(items[i], j)) -1 else round(items[i], j)
            for (r in maxOf(now, 0)..g.maxOf { items[it].sets.size }) for (x in if (r == now) g.filter { it > i } + g.filter { it < i } else g) {
                val k = inRound(items[x], r) ?: continue
                if (!items[x].sets[k].done) return x to k
            }
            for (x in g) open(items[x])?.let { return x to it }
        } else {
            for (y in j + 1 until items[i].sets.size) if (!items[i].sets[y].done) return i to y
        }
        for (x in (i + 1 until items.size) + (0 until i)) if (x !in g) open(items[x])?.let { return x to it }
        return null
    }

    /** All the sets in the order they are done: round by round in the supersets. */
    fun order(items: List<Item>): List<Pair<Int, Int>> {
        var l = items.map { i -> i.copy(sets = i.sets.map { it.copy(done = false) }) }
        val out = ArrayList<Pair<Int, Int>>()
        var at: Pair<Int, Int>? = l.indexOfFirst { it.sets.isNotEmpty() }.takeIf { it >= 0 }?.let { it to 0 }
        while (at != null) { val (i, j) = at; out += at; l = replaceSet(l, i, j) { it.copy(done = true) }; at = next(l, i, j) }
        return out
    }

    /** The set that comes now: the one chosen, or the first still to do after the last one ticked. Null with everything done. */
    fun cursor(w: Workout): Pair<Int, Int>? {
        val o = order(w.items)
        fun done(p: Pair<Int, Int>) = w.items[p.first].sets[p.second].done
        return o.firstOrNull { (i, j) -> w.at != 0 && w.items[i].sets[j].key == w.at } ?: o.drop(o.indexOfLast(::done) + 1).firstOrNull() ?: o.firstOrNull { !done(it) }
    }

    /** One set forwards or backwards. */
    fun stepSet(w: Workout, by: Int): Pair<Int, Int>? { val o = order(w.items); if (o.isEmpty()) return null; val n = cursor(w)?.let(o::indexOf) ?: o.size; return o[(n + by).coerceIn(0, o.lastIndex)] }
    /** The next exercise or the one before, at its first set still to do. */
    fun stepItem(w: Workout, by: Int): Pair<Int, Int>? {
        val full = w.items.indices.filter { w.items[it].sets.isNotEmpty() }
        val i = cursor(w)?.first ?: return full.lastOrNull()?.let { it to 0 }
        val to = full.getOrNull(full.indexOf(i) + by) ?: return cursor(w)
        return to to (open(w.items[to]) ?: 0)
    }

    /** Seconds to rest after ticking (i, j). */
    fun rest(items: List<Item>, i: Int, j: Int, set: Settings): Int {
        val g = group(items, i)
        val normal = g.maxOf { items[it].rest ?: set.rest }
        if (dropAfter(items[i], j)) return if (normal == 0) 0 else set.dropRest
        if (warm(items[i], j)) return minOf(set.warmupRest, normal)
        // Within a superset there is no rest until the round is over.
        val r = round(items[i], j)
        if (g.any { x -> x != i && inRound(items[x], r)?.let { !items[x].sets[it].done } == true }) return 0
        return normal
    }
    fun replace(items: List<Item>, i: Int, change: (Item) -> Item) = items.mapIndexed { x, it -> if (x == i) change(it) else it }
    fun replaceSet(items: List<Item>, i: Int, j: Int, change: (WorkSet) -> WorkSet) = replace(items, i) { it.copy(sets = it.sets.mapIndexed { y, s -> if (y == j) change(s) else s }) }

    fun move(items: List<Item>, from: Int, to: Int): List<Item> = items.toMutableList().also { it.add(to.coerceIn(0, it.size - 1), it.removeAt(from)) }

    /** A new set like the last one. */
    fun addSet(items: List<Item>, i: Int): List<Item> {
        val k = nextKey(items)
        return replace(items, i) { it.copy(sets = it.sets + WorkSet(type = it.sets.lastOrNull()?.type?.takeIf { t -> t == SetType.DROP } ?: SetType.NORMAL, key = k, plan = it.sets.lastOrNull()?.plan)) }
    }

    /** Joins an exercise with the next one, or takes it out if it was already joined. */
    fun superset(items: List<Item>, i: Int, with: Int): List<Item> {
        val g = items[i].superset ?: items[with].superset ?: ((items.mapNotNull { it.superset }.maxOrNull() ?: 0) + 1)
        return items.mapIndexed { x, it -> if (x == i || x == with) it.copy(superset = g) else it }
    }
    fun split(items: List<Item>, i: Int): List<Item> {
        val g = items[i].superset ?: return items
        val rest = items.mapIndexed { x, it -> if (x == i) it.copy(superset = null) else it }
        return if (rest.count { it.superset == g } < 2) rest.map { if (it.superset == g) it.copy(superset = null) else it } else rest
    }

    /** What is kept at the end: only what was done. */
    /** Paused or going on again. Twice the same does nothing. */
    fun pause(w: Workout, now: Long): Workout = if (w.pausedAt > 0) w else w.copy(pausedAt = now)
    fun resume(w: Workout, now: Long): Workout = if (w.pausedAt == 0L) w else w.copy(paused = w.paused + (now - w.pausedAt).coerceAtLeast(0), pausedAt = 0)

    fun finished(w: Workout, end: Long): Workout = w.copy(end = end, at = 0, paused = if (w.pausedAt > 0) w.paused + (end - w.pausedAt).coerceAtLeast(0) else w.paused, pausedAt = 0, items = w.items.mapNotNull { i ->
        i.sets.filter { it.done }.map { it.copy(plan = null) }.takeIf { it.isNotEmpty() }?.let { i.copy(sets = it) }
    })

    /** Other exercises, or another number of sets. Different weights do not count. */
    fun changed(r: Routine, w: Workout): Boolean {
        fun shape(l: List<Item>) = l.map { i -> i.exercise to i.sets.count { it.type != SetType.WARMUP } }
        return shape(r.items) != shape(w.items)
    }

    /**
     * The routine after the workout [w], which still has the sets that were not done. Without [shape], only the weights of
     * what was done; with it, its exercises and sets too. Warm-ups stay as the routine had them.
     */
    fun learn(r: Routine, w: Workout, shape: Boolean): Routine {
        fun hard(l: List<WorkSet>) = l.filter { it.type != SetType.WARMUP }
        val rest = w.items.toMutableList()
        fun take(id: String) = rest.firstOrNull { it.exercise == id }?.also { rest.remove(it) }
        if (!shape) return r.copy(items = r.items.map { i ->
            val done = hard(take(i.exercise)?.sets ?: return@map i)
            var n = 0
            i.copy(sets = i.sets.map { s -> if (s.type == SetType.WARMUP) s else done.getOrNull(n++).let { d -> if (s.kg == null || d?.done != true || d.kg == null) s else s.copy(kg = d.kg) } })
        })
        val old = r.items.toMutableList()
        return r.copy(items = w.items.map { i ->
            val o = old.firstOrNull { it.exercise == i.exercise }?.also { old.remove(it) }
            val before = hard(o?.sets.orEmpty())
            val sets = hard(i.sets).mapIndexed { y, s ->
                val b = before.getOrNull(y)
                if (b != null) b.copy(type = s.type, kg = if (b.kg != null && s.done) s.kg else b.kg, plan = null, key = s.key)
                else WorkSet(s.type, reps = s.plan?.reps ?: s.reps, repsMax = s.plan?.repsMax, seconds = s.plan?.seconds ?: s.seconds, meters = s.plan?.meters ?: s.meters, key = s.key)
            }
            i.copy(note = o?.note ?: "", progress = o?.progress ?: i.progress, sets = o?.sets.orEmpty().filter { it.type == SetType.WARMUP } + sets)
        })
    }

    /** 15 % less. */
    fun light(kg: Double) = round(kg * .85, if (kg < 20) 1.0 else 2.5)
    /** An easy week: half the sets and 15 % less weight. */
    fun lighter(items: List<Item>): List<Item> = items.map { i ->
        val hard = i.sets.filter { it.type != SetType.WARMUP }
        i.copy(progress = false, sets = i.sets.filter { it.type == SetType.WARMUP } + hard.take((hard.size + 1) / 2).map { s -> s.copy(plan = s.plan?.copy(kg = s.plan.kg?.let(::light))) })
    }
}
