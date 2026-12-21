package com.nutrigym.training

import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrainingTest {
    private val all = Library.exercises(File("../app/src/main/assets/exercises.txt").readText())
    private val programs = Library.programs(File("../app/src/main/assets/programs.txt").readText())
    private val byId = all.associateBy { it.id }
    private fun set(kg: Double?, reps: Int?, type: SetType = SetType.NORMAL) = WorkSet(type, kg, reps, done = true)
    private fun at(d: Int, h: Int = 18) = LocalDateTime.of(2026, 1, 5, h, 0).plusDays(d.toLong()).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun workout(d: Int, vararg i: Item, routine: String? = null, deload: Boolean = false) = Workout("w$d", "Día $d", at(d), at(d) + 3_600_000, i.toList(), routine = routine, deload = deload)
    private fun history(vararg w: Workout) = History(w.toList(), { byId.getValue(it) }, zone = ZoneOffset.UTC)

    @Test fun libraryIsSound() {
        assertEquals(all.size, byId.size, "repeated ids")
        assertEquals(all.size, all.map { it.name }.toSet().size, "repeated names")
        assertTrue(all.size > 200)
        for (e in all) { assertTrue(e.steps.size == 3, e.id); assertFalse(e.main in e.also, e.id); assertTrue(e.tier in 1..3) }
        for (m in Muscle.BODY) assertTrue(all.any { it.main == m }, "nothing for $m")
        for (id in Library.ALIAS.keys) assertTrue(id in byId, id)
    }

    @Test fun programsUseKnownExercises() {
        assertTrue(programs.size >= 18)
        for (p in programs) for (r in p.routines) {
            assertTrue(r.items.isNotEmpty(), p.id)
            for (i in r.items) {
                val e = assertNotNull(byId[i.exercise], "${p.id}: ${i.exercise}")
                for (s in i.sets) assertTrue(if (e.kind.reps) s.reps != null else if (e.kind == Kind.TIME) s.seconds != null else s.meters != null, "${p.id}: ${i.exercise}")
            }
        }
    }

    @Test fun oneRmMatchesKnownValues() {
        assertEquals(104.94, OneRm.of(85.0, 8)!!, .005)
        assertEquals(295.77, OneRm.of(210.0, 12)!!, .005)
        assertEquals(100.0, OneRm.of(100.0, 1)!!)
        assertNull(OneRm.of(50.0, 20)); assertNull(OneRm.of(null, 5)); assertNull(OneRm.of(50.0, 0))
        for (r in 2..40) assertTrue(OneRm.share(r) <= OneRm.share(r - 1))
    }

    @Test fun plates() {
        val kg = PLATES_KG.mapKeys { it.key.toDouble() }
        assertEquals(listOf(25.0, 15.0), Plates.load(100.0, 20.0, kg).side)
        assertEquals(listOf(20.0, 1.25), Plates.load(62.5, 20.0, kg).side)
        assertEquals(emptyList(), Plates.load(20.0, 20.0, kg).side)
        assertEquals(1.0, Plates.load(21.0, 20.0, kg).missing)
        // The biggest plate first would not work here.
        assertEquals(listOf(15.0, 15.0), Plates.load(80.0, 20.0, mapOf(25.0 to 1, 15.0 to 2)).side)
        val odd = Plates.load(63.0, 20.0, kg)
        assertEquals(62.5, odd.total); assertEquals(.5, odd.missing)
        assertEquals(listOf(20.0, 20.0, 20.0), Plates.load(500.0, 20.0, mapOf(20.0 to 3)).side)
    }

    @Test fun warmups() {
        val steps = Settings().warmup
        assertEquals(listOf(20.0 to 10, 50.0 to 6, 70.0 to 4, 85.0 to 2), warmup(100.0, steps, Gear.BARBELL, 20.0).map { it.kg to it.reps })
        assertEquals(emptyList(), warmup(20.0, steps, Gear.BARBELL, 20.0))
        assertEquals(listOf(10.0, 14.0, 17.0), warmup(20.0, steps, Gear.DUMBBELL, 20.0).map { it.kg })
        val light = warmup(30.0, steps, Gear.BARBELL, 20.0).map { it.kg!! }
        assertEquals(light.distinct(), light)
    }

    @Test fun progression() {
        val e = byId.getValue("bench")
        val now = at(7)
        fun ask(vararg days: List<WorkSet>, ex: Exercise = e, t: Long = now) = Progression.advise(ex, 8, 12, days.mapIndexed { n, s -> at(-n * 7) to s }, t)
        assertEquals(Progression.Why.MORE_WEIGHT to 62.5, ask(List(3) { set(60.0, 12) })!!.let { it.why to it.kg })
        ask(listOf(set(60.0, 12), set(60.0, 10)))!!.let { assertEquals(Progression.Why.MORE_REPS, it.why); assertEquals(11, it.reps) }
        assertEquals(Progression.Why.REPEAT, ask(listOf(set(60.0, 7)))!!.why)
        ask(listOf(set(60.0, 7)), listOf(set(60.0, 6)))!!.let { assertEquals(Progression.Why.DELOAD, it.why); assertEquals(55.0, it.kg) }
        assertEquals(Progression.Why.BACK, ask(listOf(set(60.0, 12)), t = at(40))!!.why)
        assertNull(ask()); assertNull(ask(listOf(set(40.0, 5, SetType.WARMUP))))
        // 10 kg dumbbells: 20 % more is a lot, so 12 repetitions are not enough.
        val db = byId.getValue("curl-db")
        assertEquals(Progression.Why.MORE_REPS, ask(listOf(set(10.0, 12)), ex = db)!!.why)
        assertEquals(12.0, ask(listOf(set(10.0, 14)), ex = db)!!.kg)
        assertEquals(17.5, ask(listOf(set(20.0, 12)), ex = byId.getValue("pullup-assisted"))!!.kg)
    }

    private fun todo(vararg t: SetType, key: Int = 0) = t.mapIndexed { n, x -> WorkSet(x, key = key + n) }
    private fun List<Item>.did(i: Int, j: Int) = Session.replaceSet(this, i, j) { it.copy(done = true) }

    /** The whole order of a superset whose first exercise has warm-ups, a drop set and one more round. */
    @Test fun supersetInTurns() {
        val n = SetType.NORMAL; val c = SetType.WARMUP; val d = SetType.DROP
        var l = listOf(Item("bench", todo(c, c, n, n, n), superset = 1, rest = 90), Item("squat", todo(n)), Item("curl-db", todo(n, n, d), superset = 1, rest = 60))
        val order = ArrayList<Pair<Int, Int>>(); val rests = ArrayList<Int>()
        var at: Pair<Int, Int>? = 0 to 0
        while (at != null) { order += at; val (i, j) = at; l = l.did(i, j); rests += Session.rest(l, i, j, Settings()); at = Session.next(l, i, j) }
        assertEquals(listOf(0 to 0, 0 to 1, 0 to 2, 2 to 0, 0 to 3, 2 to 1, 2 to 2, 0 to 4, 1 to 0), order)
        assertEquals(listOf(60, 60, 0, 90, 0, 0, 90, 90, 120), rests)
        // Warm-ups passed over are not asked for at the end.
        val skipped = listOf(Item("bench", todo(c, n)), Item("squat", todo(n))).did(0, 1).did(1, 0)
        assertNull(Session.next(skipped, 1, 0))
    }

    @Test fun supersetFromTheSecond() {
        val n = SetType.NORMAL
        val l = listOf(Item("bench", todo(n, n), superset = 1), Item("row", todo(n, n), superset = 1)).did(1, 0)
        assertEquals(0 to 0, Session.next(l, 1, 0)); assertEquals(0, Session.rest(l, 1, 0, Settings()))
        val two = l.did(0, 0)
        assertEquals(0 to 1, Session.next(two, 0, 0)); assertEquals(120, Session.rest(two, 0, 0, Settings()))
    }
    @Test fun weightsFollowTheHand() {
        val last = Item("bench", listOf(set(60.0, 10), set(60.0, 9), set(60.0, 7), set(50.0, 12)))
        val s = listOf(WorkSet(kg = 65.0, reps = 8, done = true), WorkSet(), WorkSet(), WorkSet())
        assertEquals(listOf(65.0, 65.0, 50.0), Session.hints(Kind.WEIGHT_REPS, s, last, null).drop(1).map { it.kg })
        // Another change in the middle goes on from there.
        assertEquals(62.5, Session.hints(Kind.WEIGHT_REPS, listOf(s[0], WorkSet(kg = 62.5), WorkSet(), WorkSet()), last, null)[2].kg)
        // The advice does not ask for less than the last time.
        val a = Progression.Advice(Progression.Why.REPEAT, 60.0, 8, "")
        assertEquals(listOf(10, 9, 8, 8), Session.hints(Kind.WEIGHT_REPS, List(4) { WorkSet() }, last, a).map { it.reps })
        assertEquals(50.0, Session.hints(Kind.WEIGHT_REPS, listOf(WorkSet()), last, null, easy = true)[0].kg)
    }

    @Test fun routineLearns() {
        val plan = WorkSet(reps = 8, repsMax = 12, kg = 60.0)
        val r = Routine("r", "R", listOf(Item("bench", listOf(WorkSet(SetType.WARMUP, 20.0, 10), plan, plan), "pies atrás"), Item("squat", listOf(plan))))
        var l = Session.start(r)
        l = Session.replace(l, 0) { i -> i.copy(sets = listOf(set(30.0, 5, SetType.WARMUP)) + i.sets.map { it.copy(kg = 65.0, reps = 9, done = true) }) }
        val w = Workout("w", "R", 0, items = l)
        assertFalse(Session.changed(r, w), "stopping early is not another routine")
        assertEquals(listOf(20.0, 65.0, 65.0), Session.learn(r, w, false).items[0].sets.map { it.kg })
        val more = w.copy(items = Session.addSet(l, 0))
        assertTrue(Session.changed(r, more))
        Session.learn(r, more, true).let { x ->
            assertEquals(2, x.items.size); assertEquals("pies atrás", x.items[0].note)
            assertEquals(listOf(SetType.WARMUP, SetType.NORMAL, SetType.NORMAL, SetType.NORMAL), x.items[0].sets.map { it.type })
            assertTrue(x.items[0].sets.drop(1).all { it.reps == 8 && it.repsMax == 12 && !it.done })
        }
    }

    @Test fun wrongNumbersAreHarmless() {
        val kg = PLATES_KG.mapKeys { it.key.toDouble() }
        assertEquals(20 + 2 * (25 * 4 + 20 * 4 + 15 * 2 + 10 * 2 + 5 * 2 + 5 + 2.5), Plates.load(999999.0, 20.0, kg).total)
        assertEquals(listOf(45.0, 35.0, 5.0, 2.5), Plates.load(220.46, 45.0, PLATES_LB.mapKeys { it.key.toDouble() }).side)
        assertEquals(emptyList(), Plates.load(100.0, 20.0, emptyMap()).side)
        assertEquals(listOf(.125), Plates.load(20.25, 20.0, mapOf(.125 to 1)).side)
        assertEquals("", json.decodeFromString(Backup.serializer(), "{}").app)
    }

    @Test fun ownTableComesBackTheSame() {
        val h = listOf(Workout("a", "Uno", at(0) + 345, at(0) + 3_600_000, listOf(Item("bench", listOf(set(60.0, 8)), superset = 1), Item("squat", listOf(set(80.0, 5)), superset = 1))))
        val text = Csv.write(h, { byId.getValue(it) }, ZoneOffset.UTC)
        assertEquals(0, Csv.read(text, all, setOf(h[0].start), ZoneOffset.UTC)!!.workouts.size)
        assertEquals(listOf<Int?>(1, 1), Csv.read(text, all, zone = ZoneOffset.UTC)!!.workouts[0].items.map { it.superset })
        val two = Csv.read("Date,Workout Name,Exercise,Weight,Reps,Distance,Distance Unit\n2026-01-05,A,${byId.getValue("bench").name},60,8,,\n2026-01-05,B,Correr raro,,,2,Miles", all, zone = ZoneOffset.UTC)!!.workouts
        assertEquals(2, two.map { it.id }.toSet().size)
        assertEquals(3218.688, two[1].items[0].sets[0].meters!!, .01)
    }

    @Test fun records() {
        val h = history(
            workout(0, Item("bench", listOf(set(40.0, 10, SetType.WARMUP), set(80.0, 5)))),
            workout(3, Item("bench", listOf(set(80.0, 6), set(82.5, 5), set(60.0, 5)))),
            workout(6, Item("bench", listOf(set(80.0, 5)))),
        )
        assertEquals(emptyList(), h.summary("w0")!!.records)
        val r = h.summary("w3")!!.records
        assertEquals(setOf(Best.WEIGHT, Best.ONE_RM, Best.VOLUME), r.map { it.best }.toSet())
        assertEquals(1, r.first { it.best == Best.WEIGHT }.set)
        assertEquals(0, r.first { it.best == Best.VOLUME }.set)
        assertEquals(emptyList(), h.summary("w6")!!.records)
        assertEquals(400.0, h.summary("w0")!!.volume)
        assertEquals(1, h.summary("w0")!!.sets)
        assertEquals(82.5, h.marks("bench").best[Best.WEIGHT])
        assertEquals(3, h.number("w6"))
        assertEquals(listOf(5 to 82.5, 6 to 80.0), h.repMaxes("bench").map { it.first to it.second })
    }

    @Test fun previousLooksAtTheRoutineAndSkipsEasyWeeks() {
        val h = history(
            workout(0, Item("bench", listOf(set(100.0, 5))), routine = "a"), workout(3, Item("bench", listOf(set(70.0, 10))), routine = "b"),
            workout(5, Item("bench", listOf(set(50.0, 10))), routine = "a", deload = true),
        )
        assertEquals(100.0, h.previous("bench", "a")!!.sets[0].kg)
        assertEquals(70.0, h.previous("bench", "b")!!.sets[0].kg)
        assertEquals(70.0, h.previous("bench")!!.sets[0].kg)
        assertNull(h.previous("squat"))
        // One more warm-up today must not shift the hard sets.
        val last = Item("bench", listOf(set(40.0, 8, SetType.WARMUP), set(80.0, 5), set(85.0, 4)))
        val today = listOf(WorkSet(SetType.WARMUP), WorkSet(SetType.WARMUP), WorkSet(), WorkSet(), WorkSet())
        assertEquals(listOf(40.0, null, 80.0, 85.0, null), today.indices.map { Session.previous(last, today, it)?.kg })
    }

    @Test fun streaksAndWeeks() {
        val s = Item("squat", listOf(set(100.0, 5), set(100.0, 5)))
        val h = history(workout(0, s), workout(2, s), workout(7, s), workout(15, s), workout(16, s))
        val monday = LocalDate.of(2026, 1, 5)
        assertEquals(3, h.streak(monday.plusDays(16)))
        assertEquals(3, h.streak(monday.plusDays(22)), "a week without training yet does not break it")
        assertEquals(0, h.streak(monday.plusDays(40)))
        assertEquals(1, h.streak(monday.plusDays(16), 2))
        assertEquals(3, h.bestStreak())
        assertEquals(listOf(2, 1, 2), h.byWeek(monday.plusDays(16), 3) { it.size }.map { it.second })
        assertEquals(2.0, h.muscles(h.on(monday))[Muscle.QUADS]); assertEquals(1.0, h.muscles(h.on(monday))[Muscle.GLUTES])
        val f = h.freshness(at(16, 20))
        assertTrue(f.getValue(Muscle.QUADS) < f.getValue(Muscle.GLUTES)); assertEquals(1.0, f.getValue(Muscle.CHEST))
    }

    @Test fun supersetsAndRest() {
        fun item(e: String, n: Int, g: Int? = null, rest: Int? = 90) = Item(e, List(n) { WorkSet(key = it) }, superset = g, rest = rest)
        var l = listOf(item("curl-ez", 2, 1), item("pushdown", 2, 1, 60), item("plank", 1))
        fun tick(i: Int, j: Int) { l = Session.replaceSet(l, i, j) { it.copy(done = true) } }
        val set = Settings()
        tick(0, 0); assertEquals(0, Session.rest(l, 0, 0, set)); assertEquals(1 to 0, Session.next(l, 0, 0))
        tick(1, 0); assertEquals(90, Session.rest(l, 1, 0, set)); assertEquals(0 to 1, Session.next(l, 1, 0))
        tick(0, 1); tick(1, 1); assertEquals(2 to 0, Session.next(l, 1, 1))
        tick(2, 0); assertNull(Session.next(l, 2, 0))
        val w = listOf(Item("bench", listOf(WorkSet(SetType.WARMUP), WorkSet(), WorkSet(SetType.DROP))))
        assertEquals(60, Session.rest(w, 0, 0, set)); assertEquals(0, Session.rest(w, 0, 1, set)); assertEquals(120, Session.rest(w, 0, 2, set))
        assertNull(Session.split(l, 0)[1].superset)
    }

    @Test fun tickingWritesTheHint() {
        val routine = Routine("r", "R", listOf(Item("bench", List(2) { WorkSet(reps = 8, repsMax = 12) }, progress = true), Item("pullup", listOf(WorkSet(reps = 5)))))
        val l = Session.start(routine)
        assertEquals(l.flatMap { i -> i.sets.map { it.key } + i.key }.size, l.flatMap { i -> i.sets.map { it.key } + i.key }.toSet().size)
        assertNull(Session.tick(Kind.WEIGHT_REPS, l[0].sets[0], Session.hint(Kind.WEIGHT_REPS, l[0].sets[0], null, null)), "no weight known")
        val h = Session.hint(Kind.WEIGHT_REPS, l[0].sets[0], set(60.0, 10), null)
        assertEquals(60.0 to 10, h.kg to h.reps)
        val done = Session.tick(Kind.WEIGHT_REPS, l[0].sets[0].copy(kg = 65.0), h)!!
        assertEquals(65.0 to 10, done.kg to done.reps)
        assertNotNull(Session.tick(Kind.WEIGHTED, l[1].sets[0], Session.hint(Kind.WEIGHTED, l[1].sets[0], null, null)))
        val w = Session.finished(Workout("w", "R", 0, items = Session.replaceSet(l, 0, 0) { done }), 5)
        assertEquals(1, w.items.size); assertNull(w.items[0].sets[0].plan)
        assertTrue(Session.changed(routine, w))
        assertEquals(12, Session.learn(routine, w, true).items[0].sets[0].repsMax)
        assertEquals(routine, Session.learn(routine, w, false))
    }

    @Test fun planner() {
        for (goal in Planner.Goal.entries) for (level in Planner.Level.entries) for (days in 1..6) for (gear in listOf(Gear.entries.toSet(), setOf(Gear.DUMBBELL), setOf(Gear.NONE))) {
            val plan = Planner.make(Planner.Ask(goal, level, days, 60, gear, setOf(Muscle.GLUTES)), all)
            assertEquals(days, plan.size)
            for (r in plan) {
                assertTrue(r.items.size in 3..10, "$goal $level $days $gear ${r.title}: ${r.items.size}")
                assertEquals(r.items.size, r.items.map { it.exercise }.toSet().size)
                assertTrue(estimate(r.items, 120) <= 75, "$goal $level $days ${r.title} ${estimate(r.items, 120)} min")
                assertTrue(r.items.all { byId.getValue(it.exercise).gear in gear + Gear.NONE })
            }
        }
        val gym = Planner.make(Planner.Ask(Planner.Goal.STRENGTH, Planner.Level.MID, 4, 75, Gear.entries.toSet()), all)
        println(gym.joinToString("\n") { r -> r.title + ": " + r.items.joinToString { byId.getValue(it.exercise).name + " ${it.sets.size}x${it.sets[0].reps}" } })
    }

    /** Every split, with every number of days: no empty days, no impossible weeks. */
    @Test fun splits() {
        for (split in Planner.Split.entries) for (days in 1..6) for (level in Planner.Level.entries) for (minutes in listOf(30, 60, 90)) {
            val ask = Planner.Ask(Planner.Goal.MUSCLE, level, days, minutes, Gear.entries.toSet(), split = split, cardio = true)
            val plan = Planner.make(ask, all); val name = "$split $days $level $minutes"
            assertEquals(days, plan.size, name); assertEquals(days, plan.map { it.title }.toSet().size, name)
            for (r in plan) { assertTrue(r.items.size in 3..9, "$name ${r.title} ${r.items.size}"); assertTrue(estimate(r.items.filter { byId.getValue(it.exercise).pattern != Pattern.CARDIO }, 120) <= maxOf(minutes, 32), "$name ${r.title} ${estimate(r.items, 120)}") }
            val week = Planner.count(plan, byId)
            assertTrue(week.values.all { it.first <= 34 }, "$name ${week.mapValues { it.value.first }}")
            if (split == Planner.Split.AUTO && days >= 2 && minutes >= 60) for (m in listOf(Muscle.CHEST, Muscle.LATS, Muscle.QUADS, Muscle.HAMS)) assertTrue(week.getValue(m).second >= 2, "$name $m ${week[m]}")
            assertTrue(Planner.why(ask, plan, byId).size >= 3)
        }
        for (d in 2..6) { val a = Planner.Ask(Planner.Goal.MUSCLE, Planner.Level.MID, d, 60, Gear.entries.toSet()); println("$d: " + Planner.count(Planner.make(a, all), byId).entries.joinToString { (m, v) -> "${m.es} ${v.first}/${v.second}" }) }
    }

    @Test fun eating() {
        val p = Profile(Sex.MAN, 1996, 180.0, Life.SIT, Planner.Goal.MUSCLE, days = 4, minutes = 60)
        assertEquals(1780.0, Energy.resting(Sex.MAN, 80.0, 180.0, 30), .1); assertEquals(1320.25, Energy.resting(Sex.WOMAN, 60.0, 165.0, 30), .1)
        val gain = Energy.diet(p, 80.0, 2026)!!; val lose = Energy.diet(p.copy(goal = Planner.Goal.LOSE), 80.0, 2026)!!; val both = Energy.diet(p.copy(goal = Planner.Goal.RECOMP), 80.0, 2026)!!
        println("gana ${gain.spent} ${gain.diet} ${gain.weekly}; pierde ${lose.diet} ${lose.weekly}; las dos ${both.diet} ${both.weekly}")
        assertTrue(gain.diet.kcal > gain.spent && lose.diet.kcal < both.diet.kcal && both.diet.kcal < both.spent)
        assertTrue(-lose.weekly / 80 in 0.004..0.01, "${lose.weekly}"); assertEquals(160, lose.diet.protein)
        for (x in listOf(gain, lose, both)) assertEquals(x.diet.kcal.toDouble(), x.diet.protein * 4.0 + x.diet.carbs * 4 + x.diet.fat * 9, 60.0)
        // Never under what is spent resting, never a cut for who is already too thin, nothing for children.
        for (kg in 40..180 step 10) for (cm in 145..200 step 5) for (g in Planner.Goal.entries) Energy.diet(p.copy(sex = Sex.WOMAN, height = cm.toDouble(), goal = g, days = 1, minutes = 30), kg.toDouble(), 2026)!!.let { s ->
            assertTrue(s.diet.kcal >= s.rest - 10, "$kg $cm $g"); if (Energy.bmi(kg.toDouble(), cm.toDouble()) < 18.5) assertTrue(s.diet.kcal >= s.spent, "$kg $cm $g"); assertTrue(s.diet.carbs >= 0)
        }
        assertNull(Energy.diet(p.copy(born = 2010), 60.0, 2026)); assertNull(Energy.diet(p, null, 2026))
    }

    @Test fun realSpending() {
        val w = (0..8).map { at(it * 3) to 80 - it * 3 * .05 + (if (it % 2 == 0) .3 else -.3) }
        assertEquals(-.35, Energy.trend(w)!!, .05)
        assertTrue(Energy.real(List(20) { 2000.0 }, w)!! in 2330..2440)
        assertNull(Energy.real(List(5) { 2000.0 }, w)); assertNull(Energy.trend(w.take(3)))
        assertEquals(17.0, Energy.fat(Sex.MAN, 180.0, 38.0, 85.0, null)!!, 1.5); assertNull(Energy.fat(Sex.OTHER, 180.0, 38.0, 85.0, null))
    }

    @Test fun diary() {
        val yo = Food("y", "Yogur griego", "Marca", Nutrients(120.0, 5.0, 4.0, 9.0, sugar = 4.0), serving = 125.0, servingName = "yogur", used = 5)
        val oats = Food("o", "Copos de avena", per = Nutrients(370.0, 13.0, 60.0, 7.0, fiber = 10.0), used = 9)
        val d = Day("2026-12-17").add(listOf(Foods.entry(yo, 125.0, Meal.BREAKFAST), Foods.entry(oats, 50.0, Meal.BREAKFAST))).add(listOf(Foods.entry(yo, 100.0, Meal.DINNER)))
        assertEquals(listOf(1, 2, 3), d.entries.map { it.key }); assertEquals(150.0 + 185 + 120, d.total.kcal, .01); assertEquals(5.0, d.total.fiber!!, .01); assertNull(d.total.salt)
        val all = listOf(yo, oats)
        val r = Foods.recipe("p", "Bol", d.of(Meal.BREAKFAST), { i -> all.firstOrNull { it.id == i } }, { null })!!
        val dish = r.food { i -> all.firstOrNull { it.id == i } }!!
        // For two, and weighing more once cooked: the calories are the same.
        val two = r.copy(portions = 2, cooked = 350.0).food { i -> all.firstOrNull { it.id == i } }!!
        assertEquals(175.0, two.serving); assertEquals(335.0, (two.per * 3.5).kcal, .01)
        // A food corrected later changes the recipe; one deleted does not.
        assertEquals(335.0 + 125 * .8, r.total { if (it == "y") yo.copy(per = yo.per.copy(kcal = 200.0)) else null }.kcal, .01); assertEquals(335.0, r.total { null }.kcal, .01)
        // Half of the recipe inside another meal: half of its ingredients.
        val half = Foods.recipe("q", "Medio", listOf(Foods.entry(dish, 87.5, Meal.DINNER)), { i -> all.firstOrNull { it.id == i } }, { r })!!
        assertEquals(listOf(62.5, 25.0), half.parts.map { it.grams }); assertEquals(167.5, half.total { null }.kcal, .01)
        assertEquals(175.0, dish.serving); assertEquals(335.0, (dish.per * 1.75).kcal, .01)
        assertEquals(listOf("y"), Foods.search(listOf(yo, oats), "YOG marca").map { it.id }); assertEquals(listOf("o", "y"), Foods.search(listOf(yo, oats), "").map { it.id })
        assertEquals(d, json.decodeFromString(Day.serializer(), json.encodeToString(Day.serializer(), d)))
    }

    @Test fun search() {
        fun ids(s: String) = Library.search(all, s).take(6).map { it.id }
        assertEquals("bench", ids("press banca")[0])
        assertTrue("curl-bb" in ids("biceps barra")); assertTrue("squat" in ids("SENTADILLA")); assertTrue("bulgarian" in ids("bulgara"))
        assertTrue("lat-pulldown" in ids("lat pulldown"))
        assertTrue(Library.substitutes(byId.getValue("bench"), all).take(4).map { it.id }.contains("bench-db"))
    }

    @Test fun ownCsvComesBack() {
        val w = workout(0, Item("bench", listOf(set(40.0, 10, SetType.WARMUP), set(80.5, 5)), note = "con \"pausa\", bien"), Item("run", listOf(WorkSet(seconds = 1500, meters = 5000.0, done = true)))).copy(notes = "dos\nlíneas")
        val back = Csv.read(Csv.write(listOf(w), { byId.getValue(it) }, ZoneOffset.UTC), all, zone = ZoneOffset.UTC)!!
        assertEquals(0, back.created.size)
        val b = back.workouts.single()
        assertEquals(w.start to w.end, b.start to b.end); assertEquals(w.notes, b.notes); assertEquals(w.items.map { it.exercise }, b.items.map { it.exercise })
        assertEquals(w.items[0].note, b.items[0].note); assertEquals(listOf(40.0, 80.5), b.items[0].sets.map { it.kg }); assertEquals(SetType.WARMUP, b.items[0].sets[0].type)
        assertEquals(5000.0, b.items[1].sets[0].meters)
        assertEquals(0, Csv.read(Csv.write(listOf(w), { byId.getValue(it) }, ZoneOffset.UTC), all, setOf(w.start), ZoneOffset.UTC)!!.workouts.size)
    }

    @Test fun otherAppsCsv() {
        val strong = "Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE\n" +
            "2024-03-02 18:05:11,\"Push\",1h 5m,\"Bench Press (Barbell)\",W,40,10,0,0,\"\",\"\",\n2024-03-02 18:05:11,\"Push\",1h 5m,\"Bench Press (Barbell)\",1,80,8,0,0,\"\",\"\",8\n" +
            "2024-03-02 18:05:11,\"Push\",1h 5m,\"Lateral Raise (Dumbbell)\",1,10,15,0,0,\"\",\"\",\n2024-03-02 18:05:11,\"Push\",1h 5m,\"Zercher Carry Thing\",1,30,5,0,0,\"\",\"\",\n"
        val s = Csv.read(strong, all, zone = ZoneOffset.UTC)!!
        val w = s.workouts.single()
        assertEquals(listOf("bench", "lateral-db"), w.items.take(2).map { it.exercise }); assertEquals(3900, w.seconds); assertEquals(SetType.WARMUP, w.items[0].sets[0].type); assertEquals(8.0, w.items[0].sets[1].rpe)
        assertEquals("Zercher Carry Thing", s.created.single().name)
        val hevy = "\"title\",\"start_time\",\"end_time\",\"description\",\"exercise_title\",\"superset_id\",\"exercise_notes\",\"set_index\",\"set_type\",\"weight_lbs\",\"reps\",\"distance_miles\",\"duration_seconds\",\"rpe\"\n" +
            "\"Pierna\",\"28 mar 2025, 17:29\",\"28 mar 2025, 18:40\",\"\",\"Squat (Barbell)\",,\"\",0,\"normal\",220.46226,5,,,\n\"Pierna\",\"28 mar 2025, 17:29\",\"28 mar 2025, 18:40\",\"\",\"Leg Press (Machine)\",,\"\",0,\"dropset\",300,10,,,\n"
        val h = Csv.read(hevy, all, zone = ZoneOffset.UTC)!!.workouts.single()
        assertEquals(listOf("squat", "leg-press"), h.items.map { it.exercise }); assertEquals(100.0, h.items[0].sets[0].kg!!, .001); assertEquals(SetType.DROP, h.items[1].sets[0].type); assertEquals(4260, h.seconds)
        assertNull(Csv.read("hola,adios\n1,2", all))
        for ((n, id) in listOf("Incline Bench Press (Dumbbell)" to "bench-incline-db", "Pull Up" to "pullup", "Romanian Deadlift (Barbell)" to "rdl", "Hip Thrust (Barbell)" to "hip-thrust", "Lat Pulldown (Cable)" to "lat-pulldown", "Seated Cable Row" to "row-cable",
            "Bicep Curl (Dumbbell)" to "curl-db", "Triceps Rope Pushdown" to "pushdown-rope", "Press de Banca (Barra)" to "bench", "Sentadilla (Barra)" to "squat", "Leg Extension (Machine)" to "leg-extension", "Overhead Press (Barbell)" to "ohp"))
            assertEquals(id, Csv.match(n, all)?.id, n)
    }

    @Test fun storedDataSurvives() {
        val b = Backup(workouts = listOf(workout(0, Item("bench", listOf(set(80.0, 5))))), settings = Settings(prefs = mapOf("bench" to Prefs("Asiento 4", 1.0))), body = listOf(Body("b", 1, mapOf(Measure.WEIGHT to 80.0))))
        assertEquals(b, json.decodeFromString(Backup.serializer(), json.encodeToString(Backup.serializer(), b)))
        // A newer version with more fields, and an unknown value in a list of options.
        val w = json.decodeFromString(Workout.serializer(), """{"id":"a","title":"x","start":1,"nuevo":3,"items":[{"exercise":"bench","sets":[{"type":"CLUSTER","kg":5.0}]}]}""")
        assertEquals(SetType.NORMAL, w.items[0].sets[0].type)
    }

    @Test fun text() {
        assertEquals("82,5", short(82.5)); assertEquals("80", short(80.0)); assertEquals("12.346", grouped(12345.6)); assertEquals("1:02:05", clock(3725)); assertEquals("1 h 2 min", span(3725))
        assertEquals(100.0, Units.shown(Units.stored(100.0, true), true))
        assertNotNull(compare(6000.0)); assertNull(compare(1.0))
    }

    @Test fun health() {
        val man = Profile(Sex.MAN, 1996, 180.0, days = 3, minutes = 60)
        val m = mapOf(Measure.WEIGHT to 80.0, Measure.WAIST to 85.0, Measure.ABDOMEN to 87.0, Measure.NECK to 39.0)
        val s = assertNotNull(Health.of(man, m, 2026))
        assertEquals(24.7, s.bmi); assertEquals(1780, s.resting); assertEquals(187, s.pulse); assertEquals(.47, s.waistHeight)
        // 64 - 20 x 180 / 85
        assertEquals(21.6, Health.rfm(Sex.MAN, 180.0, 85.0)); assertEquals(33.6, Health.rfm(Sex.WOMAN, 180.0, 85.0)); assertNull(Health.rfm(Sex.OTHER, 180.0, 85.0))
        assertEquals(2, s.fat.size); assertEquals(Energy.fat(Sex.MAN, 180.0, 39.0, 87.0, null), s.fat[0].fat)
        assertEquals(round(80 * (1 - s.fat[0].fat / 100), .1), s.lean)
        assertEquals("Saludable", Health.band(Health.WAIST, .47).name); assertEquals("Aumentada", Health.band(Health.WAIST, .5).name); assertEquals("Obesidad", Health.band(Health.BMI, 30.0).name)
        assertEquals(emptyList(), Health.missing(man, m)); assertEquals(listOf(Measure.HIPS), Health.missing(man.copy(sex = Sex.WOMAN), m))
        assertNull(Health.of(man.copy(born = 2010), m, 2026)); assertNull(Health.of(null, m, 2026)); assertNull(Health.of(man, m - Measure.WEIGHT, 2026))
        assertEquals(0, Health.of(man.copy(sex = Sex.OTHER), m, 2026)!!.fat.size)
    }

    @Test fun supplements() {
        // 2026-12-20 is a Sunday.
        val s = Supplement("a", "Creatina", days = setOf(1, 3, 5), times = listOf(20 * 60 + 30, 9 * 60))
        val sunday = LocalDateTime.of(2026, 12, 20, 10, 0)
        assertEquals(LocalDateTime.of(2026, 12, 21, 9, 0), s.next(sunday))
        assertEquals(LocalDateTime.of(2026, 12, 21, 20, 30), s.next(LocalDateTime.of(2026, 12, 21, 9, 0)))
        assertEquals(LocalDateTime.of(2026, 12, 23, 9, 0), s.next(LocalDateTime.of(2026, 12, 21, 20, 30)))
        // Only one day a week, and its hour has just gone by.
        assertEquals(LocalDateTime.of(2026, 12, 28, 9, 0), s.copy(days = setOf(1), times = listOf(540)).next(LocalDateTime.of(2026, 12, 21, 9, 0)))
        assertNull(s.copy(on = false).next(sunday)); assertNull(s.copy(days = emptySet()).next(sunday))
        val monday = LocalDate.of(2026, 12, 21)
        val t = s.mark(monday, 540, true); assertTrue(t.has(monday, 540)); assertFalse(t.mark(monday, 540, false).has(monday, 540))
        assertEquals(1 to 2, t.kept(LocalDate.of(2026, 12, 23))); assertEquals(0 to 0, s.kept(monday))
        assertEquals("L, X y V", daysText(setOf(5, 1, 3))); assertEquals("Todos los días", daysText((1..7).toSet())); assertEquals("9:05", hourOf(545))
        assertEquals(t, json.decodeFromString(Supplement.serializer(), json.encodeToString(Supplement.serializer(), t)))
    }

    @Test fun goals() {
        fun push(vararg n: Int) = Item("pushup", n.map { WorkSet(reps = it, done = true) })
        val h = history(workout(0, push(20, 15)), workout(2, push(26, 10)), workout(4, push(24)))
        val best = Goal("g", "100 flexiones", GoalKind.BEST_REPS, 100.0, start = at(3), exercise = "pushup")
        // The best never goes down, and what was there before counts.
        assertEquals(listOf(20.0, 26.0, 26.0), Goals.line(best, h, emptyList()).map { it.second })
        assertEquals(.26, Goals.part(best, Goals.now(best, Goals.line(best, h, emptyList()))), 1e-9)
        assertEquals(40.0, best.copy(log = listOf(Mark(at(5), 40.0))).let { Goals.now(it, Goals.line(it, h, emptyList())) })
        // The totals, only since it began.
        val all = best.copy(kind = GoalKind.TOTAL_REPS, start = at(1)); assertEquals(listOf(36.0, 60.0), Goals.line(all, h, emptyList()).map { it.second })
        assertEquals(1.0, Goals.now(best, Goals.line(best.copy(kind = GoalKind.WORKOUTS), h, emptyList())))
        val lose = Goal("p", "Bajar", GoalKind.MEASURE, 75.0, from = 80.0, start = at(0), measure = Measure.WEIGHT)
        val body = listOf(Body("b", at(6), mapOf(Measure.WEIGHT to 78.0)), Body("a", at(1), mapOf(Measure.WEIGHT to 80.5)))
        assertEquals(.4, Goals.part(lose, Goals.now(lose, Goals.line(lose, h, body))), 1e-9); assertEquals(0.0, Goals.part(lose, 81.0)); assertEquals(1.0, Goals.part(lose, 74.0))
        assertEquals(-1.5, Goals.weekly(lose.copy(until = "2026-01-18"), 78.0, LocalDate.of(2026, 1, 5))!!, 1e-9); assertNull(Goals.weekly(lose, 78.0, LocalDate.of(2026, 1, 5)))
        val steps = Goal("s", "Casa", GoalKind.STEPS, steps = listOf(Step("a", true), Step("b"))); assertEquals(.5, Goals.part(steps, Goals.now(steps, emptyList())))
    }

    /** The order of the lock screen is that of the workout, also in a superset. */
    @Test fun lockScreenGoesInOrder() {
        var k = 1
        fun item(id: String, n: Int, group: Int? = null) = Item(id, List(n) { WorkSet(key = k++) }, superset = group, key = k++)
        val w = Workout("live", "", 0, items = listOf(item("bench", 2), item("curl-bar", 2, 1), item("pushdown", 2, 1)))
        assertEquals(listOf(0 to 0, 0 to 1, 1 to 0, 2 to 0, 1 to 1, 2 to 1), Session.order(w.items))
        assertEquals(0 to 0, Session.cursor(w)); assertEquals(0 to 0, Session.stepSet(w, -1)); assertEquals(0 to 1, Session.stepSet(w, 1))
        fun at(i: Int, j: Int) = w.copy(at = w.items[i].sets[j].key)
        assertEquals(1 to 1, Session.stepSet(at(2, 0), 1)); assertEquals(2 to 0, Session.stepItem(at(1, 0), 1)); assertEquals(0 to 0, Session.stepItem(at(1, 1), -1)); assertEquals(2 to 1, Session.stepItem(at(2, 1), 1))
        fun done(n: Int) = w.copy(items = Session.order(w.items).take(n).fold(w.items) { l, (i, j) -> Session.replaceSet(l, i, j) { it.copy(done = true) } })
        assertEquals(1 to 0, Session.cursor(done(2))); assertNull(Session.cursor(done(6))); assertEquals(2 to 1, Session.stepSet(done(6), -1)); assertNull(Session.cursor(Workout("live", "", 0)))
        assertEquals(0, Session.finished(at(1, 0), 5).at)
    }

    /** Abs at the end of each day when wanted and there is time; none when not; warm-ups only on the first big lifts. */
    @Test fun absAndWarmups() {
        fun abs(r: Routine) = r.items.count { byId.getValue(it.exercise).main == Muscle.ABS || byId.getValue(it.exercise).pattern == Pattern.CORE }
        val with = Planner.make(Planner.Ask(Planner.Goal.MUSCLE, Planner.Level.MID, 3, 60, Gear.entries.toSet()), all)
        assertTrue(with.all { abs(it) == 1 }, with.map(::abs).toString())
        val without = Planner.make(Planner.Ask(Planner.Goal.MUSCLE, Planner.Level.MID, 3, 60, Gear.entries.toSet(), abs = false, warm = false), all)
        assertTrue(without.all { abs(it) == 0 && it.items.none { i -> i.warm } })
        assertTrue(with.all { r -> r.items.count { it.warm } in 1..2 && r.items.take(2).any { it.warm } })
    }
}
