package com.nutrigym

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.nutrigym.training.Best
import com.nutrigym.training.Body
import com.nutrigym.training.Item
import com.nutrigym.training.Kind
import com.nutrigym.training.Measure
import com.nutrigym.training.Planner
import com.nutrigym.training.Prefs
import com.nutrigym.training.SetType
import com.nutrigym.training.WorkSet
import com.nutrigym.training.Workout
import com.nutrigym.ui.App
import com.nutrigym.ui.Tr
import com.nutrigym.ui.Editor
import com.nutrigym.ui.Nav
import com.nutrigym.ui.Place
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlin.random.Random
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage

/** Opens every screen with three months of training, takes a picture of it and does with the fingers what a user would do. */
@OptIn(ExperimentalTestApi::class, ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xhdpi")

class ScreensTest {
    init { com.nutrigym.ui.clipsOn = false }

    @get:Rule val ui = createComposeRule()
    private val c get() = RuntimeEnvironment.getApplication()

    @Before fun open() {
        Store.flush()
        Nav.home(0); com.nutrigym.ui.Snack.now = null
        if (Store.live != null) Store.keepLive(null)
        Store.change { it.copy(started = true) }
    }
    @After fun close() = Store.flush()

    private fun demo() {
        val dice = Random(7); feed()
        val p = Store.programs.first { it.id == "ppl-3" }
        Store.addFolder("Empuje, tirón y pierna", p.routines.map { r -> r.copy(items = r.items.map { it.copy(progress = Store.exercise(it.exercise).kind.kg) }) })
        Store.saveRoutine(Planner.make(Planner.Ask(Planner.Goal.MUSCLE, Planner.Level.MID, 2, 45, setOf(com.nutrigym.training.Gear.DUMBBELL)), Store.library)[0].copy(id = "casa", title = "En casa"))
        val base = mapOf("bench" to 60.0, "squat" to 80.0, "deadlift" to 100.0, "ohp-db" to 16.0, "leg-press" to 120.0, "lat-pulldown" to 50.0)
        val all = ArrayList<Workout>()
        val today = LocalDate.now()
        val routines = Store.routines.filter { it.folder != null }
        var n = 0
        for (d in 92 downTo 1) {
            val day = today.minusDays(d.toLong())
            if (day.dayOfWeek.value !in listOf(1, 3, 5) || dice.nextInt(9) == 0) continue
            val r = routines[n++ % 3]
            val start = day.atTime(LocalTime.of(18, dice.nextInt(50))).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            all += Workout("d$d", r.title, start, start + (55 + dice.nextInt(25)) * 60_000L, r.items.map { i ->
                val e = Store.exercise(i.exercise)
                val kg = (base[e.id] ?: 14.0) + (n / 3) * 2.5 / 2
                i.copy(sets = (if (e.id in base) listOf(WorkSet(SetType.WARMUP, kg / 2, 10, done = true, key = 90)) else emptyList()) + i.sets.mapIndexed { j, s -> if (e.kind == Kind.TIME) s.copy(seconds = 45, done = true) else WorkSet(kg = com.nutrigym.training.round(kg, 1.25), reps = (s.repsMax ?: s.reps ?: 8) - dice.nextInt(3) - j / 2, done = true, key = j + 1) })
            }, routine = r.id, feel = 4)
        }
        Store.saveWorkouts(all)
        for (w in 0..12) Store.saveBody(Body("b$w", System.currentTimeMillis() - w * 7 * 86_400_000L, mapOf(Measure.WEIGHT to 78.4 + w * .25 + dice.nextDouble() * .4, Measure.WAIST to 84.0 + w * .2)))
        Store.setPrefs("bench", Prefs("Banco en el 3, agarre en el anillo"))
        Store.flush()
    }

    /** Four weeks of meals. */
    private fun feed() {
        val dice = Random(3); fun n(k: Double, p: Double, c: Double, f: Double) = com.nutrigym.training.Nutrients(k, p, c, f, sugar = c / 4, sat = f / 3, salt = .2)
        val l = listOf(com.nutrigym.training.Food("avena", "Copos de avena", "Marca blanca", n(372.0, 13.5, 59.0, 7.0), serving = 40.0, servingName = "taza"), com.nutrigym.training.Food("pollo", "Pechuga de pollo", per = n(110.0, 23.0, 0.0, 1.8)), com.nutrigym.training.Food("arroz", "Arroz", per = n(350.0, 7.0, 78.0, 1.0)), com.nutrigym.training.Food("leche", "Leche semidesnatada", per = n(46.0, 3.1, 4.7, 1.6), liquid = true, serving = 250.0, servingName = "vaso"), com.nutrigym.training.Food("yogur", "Yogur griego natural", "Marca", n(120.0, 4.0, 4.5, 9.5), serving = 125.0, servingName = "yogur"))
        for (d in 27 downTo 0) { val day = LocalDate.now().minusDays(d.toLong()); if (dice.nextInt(8) == 0 && d > 0) continue
            val m = com.nutrigym.training.Meal.entries
            Store.eat(day, l[0], 80.0, m[0]); Store.eat(day, l[3], 250.0, m[0]); Store.eat(day, l[1], 180.0 + dice.nextInt(60), m[1]); Store.eat(day, l[2], 90.0 + dice.nextInt(40), m[1])
            if (d > 0) { Store.eat(day, l[4], 125.0, m[2]); Store.eat(day, l[1], 200.0, m[3]); Store.eat(day, l[2], 100.0 + dice.nextInt(60), m[3]) } }
    }
    private var n = 0
    private fun shot(name: String) { ui.waitForIdle(); Thread.sleep(150); ui.mainClock.advanceTimeBy(400); ui.waitForIdle(); captureScreenRoboImage("build/shots/${"%02d".format(n++)}-$name.png") }
    private fun go(p: Place) { ui.runOnIdle { Nav.go(p) }; ui.waitForIdle() }
    private fun press(text: String) { ui.onAllNodesWithText(com.nutrigym.ui.glue(text)).onFirst().performClick(); ui.waitForIdle() }
    private fun touch(label: String) { ui.onAllNodesWithContentDescription(label).onFirst().performClick(); ui.waitForIdle() }
    private fun down(text: String) { ui.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText(text, substring = true)); ui.waitForIdle() }

    @Test fun empty() {
        n = 1
        ui.setContent { App() }
        shot("vacio-inicio"); ui.runOnIdle { Nav.tab = 1 }; shot("vacio-entrenar"); ui.runOnIdle { Nav.tab = 2 }; shot("vacio-progreso")
        go(Place.Stats()); shot("vacio-estadisticas"); ui.runOnIdle { Nav.home(1) }
        go(Place.Bodies); shot("vacio-medidas"); ui.runOnIdle { Nav.home(1) }
        go(Place.Days); shot("vacio-calendario")
    }

    @Test fun icon() {
        n = 99
        ui.setContent { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(androidx.compose.ui.unit.Dp(324f)).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color.Black)) { androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_front), null, androidx.compose.ui.Modifier.fillMaxSize()) } }
        ui.waitForIdle(); ui.onRoot().captureRoboImage("build/shots/99-icono.png")
    }

    @Test fun english() {
        n = 90
        demo(); Store.language(c, "en"); Store.flush()
        try {
            Tr.watching = true; Tr.missed.clear()
            ui.setContent { App() }
            shot("en-inicio"); ui.runOnIdle { Nav.tab = 1 }; shot("en-entrenar"); ui.runOnIdle { Nav.tab = 3 }; shot("en-nutricion")
            ui.runOnIdle { Nav.home(0) }; val best = Store.history.workouts.maxBy { Store.history.summary(it.id)?.records?.size ?: 0 }.id
            go(Place.Summary(best)); shot("en-resumen"); ui.runOnIdle { Nav.home() }; go(Place.Done(best)); shot("en-entreno")
            ui.runOnIdle { Nav.home() }; go(Place.Options); shot("en-ajustes"); ui.runOnIdle { Nav.home() }; go(Place.Info("bench")); shot("en-ejercicio")
            for ((p, name) in listOf<Pair<Place, String>>(Place.Stats() to "en-estadisticas", Place.Days to "en-calendario", Place.Exercises to "en-ejercicios", Place.Bodies to "en-medidas", Place.Health to "en-salud",
                Place.Goals to "en-retos", Place.Supplements to "en-recordatorios", Place.Pantry() to "en-biblioteca", Place.Explore to "en-explorar", Place.Coach to "en-plan", Place.Plan(Store.routines[0], true) to "en-rutina")) { ui.runOnIdle { Nav.home() }; go(p); shot(name) }
            ui.runOnIdle { Nav.home(); Store.startRoutine(Store.routines[0]) }; go(Place.Edit(Editor.live(Store.live!!))); shot("en-en-marcha"); ui.runOnIdle { Store.keepLive(null) }
            // Every text of the list that was shown in English went through tr().
            assertEquals("Textos sin tr(): " + Tr.missed, emptySet<String>(), Tr.missed.toSet())
        } finally { Tr.watching = false; Store.language(c, "es"); Store.flush() }
    }

    @Test fun look() {
        n = 10
        demo()
        ui.setContent { App() }
        shot("inicio"); down("Últimos entrenos"); shot("inicio-abajo")
        ui.runOnIdle { Nav.tab = 1 }; shot("entrenar"); touch("Opciones de ${Store.routines[0].title}"); shot("rutina-menu"); press("Editar"); shot("rutina-editar")
        ui.runOnIdle { Nav.home(2) }; shot("progreso"); down("Historial"); shot("progreso-abajo")
        ui.runOnIdle { Nav.home(2) }; go(Place.Stats()); shot("estadisticas"); down("Equilibrio"); shot("estadisticas-medio"); down("Informes mensuales"); shot("estadisticas-abajo")
        go(Place.Month(YearMonth.from(LocalDate.now()).minusMonths(1))); shot("mes")
        go(Place.Days); shot("calendario"); press("Años"); shot("calendario-anos")
        go(Place.Done(Store.history.workouts[0].id)); shot("entreno"); down("Ejercicios"); shot("entreno-abajo")
        go(Place.Info("bench")); shot("ejercicio-progreso"); down("Mejor peso por"); shot("ejercicio-records"); press("Técnica"); Thread.sleep(400); shot("ejercicio-tecnica"); press("Historial"); shot("ejercicio-historial")
        go(Place.Exercises); shot("ejercicios"); ui.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("curl"); shot("ejercicios-buscar")
        go(Place.NewExercise()); shot("ejercicio-nuevo")
        go(Place.Bodies); shot("medidas"); press("Apuntar medidas o una foto"); shot("medidas-apuntar"); ui.runOnIdle { Nav.home() }
        go(Place.OneMeasure(Measure.WEIGHT)); shot("medida")
        go(Place.Options); shot("ajustes"); down("Guardar una copia"); shot("ajustes-medio"); down("Acerca de"); shot("ajustes-abajo")
        go(Place.Explore); shot("explorar"); go(Place.ProgramInfo(Store.programs.first { it.id == "upper-lower" })); shot("programa"); go(Place.Plan(Store.routines[0], true)); shot("rutina")
        go(Place.Coach)
        for (t in 0..3) { ui.runOnIdle { Nav.home() }; go(Place.Tools(t)); shot("herramientas-$t") }
        ui.runOnIdle { Nav.home() }
        val best = Store.history.workouts.maxBy { Store.history.summary(it.id)?.records?.size ?: 0 }.id
        go(Place.Summary(best)); shot("resumen"); ui.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onFirst().performTouchInput { swipeUp() }; shot("resumen-abajo")
        ui.runOnIdle { Nav.home() }; go(Place.Share(best)); shot("compartir")
        for (k in 1..5) { ui.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onFirst().performTouchInput { swipeLeft(startX = centerX + width * .32f, endX = centerX - width * .32f, durationMillis = 1500) }; shot("compartir-$k") }
    }

    @Test fun train() {
        n = 70
        demo()
        val before = Store.history.workouts.size
        ui.setContent { App() }
        ui.runOnIdle { Nav.tab = 1 }
        press("Empezar")
        shot("marcha")
        val w = { Store.live!! }
        // The first set with one touch: what was in grey is written.
        touch("Sin hacer"); Store.flush()
        val done = w().items[0].sets[0]
        assertTrue(done.done); assertNotNull(done.kg); assertNotNull(done.reps); assertTrue(Rest.end > 0)
        shot("marcha-descanso")
        // The second one, typing: 8 2 , 5 and then the repetitions.
        val key = w().items[0].sets[1].key
        val e = Editor.live(w())
        ui.runOnIdle { e.touch(key, com.nutrigym.ui.Cell.KG) }
        shot("marcha-teclado")
        for (k in listOf("8", "2", ",", "5")) ui.onAllNodesWithText(k).onLast().performClick()
        press("Discos"); shot("marcha-discos")
        assertEquals(82.5, w().items[0].sets[1].kg)
        press("Sigue"); ui.onAllNodesWithText("6").onLast().performClick(); ui.waitForIdle(); ui.onAllNodesWithContentDescription("Hecha").onLast().performClick(); ui.waitForIdle()
        assertEquals(6, w().items[0].sets[1].reps)
        shot("marcha-record")
        assertTrue(Store.history.summary(w()).records.any { it.best == Best.WEIGHT })
        touch("Opciones de Press de banca con barra"); shot("marcha-menu"); press("Añadir calentamiento"); shot("marcha-calentamiento")
        ui.onNodeWithText("Añadir", substring = true, useUnmergedTree = false).let { }
        ui.onAllNodes(hasText("series", substring = true)).onLast().performClick(); ui.waitForIdle()
        assertTrue(w().items[0].sets.any { it.type == SetType.WARMUP })
        touch("Opciones de Press de banca con barra"); press("Hacer superserie con…"); shot("marcha-superserie"); ui.onAllNodesWithText(Store.exercise(w().items[2].exercise).name).onLast().performClick(); ui.waitForIdle()
        assertEquals(w().items[0].superset, w().items[1].superset)
        shot("marcha-superserie-hecha")
        touch("Opciones de Press de banca con barra"); down2("Reordenar"); shot("marcha-reordenar"); press("Listo")
        // Away and back: nothing is lost.
        touch("Minimizar"); shot("minimizado"); ui.runOnIdle { Nav.live() }; ui.waitForIdle()
        press("Terminar"); shot("terminar-pregunta"); press("Terminar igualmente"); shot("terminar")
        press("Guardar"); Store.flush(); shot("felicitacion")
        assertNull(Store.live); assertEquals(before + 1, Store.history.workouts.size); assertEquals(0L, Rest.end)
        assertEquals(2, Store.history.workouts[0].items.sumOf { i -> i.sets.count { it.done } })
    }
    private fun down2(text: String) { ui.onAllNodesWithText(text).onLast().performClick(); ui.waitForIdle() }

    /** A small phone with big letters: nothing may be cut. */
    @Config(sdk = [34], qualifiers = "es-w340dp-h680dp-xhdpi", fontScale = 1.3f)
    @Test fun small() {
        n = 90
        demo()
        ui.setContent { App() }
        shot("peq-inicio"); ui.runOnIdle { Nav.tab = 1 }; shot("peq-entrenar"); ui.runOnIdle { Nav.tab = 2 }; shot("peq-progreso")
        go(Place.Stats()); shot("peq-estadisticas"); go(Place.Options); shot("peq-ajustes"); go(Place.Coach); shot("peq-plan"); ui.runOnIdle { Nav.home(1) }
        ui.runOnIdle { Store.change { it.copy(profile = com.nutrigym.training.Profile(com.nutrigym.training.Sex.WOMAN, 1990, 165.0)) }; Store.saveSupplement(com.nutrigym.training.Supplement("p", "Creatina monohidrato", "SCOOP", "5 g", times = listOf(540, 900, 1260))) }
        go(Place.Health); shot("peq-estado"); go(Place.Supplements); shot("peq-suplementos"); press("Creatina monohidrato · 5 g"); shot("peq-suplemento"); ui.runOnIdle { Nav.home(1); Store.deleteSupplement("p"); Store.startRoutine(Store.routines[0]); com.nutrigym.ui.Lock.on = true }; shot("peq-bloqueo"); ui.runOnIdle { com.nutrigym.ui.Lock.on = false; Store.keepLive(null) }
        ui.runOnIdle { Store.change { it.copy(showRpe = true, pounds = true, plates = com.nutrigym.training.PLATES_LB, barKg = 45 * com.nutrigym.training.Units.LB) }; Store.startRoutine(Store.routines[0]); Nav.live() }; shot("peq-marcha")
        val e = Editor.live(Store.live!!)
        ui.runOnIdle { e.touch(Store.live!!.items[0].sets[0].key, com.nutrigym.ui.Cell.KG); e.plates = true }; shot("peq-teclado")
        ui.runOnIdle { e.leave(); Nav.go(Place.Finish(e)) }; shot("peq-terminar")
        ui.runOnIdle { Store.change { com.nutrigym.training.Settings(started = true) } }
    }
    @Test fun copyAndRestore() {
        demo()
        val out = java.io.ByteArrayOutputStream()
        Files.write(c, out)
        val old = Store.backup()
        for (w in old.workouts.take(5)) Store.deleteWorkout(w.id)
        Store.deleteRoutine("casa"); Store.flush()
        assertNotNull(Files.restore(c, out.toByteArray().inputStream()))
        Store.flush()
        assertEquals(old.copy(at = 0), Store.backup().copy(at = 0))
        assertNull(Files.restore(c, "esto no es una copia".byteInputStream()))
        assertEquals(old.workouts.size, Store.history.workouts.size)
        // And everything is really on the disk.
        Store.load(c)
        assertEquals(old.copy(at = 0), Store.backup().copy(at = 0))
    }

    /** The alarm, the notification and its buttons, with the app on screen and without it. */
    @Test fun rest() {
        val alarms = org.robolectric.Shadows.shadowOf(c.getSystemService(android.app.AlarmManager::class.java))
        val nm = c.getSystemService(android.app.NotificationManager::class.java)
        org.robolectric.Shadows.shadowOf(c).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        fun titles() = nm.activeNotifications.map { it.notification.extras.getString("android.title") }
        fun send(a: String) { RestReceiver().onReceive(c, android.content.Intent(a)) }
        Rest.skip(c); Store.startEmpty(); Rest.visible = false
        Rest.start(c, 90, "Sigue: Sentadilla")
        // The end, and 10 s before it.
        assertEquals(2, alarms.scheduledAlarms.size)
        assertEquals(listOf("Descanso"), titles())
        val end = Rest.end
        send("more"); assertEquals(end + 15_000, Rest.end); assertEquals(2, alarms.scheduledAlarms.size)
        send("soon"); assertEquals(end + 15_000, Rest.end)
        send("less"); assertEquals(end, Rest.end)
        send("end")
        assertEquals(0L, Rest.end)
        assertTrue("${titles()}", "Descanso terminado" in titles() && "Entreno" in titles())
        // Twice is not heard twice.
        nm.cancelAll(); send("end"); assertTrue("Descanso terminado" !in titles())
        Rest.start(c, 60, ""); send("skip"); assertEquals(0, alarms.scheduledAlarms.size)
        Store.keepLive(null); Rest.show(c); assertEquals(emptyList<String>(), titles())
    }

    /** The system closes the app in the middle of a workout: at opening it again everything is there. */
    @Test fun survives() {
        Store.startRoutine(Store.programs[0].routines[0])
        val e = Editor.live(Store.live!!)
        val key = e.workout.items[0].sets[0].key
        e.touch(key, com.nutrigym.ui.Cell.KG); "42,5".forEach(e::press); e.touch(key, com.nutrigym.ui.Cell.REPS); e.press('8'); e.tick(c, key)
        val w = Store.live
        Store.flush(); Store.load(c)
        assertEquals(w, Store.live)
        assertEquals(42.5, Store.live!!.items[0].sets[0].kg!!, 0.0)
        Store.keepLive(null); Store.flush(); Store.load(c); assertNull(Store.live)
    }

    /** The questions of the plan, measuring and eating, with the fingers. */
    @Test fun coachAndFood() {
        n = 110
        ui.setContent { App() }
        ui.runOnIdle { Nav.tab = 3 }; shot("comida-vacia")
        go(Place.Coach); shot("plan-1"); press("Perder grasa sin perder músculo"); press("Siguiente")
        val f = ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction()); f[0].performTextInput("30"); f[1].performTextInput("178"); f[2].performTextInput("82"); press("Hombre"); shot("plan-2"); press("Siguiente")
        shot("plan-3"); down("Días por semana"); press("4"); press("Siguiente"); shot("plan-4"); press("Torso y pierna"); press("Siguiente"); shot("plan-5"); press("Completo"); press("Crear plan"); shot("plan-hecho"); down("Por qué es así"); shot("plan-porque"); down("Series por semana"); shot("plan-series")
        press("En qué estudios se basa".takeIf { false } ?: "Guardar y usar"); Store.flush()
        val s = Store.settings
        assertEquals(4, s.weeklyGoal); assertEquals(4, Store.routines.size); assertTrue(s.diet!!.kcal in 1700..2300); assertEquals(82.0, Store.body[0].values[Measure.WEIGHT]!!, .01)
        ui.runOnIdle { Nav.home(0) }; shot("inicio-medirse")
        press("Toca medirse"); for (x in listOf("86", "90", "99", "104", "39", "34", "57", "38")) { ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).onFirst().performTextInput(x); shot("medir-$x"); press(if (x == "38") "Guardar" else "Siguiente") }
        Store.flush(); assertEquals(86.0, Store.body[0].values[Measure.WAIST]!!, .01); assertTrue(Store.body[0].values[Measure.FAT]!! in 12.0..30.0); assertNull(com.nutrigym.ui.dueMeasures())
        // A food by hand, eaten at once.
        ui.runOnIdle { Nav.home(3) }; ui.onAllNodesWithText("Añadir", substring = true).onFirst().performClick(); ui.waitForIdle(); shot("anadir-vacio"); press("Escribirlo")
        val g = ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction()); g[0].performTextInput("Yogur"); g[2].performTextInput("120"); g[3].performTextInput("9"); g[5].performTextInput("5"); g[8].performTextInput("4,5"); shot("alimento"); press("Guardar"); shot("cantidad"); press("200 g"); press("Añadir"); Store.flush()
        assertEquals(240.0, Store.day(LocalDate.now()).total.kcal, .01); assertEquals(9.0, Store.day(LocalDate.now()).total.protein, .01); shot("anadir")
        // The copy carries it all.
        val z = java.io.ByteArrayOutputStream(); Files.write(c, z); Store.saveDay(com.nutrigym.training.Day(LocalDate.now().toString())); assertNotNull(Files.restore(c, z.toByteArray().inputStream())); assertEquals(240.0, Store.day(LocalDate.now()).total.kcal, .01); assertEquals(1, Store.foods.size)
    }

    /** The first steps, by the long way and skipped, and the guide. */
    @Test fun welcome() {
        n = 300
        Store.restore(com.nutrigym.training.Backup("NutriGym", settings = com.nutrigym.training.Settings())); Store.change { com.nutrigym.training.Settings() }; Store.flush()
        assertTrue(Store.fresh)
        ui.setContent { App() }
        shot("primeros-0"); press("Empezar"); shot("primeros-1"); press("Entrenar"); press("Siguiente")
        val f = ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction()); f[0].performTextInput("30"); f[1].performTextInput("300"); f[2].performTextInput("70"); press("Siguiente"); ui.onNodeWithText("Sobre ti").assertExists(); assertTrue(Store.fresh)
        f[1].performTextClearance(); f[1].performTextInput("170"); shot("primeros-2"); press("Siguiente"); shot("primeros-3"); press("Siguiente"); shot("primeros-4")
        press("Guardar mis primeros ingredientes"); Store.flush(); shot("biblioteca-vacia")
        assertEquals("FOOD", Store.settings.home!![0]); assertTrue(Store.settings.diet!!.kcal in 1500..3000); assertEquals(70.0, Store.body[0].values[Measure.WEIGHT]!!, .01); assertTrue(!Store.fresh)
        ui.runOnIdle { Nav.home(0) }; shot("inicio-comida")
        ui.runOnIdle { Store.deleteBody(Store.body[0].id); Store.change { com.nutrigym.training.Settings() } }; press("Saltar y entrar"); assertTrue(Store.settings.started); assertNull(Store.settings.profile); ui.onNodeWithText("Personalizar Inicio").assertExists()
        go(Place.Guide()); for (x in 0..5) { Thread.sleep(400); shot("guia-$x"); press(if (x == 5) "Listo" else "Siguiente"); ui.mainClock.advanceTimeBy(900) }
        assertTrue(Nav.pile.isEmpty())
    }

    /** The languages of the labels: turned off, added from a file, dropped and kept in the copy. */
    @Test fun labelLanguages() {
        n = 360
        Store.change { com.nutrigym.training.Settings(started = true) }
        ui.setContent { App() }
        go(Place.Languages); ui.onNodeWithText("Español").assertExists(); shot("idiomas")
        ui.runOnIdle { for (l in Languages.all()) if (l.dictionary.id != "es") Languages.turn(l.dictionary.id, false) }
        assertNull(com.nutrigym.label.Lexicon.tag("sukkerarter")); press("Español"); assertTrue("es" !in Store.settings.labelsOff)
        val file = com.nutrigym.label.Lexicon.inside("no")!!.text.replace("name: Norsk", "name: Norsk mío")
        ui.runOnIdle { Languages.add("No.txt", file) }; shot("idiomas-propio"); ui.onNodeWithText("Norsk mío").assertExists(); ui.onNodeWithText("Norsk").assertDoesNotExist()
        assertEquals(com.nutrigym.label.Tag.SUGAR, com.nutrigym.label.Lexicon.tag("sukkerarter"))
        assertTrue(runCatching { Languages.add("foto.txt", "hola") }.isFailure); assertEquals(1, Store.settings.ownLabels.size)
        val copy = Store.backup(); ui.runOnIdle { Store.change { com.nutrigym.training.Settings(started = true) } }; Store.restore(copy); assertEquals(file, Store.settings.ownLabels["no"])
        ui.runOnIdle { Store.change { com.nutrigym.training.Settings(started = true) } }; assertEquals(com.nutrigym.label.Tag.SUGAR, com.nutrigym.label.Lexicon.tag("sucres"))
    }

    /** Ingredients made into a recipe, and the recipe eaten. */
    @Test fun recipes() {
        n = 330
        feed(); for (r in Store.recipes) Store.deleteRecipe(r.id); Store.saveDay(com.nutrigym.training.Day(LocalDate.now().toString())); Store.flush()
        ui.setContent { App() }
        go(Place.Pantry()); shot("biblioteca"); press("Recetas"); shot("recetas-vacia"); press("Nueva receta")
        ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0].performTextInput("Pollo con arroz"); press("Añadir ingredientes"); press("Pechuga de pollo"); press("Arroz"); shot("receta-elegir"); press("Listo · 2 ingredientes")
        val g = ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction()); g[1].performTextClearance(); g[1].performTextInput("400"); g[2].performTextClearance(); g[2].performTextInput("200"); touch("Más"); shot("receta"); press("Guardar"); Store.flush(); shot("recetas")
        assertEquals(570.0, Store.edible(Store.recipes.single().id)!!.let { it.per.kcal * it.serving!! / 100 }, .01)
        ui.runOnIdle { Nav.home(3); Nav.go(Place.AddFood(LocalDate.now(), com.nutrigym.training.Meal.LUNCH)) }; ui.waitForIdle(); press("Recetas"); press("Pollo con arroz"); shot("receta-cantidad"); press("Añadir"); Store.flush()
        assertEquals(570.0, Store.day(LocalDate.now()).total.kcal, .01); assertEquals(300.0, Store.recipes[0].last!!, .01); shot("receta-comida"); ui.runOnIdle { Nav.home(3) }; shot("nutricion-receta")
        // Deleting an ingredient leaves the recipe as it was.
        Store.deleteFood("pollo"); assertEquals(1140.0, Store.recipes[0].total(Store::food).kcal, .01)
        val z = java.io.ByteArrayOutputStream(); Files.write(c, z); Store.deleteRecipe(Store.recipes[0].id); assertNotNull(Files.restore(c, z.toByteArray().inputStream())); Store.load(c); assertEquals("Pollo con arroz", Store.recipes.single().name)
        ui.runOnIdle { Nav.home(0) }; go(Place.Options); down("Pasar a otro móvil"); press("Pasar a otro móvil"); shot("otro-movil")
    }

    /**
     * The pictures of the trailer, one story with tidy numbers: twelve weeks of push, pull and legs without a gap, today
     * push with a record on the bench, that same workout in the summary, the share, the stats and the month; the yogurt
     * of the scan in a recipe for two; and a Hevy table to import.
     */
    @Test fun trailer() {
        n = 400
        feed()
        Store.change { it.copy(diet = com.nutrigym.training.Diet(2300, 160, 250, 70), profile = com.nutrigym.training.Profile(com.nutrigym.training.Sex.MAN, 1995, 180.0)) }
        Store.saveFood(com.nutrigym.training.Food("yogur", "Yogur", per = com.nutrigym.training.Nutrients(120.0, 4.5, 5.0, 9.0, sugar = 5.0, sat = 5.8, fiber = 0.0, salt = .13)))
        val p = Store.programs.first { it.id == "ppl-3" }
        Store.addFolder("Empuje, tirón y pierna", p.routines.map { r -> r.copy(items = r.items.map { it.copy(progress = Store.exercise(it.exercise).kind.kg) }) })
        val routines = Store.routines.filter { it.folder != null }
        // Where each exercise was twelve weeks ago: it goes up a step every two weeks.
        val base = mapOf("bench" to 67.5, "ohp-db" to 16.0, "bench-incline-db" to 18.0, "lateral-cable" to 2.5, "fly-cable" to 7.5, "pushdown-rope" to 20.0, "overhead-cable" to 15.0,
            "deadlift" to 115.0, "lat-pulldown" to 55.0, "row-cable" to 50.0, "face-pull" to 17.5, "curl-ez" to 25.0, "curl-hammer" to 12.0, "shrug-db" to 26.0,
            "squat" to 85.0, "leg-press" to 140.0, "rdl" to 70.0, "leg-extension" to 45.0, "leg-curl-seated" to 40.0, "calf-standing" to 60.0)
        fun step(id: String) = if (id.endsWith("-db") || id == "curl-hammer") 2.0 else if (id in listOf("bench", "squat", "deadlift", "leg-press", "rdl", "lat-pulldown", "row-cable", "calf-standing")) 2.5 else 1.25
        val today = LocalDate.now()
        val days = (84 downTo 1).map { today.minusDays(it.toLong()) }.filter { it.dayOfWeek.value in listOf(1, 3, 5) }
        val first = (3 - days.size % 3) % 3 // so that the last one was legs and today is push
        val all = days.mapIndexed { x, day ->
            val r = routines[(first + x) % 3]
            val start = day.atTime(LocalTime.of(18, (x * 7) % 40)).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            Workout("t$x", r.title, start, start + (58 + (x * 5) % 14) * 60_000L, r.items.map { i ->
                val e = Store.exercise(i.exercise); val kg = (base[e.id] ?: 20.0) + (x / 6) * step(e.id)
                val warm = if (e.id in listOf("bench", "squat", "deadlift")) listOf(WorkSet(SetType.WARMUP, com.nutrigym.training.round(kg / 2, 2.5), 10, done = true, key = 90)) else emptyList()
                i.copy(sets = warm + i.sets.mapIndexed { j, s -> WorkSet(kg = kg, reps = (s.repsMax ?: s.reps ?: 8) - (j + 1) / 2, done = true, key = j + 1) })
            }, routine = r.id, feel = 4)
        }
        Store.saveWorkouts(all)
        for (w in 0..12) Store.saveBody(Body("b$w", System.currentTimeMillis() - w * 7 * 86_400_000L, mapOf(Measure.WEIGHT to 79.2 + w * .23, Measure.WAIST to 83.0 + w * .15)))
        Store.setPrefs("bench", Prefs("Banco en el 3, agarre en el anillo"))
        Store.flush()
        val minute = 60_000L
        ui.setContent { App() }
        shot("t-inicio")
        press("Empezar")
        val w = { Store.live!! }
        ui.runOnIdle { Store.keepLive(w().copy(start = System.currentTimeMillis() - 4 * minute)) }
        shot("t-marcha")
        touch("Sin hacer"); Store.flush()
        val key = w().items[0].sets[1].key
        val e = Editor.live(w())
        ui.runOnIdle { e.touch(key, com.nutrigym.ui.Cell.KG) }
        for (d in listOf("8", "2", ",", "5")) ui.onAllNodesWithText(d).onLast().performClick()
        press("Discos"); shot("t-discos")
        press("Sigue"); ui.onAllNodesWithText("6").onLast().performClick(); ui.waitForIdle(); ui.onAllNodesWithContentDescription("Hecha").onLast().performClick(); ui.waitForIdle()
        shot("t-record")
        // The third set from the lock screen.
        ui.runOnIdle { Rest.skip(c); Store.keepLive(w().copy(start = System.currentTimeMillis() - 11 * minute)); com.nutrigym.ui.Lock.on = true }; ui.waitForIdle()
        shot("t-bloqueo-serie"); press("Serie hecha"); shot("t-bloqueo-descanso")
        ui.runOnIdle { com.nutrigym.ui.Lock.on = false; Rest.skip(c) }; ui.waitForIdle()
        // The rest as last time, a little more on two exercises: records there too.
        ui.runOnIdle {
            val l = w()
            Store.keepLive(l.copy(start = System.currentTimeMillis() - 64 * minute, items = l.items.map { i ->
                val last = Store.history.previous(i.exercise)?.sets.orEmpty().filter { it.done && it.type != SetType.WARMUP }
                val more = if (i.exercise in listOf("ohp-db", "lateral-cable")) step(i.exercise) else 0.0
                var y = 0
                i.copy(sets = i.sets.map { s -> if (s.done) s else last.getOrNull(y++).let { o -> s.copy(kg = o?.kg?.plus(more) ?: s.kg ?: 82.5, reps = o?.reps ?: 6, done = true) } })
            }))
        }
        ui.waitForIdle()
        press("Terminar"); ui.waitForIdle()
        if (ui.onAllNodesWithText("Terminar igualmente").fetchSemanticsNodes().isNotEmpty()) press("Terminar igualmente")
        press("Guardar"); Store.flush(); shot("t-resumen")
        val id = Store.history.workouts.maxBy { it.start }.id
        ui.runOnIdle { Nav.home() }; go(Place.Share(id))
        ui.onAllNodes(androidx.compose.ui.test.hasScrollAction()).onFirst().performTouchInput { swipeLeft(startX = centerX + width * .32f, endX = centerX - width * .32f, durationMillis = 1500) }; shot("t-compartir")
        ui.runOnIdle { Nav.home() }; go(Place.Info("bench")); shot("t-ejercicio")
        ui.runOnIdle { Nav.home() }; go(Place.Stats()); press("30 días"); shot("t-estadisticas"); down("Músculos trabajados"); shot("t-mapa")
        ui.runOnIdle { Nav.home() }; go(Place.Month(YearMonth.from(today))); shot("t-mes")
        ui.runOnIdle { Nav.home() }; go(Place.Days); shot("t-calendario")
        ui.runOnIdle { Nav.home() }; ui.waitForIdle(); shot("t-inicio-despues")
        // The yogurt of the scan, in a bowl for two.
        ui.runOnIdle { Nav.home(3) }; ui.onAllNodesWithText("Añadir", substring = true).onFirst().performClick(); ui.waitForIdle(); press("Escribirlo")
        ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0].performTextInput("Yogur"); ui.runOnIdle { com.nutrigym.ui.Snack.now = null }; ui.waitForIdle(); shot("t-alimento")
        ui.runOnIdle { Nav.home(3) }; ui.waitForIdle()
        go(Place.Pantry()); press("Recetas"); press("Nueva receta")
        ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0].performTextInput("Bol de yogur y avena"); press("Añadir ingredientes"); ui.onAllNodesWithText("Yogur").onFirst().performClick(); ui.waitForIdle(); press("Copos de avena"); shot("t-receta-elegir"); press("Listo · 2 ingredientes")
        val g = ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction()); g[1].performTextClearance(); g[1].performTextInput("400"); g[2].performTextClearance(); g[2].performTextInput("120"); ui.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("más") { it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick) { null }?.label == "Más" }).onFirst().performClick(); runCatching { g[2].performImeAction() }; ui.waitForIdle(); shot("t-receta"); press("Guardar"); Store.flush()
        ui.runOnIdle { Nav.home(3); Nav.go(Place.AddFood(today, com.nutrigym.training.Meal.SNACK)) }; ui.waitForIdle(); press("Recetas"); press("Bol de yogur y avena"); press("Añadir"); Store.flush()
        ui.runOnIdle { Nav.home(3) }; ui.waitForIdle(); shot("t-nutricion")
        // A year of Hevy, ready to come in.
        val names = listOf("Bench Press (Barbell)", "Squat (Barbell)", "Deadlift (Barbell)", "Leg Press (Machine)", "Lat Pulldown (Cable)", "Bicep Curl (Dumbbell)")
        val csv = StringBuilder("\"title\",\"start_time\",\"end_time\",\"description\",\"exercise_title\",\"superset_id\",\"exercise_notes\",\"set_index\",\"set_type\",\"weight_kg\",\"reps\",\"distance_km\",\"duration_seconds\",\"rpe\"\n")
        val months = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
        var day = LocalDate.of(2025, 9, 1)
        repeat(156) { x ->
            val at = "\"${day.dayOfMonth} ${months[day.monthValue - 1]} ${day.year}, 18:0${x % 10}\""; val end = "\"${day.dayOfMonth} ${months[day.monthValue - 1]} ${day.year}, 19:1${x % 10}\""
            for ((k, name) in names.withIndex()) if ((k + x) % 2 == 0) for (j in 0..2) csv.append("\"${listOf("Push", "Legs", "Pull")[x % 3]}\",$at,$end,\"\",\"$name\",,\"\",$j,\"normal\",${40 + k * 10 + x / 10},${8 - j},,,\n")
            day = day.plusDays(if (x % 3 == 2) 3 else 2)
        }
        com.nutrigym.ui.shownImport = com.nutrigym.training.Csv.read(csv.toString(), Store.exercises, Store.history.workouts.map { it.start }.toSet())
        assertTrue(com.nutrigym.ui.shownImport!!.workouts.size > 100)
        go(Place.Options); shot("t-importar")
    }

    /** A recipe with the yogurt of the scan in the trailer: chosen, weighed and eaten for breakfast. */
    @Test fun yogurtRecipe() {
        n = 340
        feed(); for (r in Store.recipes) Store.deleteRecipe(r.id); Store.saveDay(com.nutrigym.training.Day(LocalDate.now().toString())); Store.flush()
        ui.setContent { App() }
        go(Place.Pantry()); press("Recetas"); press("Nueva receta")
        ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0].performTextInput("Bol de yogur y avena"); press("Añadir ingredientes"); press("Yogur griego natural"); press("Copos de avena"); shot("yogur-elegir"); press("Listo · 2 ingredientes")
        val g = ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction()); g[1].performTextClearance(); g[1].performTextInput("250"); g[2].performTextClearance(); g[2].performTextInput("60"); ui.waitForIdle(); shot("yogur-receta"); press("Guardar"); Store.flush()
        ui.runOnIdle { Nav.home(3); Nav.go(Place.AddFood(LocalDate.now(), com.nutrigym.training.Meal.BREAKFAST)) }; ui.waitForIdle(); press("Recetas"); press("Bol de yogur y avena"); shot("yogur-cantidad"); press("Añadir"); Store.flush()
        ui.runOnIdle { Nav.home(3) }; ui.waitForIdle(); shot("yogur-nutricion")
    }

    @Test fun foodAndHome() {
        n = 150
        demo()
        Store.change { it.copy(diet = com.nutrigym.training.Diet(2300, 160, 250, 70), profile = com.nutrigym.training.Profile(com.nutrigym.training.Sex.MAN, 1995, 180.0)) }
        ui.setContent { App() }
        ui.runOnIdle { Nav.tab = 3 }; shot("comida"); touch("Opciones de cena"); shot("comida-repetir"); ui.runOnIdle { Nav.home(0) }; ui.waitForIdle()
        go(Place.Stats(1)); shot("comida-estadisticas"); down("Lo que gastas de verdad"); shot("comida-gasto"); ui.runOnIdle { Nav.home(0) }
        go(Place.Stats()); press("30 días"); down("Músculos trabajados"); shot("mapa"); ui.runOnIdle { Nav.home(0) }
        go(Place.Days); shot("calendario"); go(Place.OnDay(Store.history.workouts[0].let { com.nutrigym.ui.date(it.start) })); shot("dia"); ui.runOnIdle { Nav.home(0) }
        go(Place.Info("squat")); press("Técnica"); Thread.sleep(600); press("Ver de frente"); Thread.sleep(400); shot("tecnica-de-frente"); ui.runOnIdle { Nav.home(2) }
        go(Place.Info("adduction-machine")); press("Técnica"); Thread.sleep(400); press("Ver a través"); Thread.sleep(400); shot("tecnica-a-traves"); ui.runOnIdle { Nav.home(2) }
        go(Place.Info("burpee")); press("Técnica"); shot("tecnica-sin-dibujo"); ui.runOnIdle { Nav.home(2) }
        // Every drawing belongs to an exercise of the list and has its pictures and clips.
        val here = c.assets.list("figures")!!.toSet(); val drawn = c.assets.open("figures/list.txt").reader().readLines().map { it.substringBefore("|") }
        assertEquals(68, drawn.distinct().size); for (d in drawn) { assertTrue(d, Store.exercises.any { it.id == d }); for (x in listOf(".jpg", "-f.jpg", "-f.mp4", "-e.jpg", "-e.mp4")) assertTrue(d + x, d + x in here) }
        press("Calorías"); shot("progreso-calorias"); ui.runOnIdle { Nav.home(0) }; shot("inicio"); touch("Personalizar Inicio"); shot("personalizar")
        ui.runOnIdle { Store.change { it.copy(home = listOf("SHORTCUTS", "FOOD", "MUSCLES", "WEIGHT", "VOLUME", "RECORDS")) }; Nav.home(1) }; ui.waitForIdle(); ui.runOnIdle { Nav.home(0) }; Thread.sleep(500); shot("inicio-otro"); down("Últimos récords"); shot("inicio-otro-abajo")
    }
    @Test fun extras() {
        n = 100
        demo()
        ui.setContent { App() }
        go(Place.Stats()); press("30 días"); press("Pecho"); shot("musculo"); ui.runOnIdle { Nav.home(2) }
        ui.runOnIdle { Store.startRoutine(Store.routines[0]); Nav.live() }; ui.waitForIdle()
        ui.onAllNodesWithContentDescription("Últimas veces y récords")[0].performClick(); ui.waitForIdle(); shot("ultimas-veces")
        ui.runOnIdle { Nav.home(2); Store.keepLive(null) }
        ui.runOnIdle { Store.startRoutine(Store.routines[0]); Store.keepLive(Store.live!!.copy(start = System.currentTimeMillis() - 5 * 3_600_000L)); Nav.live() }; ui.waitForIdle()
        val e = Editor.live(Store.live!!)
        ui.runOnIdle { e.touch(e.workout.items[0].sets[0].key, com.nutrigym.ui.Cell.KG); "70".forEach(e::press); e.tick(c, e.workout.items[0].sets[0].key) }; shot("arrastra-peso")
        ui.runOnIdle { Store.keepLive(Store.live!!.copy(touched = System.currentTimeMillis() - 4 * 3_600_000L)); Nav.go(Place.Finish(e)) }; shot("olvido-terminar")
        ui.runOnIdle { Store.keepLive(null); Nav.home(1) }; shot("entrenar"); ui.runOnIdle { Nav.home(0) }; shot("inicio")
        ui.runOnIdle { Nav.home(2) }; down("Historial"); shot("progreso-buscar")
        ui.runOnIdle { Rest.skip(c) }
    }

    /** Undoing puts back only what was taken away, and never brings back a workout that is over. */
    @Test fun undoAndReplace() {
        Store.startRoutine(Store.programs.first { it.id == "ppl-3" }.routines[0])
        val e = Editor.live(Store.live!!)
        val first = e.workout.items[0]; val n = first.sets.size
        // The last key is free again after removing it: undoing must not repeat it.
        e.dropSet(e.workout.items.last().sets.last().key); e.addSet(e.workout.items.lastIndex); com.nutrigym.ui.Snack.now!!.onAction()
        e.workout.items.flatMap { i -> i.sets.map { it.key } + i.key }.let { assertEquals(it.size, it.toSet().size) }
        e.dropSet(first.sets[1].key)
        e.touch(first.sets[0].key, com.nutrigym.ui.Cell.KG); "50".forEach(e::press); e.touch(first.sets[0].key, com.nutrigym.ui.Cell.REPS); e.press('9'); e.tick(c, first.sets[0].key)
        val names = e.workout.items.map { it.exercise }
        e.remove(1); com.nutrigym.ui.Snack.now!!.onAction()
        assertEquals(names, e.workout.items.map { it.exercise })
        assertTrue(e.workout.items[0].sets[0].done)
        assertTrue(e.workout.touched > 0)
        // The set done stays with the old exercise.
        e.replace(0, Store.exercise("squat"))
        assertEquals(listOf("bench", "squat"), e.workout.items.take(2).map { it.exercise })
        assertEquals(listOf(1, n - 2), e.workout.items.take(2).map { it.sets.size })
        e.remove(0); val undo = com.nutrigym.ui.Snack.now!!
        Store.keepLive(null); undo.onAction(); assertNull(Store.live)
        Rest.skip(c)
    }

    /** Any other file must not empty the app. */
    @Test fun foreignCopyIsRefused() {
        demo(); val n = Store.history.workouts.size
        val z = java.io.ByteArrayOutputStream().also { o -> java.util.zip.ZipOutputStream(o).use { it.putNextEntry(java.util.zip.ZipEntry("data.json")); it.write("{}".toByteArray()); it.closeEntry() } }
        assertNull(Files.restore(c, z.toByteArray().inputStream())); assertEquals(n, Store.history.workouts.size)
    }

    @Test fun everyExerciseAndProgrammeOpens() {
        ui.setContent { App() }
        for (e in Store.library.filterIndexed { n, _ -> n % 9 == 0 }) { go(Place.Info(e.id)); ui.runOnIdle { Nav.back() } }
        for (p in Store.programs) { go(Place.ProgramInfo(p)); go(Place.Plan(p.routines[0], false)); ui.runOnIdle { Nav.home() } }
        for (k in Kind.entries) {
            val e = Store.library.firstOrNull { it.kind == k } ?: continue
            ui.runOnIdle { Store.startEmpty(); Nav.live(); Editor.live(Store.live!!).add(listOf(e)) }; ui.waitForIdle()
            val s = Store.live!!.items[0].sets[0].key
            ui.runOnIdle { for (x in com.nutrigym.ui.cells(k)) { Editor.live(Store.live!!).touch(s, x); for (d in "12") Editor.live(Store.live!!).press(d); Editor.live(Store.live!!).step(1) }; Editor.live(Store.live!!).tick(c, s) }
            ui.waitForIdle()
            assertTrue("$k", Store.live!!.items[0].sets[0].done)
            ui.runOnIdle { Store.keepLive(null); Nav.home() }
        }
    }

    private fun clean() { for (x in Store.supplements) Store.deleteSupplement(x.id); for (x in Store.goals) Store.deleteGoal(x.id); Store.change { com.nutrigym.training.Settings(started = true) }; Store.flush() }

    /** The menu of the lock screen and the buttons of the notification go through the workout without writing anything else. */
    @Test fun lockMenu() {
        n = 180
        demo(); clean()
        val nm = c.getSystemService(android.app.NotificationManager::class.java)
        org.robolectric.Shadows.shadowOf(c).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        fun send(a: String) { ui.runOnIdle { RestReceiver().onReceive(c, android.content.Intent(a)) }; ui.waitForIdle() }
        fun now() = com.nutrigym.ui.LockStep.of(Store.live!!)!!
        ui.runOnUiThread { Store.startRoutine(Store.routines[0]); Store.keepLive(Store.live!!.copy(start = System.currentTimeMillis() - 23 * 60_000)); com.nutrigym.ui.Lock.on = true }
        ui.setContent { App() }; ui.runOnIdle { Rest.skip(c) }; ui.waitForIdle(); shot("bloqueo-serie")
        val first = now(); assertTrue(first.place, first.place.startsWith("Serie 1 de")); assertTrue(first.ready)
        assertEquals(0, ui.onAllNodesWithText("Terminar").fetchSemanticsNodes().size)
        send("set+"); assertTrue(now().place.startsWith("Serie 2")); send("set-"); assertEquals(first.key, now().key)
        send("item+"); val second = now().exercise; assertTrue(second != first.exercise); send("item-"); assertEquals(first.key, now().key)
        press("Serie hecha"); assertTrue(Store.live!!.items[0].sets[0].done); assertTrue(Rest.end > 0); assertTrue(now().place.startsWith("Serie 2")); shot("bloqueo-descanso")
        Rest.visible = false; send("set+"); send("set-")
        val note = nm.activeNotifications.first { it.notification.channelId == "marcha" }.notification
        for ((name, view) in listOf("aviso" to note.contentView, "aviso-grande" to note.bigContentView)) {
            val v = view.apply(c, android.widget.FrameLayout(c)); val w = 720; v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.UNSPECIFIED); v.layout(0, 0, w, v.measuredHeight)
            val b = android.graphics.Bitmap.createBitmap(w, v.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.WHITE) }; v.draw(android.graphics.Canvas(b))
            java.io.File("build/shots/${"%02d".format(n++)}-bloqueo-$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue("$name: ${v.measuredHeight}", v.measuredHeight <= if (name == "aviso") 110 else 500)
        }
        send("skip"); assertEquals(0L, Rest.end); send("done"); assertTrue(Store.live!!.items[0].sets[1].done)
        val e = Editor.live(Store.live!!)
        // With everything done there is nothing more to tick.
        ui.runOnIdle { e.edit { l -> l.map { i -> i.copy(sets = i.sets.map { it.copy(done = true) }) } }; Store.keepLive(Store.live!!.copy(at = 0)); Rest.skip(c) }; assertNull(com.nutrigym.ui.LockStep.of(Store.live!!)); shot("bloqueo-fin"); send("done"); send("set-"); now()
        ui.runOnIdle { com.nutrigym.ui.Lock.on = false; Store.keepLive(null); Rest.show(c) }
    }

    @Test fun supplements() {
        n = 200
        clean()
        val alarms = org.robolectric.Shadows.shadowOf(c.getSystemService(android.app.AlarmManager::class.java))
        val nm = c.getSystemService(android.app.NotificationManager::class.java)
        org.robolectric.Shadows.shadowOf(c).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        ui.setContent { App() }
        go(Place.Supplements); shot("suplementos-vacio"); press("Añadir recordatorio")
        ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).let { it[0].performTextInput("Creatina"); it[1].performTextInput("5 g") }; touch("Creatina"); shot("suplementos-nuevo"); press("Guardar"); Store.flush()
        val s = Store.supplements.single(); assertEquals("SCOOP", s.icon); assertEquals("5 g", s.amount); assertEquals(1, alarms.scheduledAlarms.size)
        ui.runOnIdle { Store.saveSupplement(com.nutrigym.training.Supplement("b", "Omega 3", "DROP", "2 cápsulas", times = listOf(540, 1260))); Store.saveSupplement(com.nutrigym.training.Supplement("c", "Colágeno", "SACHET", "10 g", setOf(1, 3, 5))); Reminders.arm(c) }
        assertEquals(1, alarms.scheduledAlarms.size); shot("suplementos")
        // It sounds: one notice for the two of that hour, and the next alarm waits.
        val d = LocalDate.of(2026, 12, 22); val dose = "$d@540"
        fun send(a: String) { ui.runOnIdle { ReminderReceiver().onReceive(c, android.content.Intent(a).setData(android.net.Uri.parse("dose:$dose"))) }; ui.waitForIdle() }
        fun note() = nm.activeNotifications.firstOrNull { it.tag == dose }?.notification
        send("due"); assertEquals("Tienes 2 recordatorios", note()!!.extras.getString("android.title")); assertEquals(1, alarms.scheduledAlarms.size)
        send("later"); assertNull(note()); assertEquals(2, alarms.scheduledAlarms.size); send("again"); assertNotNull(note())
        send("took"); assertNull(note()); assertTrue(Store.supplements.first { it.id == "b" }.has(d, 540)); assertFalse(Store.supplements.first { it.id == "c" }.has(d, 540))
        send("due"); assertNull(note()); send("android.intent.action.BOOT_COMPLETED")
        val today = LocalDate.now(); ui.runOnIdle { Nav.home(0) }; shot("suplementos-inicio"); ui.runOnIdle { Nav.home(3) }; down("Gestionar recordatorios"); shot("suplementos-nutricion")
        ui.onAllNodesWithText(com.nutrigym.ui.glue("Creatina · 5 g")).onFirst().performClick(); ui.waitForIdle(); assertTrue(Store.supplements.first { it.name == "Creatina" }.has(today, 540))
        clean(); Reminders.arm(c); ui.runOnIdle { Nav.home(0) }
    }

    @Test fun healthAndGoals() {
        n = 220
        demo(); clean()
        ui.setContent { App() }
        go(Place.Health); shot("estado-vacio"); press("Ponerlos"); press("Hombre"); ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).let { it[0].performTextInput("30"); it[1].performTextInput("180") }; shot("estado-datos"); press("Guardar"); assertEquals(180.0, Store.settings.profile!!.height!!, 0.0); shot("estado-a-medias")
        ui.runOnIdle { Store.saveBody(Body("todo", System.currentTimeMillis(), mapOf(Measure.WEIGHT to 80.0, Measure.WAIST to 85.0, Measure.ABDOMEN to 87.0, Measure.NECK to 39.0))) }; shot("estado"); down("Son estimaciones"); shot("estado-abajo"); touch("De dónde salen"); shot("estado-fuentes"); ui.runOnIdle { Nav.home(2) }
        go(Place.Goals); shot("retos-vacio"); press("100 flexiones seguidas"); shot("retos-nuevo"); press("Empezar"); Store.flush()
        val g = Store.goals.single(); assertEquals("pushup", g.exercise)
        go(Place.OneGoal(g.id)); press("Apuntar una marca"); ui.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).onFirst().performTextInput("35"); press("Guardar"); shot("reto"); assertEquals(35.0, Store.goals.single().log.single().value, 0.0)
        ui.runOnIdle { Nav.back()
            Store.saveGoal(com.nutrigym.training.Goal("k", "Mi peso en banca", com.nutrigym.training.GoalKind.BEST_KG, 100.0, start = 5, exercise = "bench", until = LocalDate.now().plusDays(60).toString()))
            Store.saveGoal(com.nutrigym.training.Goal("m", "Bajar a 75", com.nutrigym.training.GoalKind.MEASURE, 75.0, from = 81.0, start = 4, measure = Measure.WEIGHT))
            Store.saveGoal(com.nutrigym.training.Goal("s", "Montar gimnasio en casa", com.nutrigym.training.GoalKind.STEPS, start = 3, steps = listOf(com.nutrigym.training.Step("Medir el hueco", true), com.nutrigym.training.Step("Comprar el banco", true), com.nutrigym.training.Step("Poner el suelo"))))
            Store.saveGoal(com.nutrigym.training.Goal("w", "20 entrenos", com.nutrigym.training.GoalKind.WORKOUTS, 20.0, start = 2)) }
        shot("retos"); go(Place.OneGoal("k")); shot("reto-peso"); ui.runOnIdle { Nav.back() }; go(Place.OneGoal("s")); press("Poner el suelo"); shot("reto-pasos"); assertTrue(Store.goals.first { it.id == "s" }.steps.all { it.done }); ui.runOnIdle { Nav.back() }
        press("Nuevo reto o proyecto"); shot("reto-tipos"); press("Una medida del cuerpo"); shot("reto-medida"); ui.runOnIdle { Nav.home(0) }
        ui.runOnIdle { Store.change { it.copy(home = listOf("GOALS", "HEALTH", "MUSCLES")) } }; shot("inicio-retos")
        go(Place.Stats()); press("${java.time.LocalDate.now().year}"); down("Músculos trabajados"); shot("lamina"); press("30 días"); shot("lamina-30")
        // It all goes in the copy.
        val old = Store.backup(); val z = java.io.ByteArrayOutputStream(); Files.write(c, z); clean(); assertNotNull(Files.restore(c, z.toByteArray().inputStream())); Store.flush()
        assertEquals(old.copy(at = 0), Store.backup().copy(at = 0)); assertEquals(5, Store.goals.size); clean()
    }
}