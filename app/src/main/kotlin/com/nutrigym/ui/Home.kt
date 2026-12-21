package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Files
import com.nutrigym.Store
import com.nutrigym.training.History
import com.nutrigym.training.Measure
import com.nutrigym.training.Muscle
import com.nutrigym.training.Units
import com.nutrigym.training.estimate
import com.nutrigym.training.grouped
import com.nutrigym.training.round
import com.nutrigym.training.short
import java.time.LocalDate

/** What the first screen can show. The names are stored: do not change them. */
private enum class Card(private val es0: String, private val text0: String, val icon: ImageVector) {
    WEEK("Semana y racha", "Los días entrenados y tu objetivo", I.calendar),
    NEXT("El próximo entreno", "Lo que toca, listo para empezar", I.gym),
    FOOD("Comida de hoy", "Calorías y macros del día", I.label),
    SHORTCUTS("Accesos rápidos", "Escanear, añadir comida, medirte…", I.compass),
    RECOVERY("Recuperación", "Los músculos que aún están cansados", I.body),
    MUSCLES("Músculos", "El cuerpo con lo que has trabajado", I.body),
    WEIGHT("Tu peso", "La gráfica de los últimos 3 meses", I.ruler),
    VOLUME("Peso movido", "El volumen de las últimas semanas", I.chart),
    RECORDS("Últimos récords", "Tus mejores marcas recientes", I.trophy),
    LAST("Últimos entrenos", "Los tres más recientes", I.history),
    SUPPLEMENTS("Recordatorios de hoy", "Lo que te toca tomar", I.pill),
    GOALS("Retos y proyectos", "Cómo vas con tus metas", I.target),
    HEALTH("Tu estado", "Grasa corporal, gasto basal y más", I.heart); val es get() = tr(es0); val text get() = tr(text0);
    /** What is being used comes out by itself while the user has not arranged the screen. */
    companion object { val USUAL get() = listOfNotNull(WEEK, NEXT, SUPPLEMENTS.takeIf { Store.supplements.any { it.on } }, FOOD, GOALS.takeIf { Store.goals.isNotEmpty() }, RECOVERY, LAST) }
}
private fun cards() = Store.settings.home?.mapNotNull { n -> Card.entries.firstOrNull { it.name == n } } ?: Card.USUAL

@Composable
fun HomeTab() {
    val c = LocalContext.current
    val h = Store.history
    val today = LocalDate.now()
    var crash by remember { mutableStateOf(Files.lastCrash(c)) }
    var editing by remember { mutableStateOf(false) }
    val view = androidx.compose.ui.platform.LocalConfiguration.current
    // The whole date only where it fits.
    Page(java.time.format.DateTimeFormatter.ofPattern(if (view.screenWidthDp / view.fontScale < 375) "EEE d MMM" else "EEEE d MMMM", ES).format(today).replace(".", "").cap(), actions = { Tool(I.pen, tr("Personalizar Inicio"), size = 21.dp) { editing = true }; Tool(I.gear, tr("Ajustes")) { Nav.go(Place.Options) } }) {
        Scroll {
            crash?.let { text ->
                item("crash") {
                    Box2(Modifier.padding(bottom = 12.dp), Color(0xFF2E1A0C)) {
                        T(tr("La app se cerró por un fallo"), 16.sp, bold = true); Dim(tr("El detalle está solo en tu móvil. Si quieres, compártelo para poder arreglarlo: no lleva tus datos de entreno.")); Gap(10.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Press(tr("Compartir"), small = true) { Files.shareText(c, text); Files.forgetCrash(c); crash = null }; Press(tr("Olvidar"), look = Look.SOFT, small = true) { Files.forgetCrash(c); crash = null } }
                    }
                }
            }
            dueMeasures()?.let { l ->
                item("measure") {
                    Box2(Modifier.padding(bottom = 12.dp), onClick = { Nav.go(Place.Measuring(l)) }) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(I.ruler, null, Modifier.size(26.dp), tint = C.warm); Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { T(tr("Toca medirse"), 16.sp, bold = true); Dim(l.joinToString { it.es.lowercase() }.cap(), lines = 1) }; Icon(I.next, null, Modifier.size(20.dp), tint = C.dim) } }
                }
            }
            for (x in cards()) item(x.name) { Column(Modifier.padding(bottom = 12.dp)) { Show(x, h, today) } }
            item("edit") { Press(tr("Personalizar Inicio"), Modifier.fillMaxWidth(), Look.PLAIN, I.pen, small = true) { editing = true } }
        }
    }
    if (editing) CardsSheet { editing = false }
}

/** Choose the cards and their order. */
@Composable
private fun CardsSheet(onClose: () -> Unit) = Sheet(onClose, tr("Personalizar Inicio"), scroll = false) {
    val on = cards()
    fun set(l: List<Card>) = Store.change { it.copy(home = if (l == Card.USUAL) null else l.map(Card::name)) }
    Dim(tr("Arrastra para ordenar. Toca la X para quitar.")); Gap(8.dp)
    if (on.isNotEmpty()) Sortable(on, { a, b -> set(on.toMutableList().apply { add(b, removeAt(a)) }) }, if (Card.entries.size > on.size) 300.dp else 520.dp) { x ->
        Icon(x.icon, null, Modifier.size(22.dp), tint = C.accent); T(x.es, 16.sp, modifier = Modifier.weight(1f).padding(start = 12.dp), lines = 1); Tool(I.close, tr("Quitar {0}", x.es), size = 19.dp, tint = C.dim) { set(on - x) }
    }
    val off = Card.entries - on.toSet()
    if (off.isNotEmpty()) {
        Gap(12.dp); T(tr("Añadir"), 15.sp, C.dim, true); Gap(8.dp)
        for (pair in off.chunked(2)) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) { for (x in pair) Press(x.es, Modifier.weight(1f), Look.SOFT, I.add, small = true) { set(on + x) }; if (pair.size == 1) Box(Modifier.weight(1f)) }
    }
}

@Composable
private fun Show(x: Card, h: History, today: LocalDate): Unit = when (x) {
    Card.WEEK -> Week(h, today)
    Card.NEXT -> Next(h)
    Card.FOOD -> Column {
        val day = Store.day(today)
        DaySum(day.total, onGoals = { Nav.home(3) }) { Nav.home(3) }
        if (Store.settings.diet != null) { Gap(8.dp); Press(tr("Añadir {0}", mealNow().es.lowercase()), Modifier.fillMaxWidth(), Look.SOFT, I.add, small = true) { Nav.go(Place.AddFood(today, mealNow())) } }
        Unit
    }
    Card.SHORTCUTS -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable fun short(icon: ImageVector, name: String, go: () -> Unit) = Box2(Modifier.weight(1f), pad = 10.dp, onClick = go) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Icon(icon, null, Modifier.size(24.dp), tint = C.accent); Gap(6.dp); T(name, 12.5.sp, lines = 1) } }
        short(I.label, tr("Escanear")) { Nav.go(Place.AddFood(today, mealNow())); Nav.go(Place.EditFood(com.nutrigym.training.Food("", ""), true) { justMade = it }) }
        short(I.add, tr("Comida")) { Nav.go(Place.AddFood(today, mealNow())) }
        short(I.ruler, tr("Medirme")) { Nav.go(Place.Measuring(Store.settings.profile?.track?.takeIf { it.isNotEmpty() } ?: BASIC)) }
        short(I.timer, tr("Relojes")) { Nav.go(Place.Tools()) }
    }
    Card.RECOVERY -> Recovery(h)
    Card.MUSCLES -> {
        val m = remember(h, today) { h.muscles(h.between(today.minusDays(6), today)) }
        Box2(onClick = { Nav.go(Place.Stats()) }) { T(tr("Músculos, últimos 7 días"), 16.sp, bold = true); if (m.values.any { it > 0 }) { Gap(8.dp); BodyMap(m) } else { Gap(4.dp); Dim(tr("Aún no has entrenado esta semana.")) } }
    }
    Card.WEIGHT -> Box2(onClick = { Nav.go(if (Store.body.any { Measure.WEIGHT in it.values }) Place.OneMeasure(Measure.WEIGHT) else Place.Measuring(listOf(Measure.WEIGHT))) }) {
        val l = remember(Store.body, today, pounds) { Store.body.filter { it.at > System.currentTimeMillis() - 90 * History.DAY }.mapNotNull { b -> b.values[Measure.WEIGHT]?.let { b.at to round(Units.shown(it, pounds), .1) } }.reversed() }
        T(tr("Tu peso"), 16.sp, bold = true); Gap(6.dp)
        if (l.isEmpty()) Dim(tr("Apunta tu peso y aquí verás la curva.")) else Curve(l, ::dayYear, 120.dp) { "${short(it, 1)} $unit" }
    }
    Card.VOLUME -> Box2(onClick = { Nav.home(2) }) {
        val l = remember(h, today, pounds) { h.byWeek(today, 8) { Units.shown(h.total(it).volume, pounds) } }
        T(tr("Peso movido por semana"), 16.sp, bold = true); Gap(6.dp)
        Bars(l.map { it.second }, l.mapIndexed { n, (d, _) -> if (n == l.lastIndex) tr("Esta semana") else tr("Semana del {0}", day(d)) }, l.mapIndexed { n, (d, _) -> if (n % 3 == 0) day(d) else null }, 120.dp, value = { "${grouped(it)} $unit" }, axis = { grouped(it) })
    }
    Card.RECORDS -> Box2 {
        val l = remember(h) { h.workouts.take(12).flatMap { w -> h.summary(w.id)?.records.orEmpty().map { w to it } }.distinctBy { it.second.exercise }.take(4) }
        T(tr("Últimos récords"), 16.sp, bold = true); Gap(4.dp)
        if (l.isEmpty()) Dim(tr("Cuando superes una marca, saldrá aquí."))
        for ((w, r) in l) Row(Modifier.fillMaxWidth().tap { Nav.go(Place.Info(r.exercise)) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { Icon(I.trophy, null, Modifier.size(18.dp), tint = C.warm); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { T(Store.exercise(r.exercise).name, 15.sp, lines = 1); Dim("${r.best.es} · ${ago(w.start)}", lines = 1) }; T(recordText(r.best, r.value), 15.5.sp, bold = true) }
    }
    Card.SUPPLEMENTS -> Doses(tr("Recordatorios de hoy"), today).let { }
    Card.GOALS -> GoalsCard()
    Card.HEALTH -> HealthCard()
    Card.LAST -> Column {
        if (h.workouts.isEmpty()) Box2 { T(tr("Últimos entrenos"), 16.sp, bold = true); Dim(tr("Aquí saldrán cuando termines el primero.")) }
        else { T(tr("Últimos entrenos"), 19.sp, bold = true, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)); for (w in h.workouts.take(3)) WorkoutCard(w, h.summary(w.id), Modifier.padding(bottom = 12.dp)); if (h.workouts.size > 3) Press(tr("Ver todos"), Modifier.fillMaxWidth(), Look.PLAIN) { Nav.tab = 2 } }
    }
}

@Composable
private fun Next(h: History) {
    val starter = rememberStarter()
    val r = remember(Store.routines, h) { Store.suggested() }
    val today = h.workouts.firstOrNull()?.takeIf { java.time.Instant.ofEpochMilli(it.start).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == java.time.LocalDate.now() }
    if (Store.live != null) Box2(color = C.soft, onClick = { Nav.live() }) { T(tr("Entreno en marcha"), 13.5.sp, C.accent, true); T(Store.live!!.title.ifEmpty { tr("Entreno") }, 22.sp, bold = true, lines = 2); Gap(10.dp); Press(tr("Volver al entreno"), icon = I.play) { Nav.live() } }
    // Once trained today, what comes next waits for tomorrow; training again is still one tap away.
    else if (r != null && today != null) Box2(color = C.soft, onClick = { Nav.go(Place.Done(today.id)) }) {
        T(tr("Hoy ya has entrenado"), 13.5.sp, C.accent, true); T(today.title.ifEmpty { tr("Entreno") }, 22.sp, bold = true, lines = 2); Gap(4.dp)
        Dim(tr("Próximo: {0}", r.title), lines = 2); Gap(6.dp)
        Link(tr("Entrenar otra vez"), I.play) { starter.go { Store.startRoutine(r) } }
    }
    else if (r != null) Box2(color = C.soft, onClick = { Nav.go(Place.Plan(r, true)) }) {
        T(tr("Te toca"), 13.5.sp, C.accent, true); T(r.title, 22.sp, bold = true, lines = 2); Gap(4.dp)
        Dim(Store.names(r.items), lines = 2); Gap(14.dp)
        Row(verticalAlignment = Alignment.CenterVertically) { Press(tr("Empezar"), icon = I.play) { starter.go { Store.startRoutine(r) } }; Dim(tr("{0} min aprox.", estimate(r.items, Store.settings.rest)), Modifier.padding(start = 12.dp)) }
    } else Box2(color = C.soft) {
        T(tr("Empieza por aquí"), 20.sp, bold = true); Gap(4.dp); Dim(tr("Dinos qué buscas y te montamos un plan, o coge uno ya hecho.")); Gap(14.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Press(tr("Plan a medida"), Modifier.weight(1f), icon = I.wand, small = true) { Nav.go(Place.Coach) }; Press(tr("Explorar"), Modifier.weight(1f), Look.SOFT, I.compass, small = true) { Nav.go(Place.Explore) } }
    }
}

@Composable
private fun Recovery(h: History) {
    val f = (System.currentTimeMillis() / 3_600_000).let { hour -> remember(h, hour) { h.freshness(hour * 3_600_000) } }
    val tired = f.entries.filter { it.value < .8 }.sortedBy { it.value }
    Box2 {
        T(tr("Recuperación"), 16.sp, bold = true); Gap(4.dp)
        for ((m, v) in tired.take(6)) Meter(m.es, v, 1.0, "${Math.round(v * 100)} %", color = if (v < .4) C.accent else if (v < .7) C.warm else C.done)
        val ready = listOf(Muscle.CHEST, Muscle.SHOULDERS, Muscle.LATS, Muscle.QUADS, Muscle.HAMS, Muscle.GLUTES, Muscle.BICEPS, Muscle.TRICEPS).filter { (f[it] ?: 1.0) >= .8 }
        if (tired.isEmpty()) Dim(tr("Todo descansado.")) else if (ready.isNotEmpty()) { Gap(6.dp); Dim(tr("Descansados: {0}.", ready.joinToString { it.es.lowercase() })) }
    }
}

/** The seven days, the goal and the streak. */
@Composable
private fun Week(h: History, today: LocalDate) = Box2(onClick = { Nav.go(Place.Days) }) {
    val goal = Store.settings.weeklyGoal
    val done = h.daysInWeek(today)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Ring(done / goal.toFloat(), 76.dp, color = if (done >= goal) C.done else C.accent) { T("$done/$goal", 18.sp, bold = true) }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            T(if (done >= goal) tr("¡Objetivo cumplido!") else if (goal - done == 1) tr("Te falta 1 día") else tr("Te faltan {0} días", goal - done), 17.sp, bold = true)
            val s = remember(h, today, goal) { h.streak(today, goal) }
            if (s == 0) Dim(tr("Cumple tu objetivo semanal y empieza tu racha")) else Row(verticalAlignment = Alignment.CenterVertically) { Icon(I.flame, null, Modifier.size(16.dp), tint = C.accent); Dim(if (s == 1) tr("1 semana de racha") else tr("{0} semanas de racha", s), Modifier.padding(start = 6.dp)) }
        }
    }
    Gap(14.dp)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        val first = h.weekStart(today)
        for (n in 0..6) { val d = first.plusDays(n.toLong()); val on = h.on(d).isNotEmpty()
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                T(WEEK[d.dayOfWeek.value - 1].toString(), 12.sp, if (d == today) C.text else C.faint, d == today); Gap(5.dp)
                Box(Modifier.size(34.dp).clip(CircleShape).background(if (on) C.accent else C.high).let { if (d == today && !on) it.border(1.5.dp, C.accent, CircleShape) else it }, Alignment.Center) { if (on) Icon(I.check, tr("Entrenado"), Modifier.size(18.dp), tint = C.onAccent) else T("${d.dayOfMonth}", 13.sp, if (d > today) C.faint else C.dim) }
            }
        }
    }
}
