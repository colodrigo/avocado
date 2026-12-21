package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Store
import com.nutrigym.training.Goal
import com.nutrigym.training.GoalKind
import com.nutrigym.training.Goals
import com.nutrigym.training.Mark
import com.nutrigym.training.Measure
import com.nutrigym.training.Step
import com.nutrigym.training.Units
import com.nutrigym.training.grouped
import com.nutrigym.training.short
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private fun iconOf(k: GoalKind): ImageVector = when (k) { GoalKind.BEST_REPS -> I.flame; GoalKind.BEST_KG -> I.gym; GoalKind.TOTAL_REPS -> I.plates; GoalKind.WORKOUTS -> I.calendar; GoalKind.MEASURE -> I.ruler; GoalKind.COUNT -> I.chart; GoalKind.STEPS -> I.note }
private fun weighs(g: Goal) = g.kind == GoalKind.BEST_KG || g.kind == GoalKind.MEASURE && g.measure == Measure.WEIGHT
private fun unitOf(g: Goal) = when { weighs(g) -> unit; g.kind == GoalKind.BEST_REPS || g.kind == GoalKind.TOTAL_REPS -> "reps"; g.kind == GoalKind.WORKOUTS -> tr("entrenos"); g.kind == GoalKind.MEASURE -> g.measure?.unit.orEmpty(); g.kind == GoalKind.STEPS -> tr("pasos"); else -> g.unit }
private fun bare(g: Goal, v: Double) = (if (weighs(g)) Units.shown(v, pounds) else v).let { if (it >= 1000) grouped(it) else short(it, 1) }
private fun say(g: Goal, v: Double) = "${bare(g, v)} ${unitOf(g)}".trim()

/** "35 de 100 reps"; with a measure, where it is and where it goes: "80 → 75 kg". */
private fun both(g: Goal, now: Double) = bare(g, now) + (if (g.kind == GoalKind.MEASURE) " → " else tr(" de ")) + say(g, Goals.target(g))

/** A challenge with how it goes now. */
private class Look2(val goal: Goal, val line: List<Pair<Long, Double>>) { val now = Goals.now(goal, line); val part = Goals.part(goal, now).toFloat(); val done get() = part >= 1f }
@Composable private fun look(g: Goal): Look2 { val h = Store.history; val b = Store.body; return remember(g, h, b) { Look2(g, Goals.line(g, h, b)) } }

private fun pace(l: Look2, today: LocalDate): String? {
    val end = l.goal.until?.let(LocalDate::parse) ?: return null
    if (l.done) return null
    val left = ChronoUnit.DAYS.between(today, end)
    if (left < 0) return tr("El plazo acabó el {0}", day(end))
    val days = when (left) { 0L -> tr("Acaba hoy"); 1L -> tr("Queda 1 día"); else -> tr("Quedan {0} días", left) }
    val w = Goals.weekly(l.goal, l.now, today) ?: return days
    return days + if (l.goal.kind == GoalKind.STEPS || left < 7) "" else tr(" · {0}{1} por semana", if (w > 0) "+" else "−", say(l.goal, kotlin.math.abs(w)))
}

@Composable
fun GoalsScreen() {
    var making by remember { mutableStateOf<Goal?>(null) }
    var kinds by remember { mutableStateOf(false) }
    Page(tr("Retos y proyectos"), Nav::back, bottom = { Press(tr("Nuevo reto o proyecto"), Modifier.fillMaxWidth(), icon = I.add) { kinds = true } }) {
        Scroll(end = 20.dp) {
            item {
                if (Store.goals.isEmpty()) {
                    Nothing(I.target, tr("Ponte un reto"), tr("100 flexiones seguidas, tu peso en press de banca, 50 entrenos… Los de entreno y medidas avanzan solos con lo que apuntas."))
                    Title("Ideas")
                    for ((t, g) in IDEAS) Line(t, g.kind.es, icon = iconOf(g.kind), onClick = { making = g.copy(id = Store.newId(), title = t) })
                }
                val all = Store.goals.map { look(it) }
                for (l in all.filter { !it.done }) GoalCard(l, Modifier.padding(bottom = 12.dp))
                if (all.any { it.done }) { Title(tr("Conseguidos")); for (l in all.filter { it.done }) GoalCard(l, Modifier.padding(bottom = 12.dp)) }
            }
        }
    }
    if (kinds) Sheet({ kinds = false }, tr("Qué quieres conseguir")) { for (k in GoalKind.entries) Line(k.es, k.text, icon = iconOf(k), onClick = { kinds = false; making = Goal(Store.newId(), "", k) }) }
    making?.let { GoalSheet(it) { making = null } }
}
private val IDEAS get() = listOf(
    tr("100 flexiones seguidas") to Goal("", "", GoalKind.BEST_REPS, 100.0, exercise = "pushup"), tr("10 dominadas seguidas") to Goal("", "", GoalKind.BEST_REPS, 10.0, exercise = "pullup"),
    (if (pounds) tr("225 lb en press de banca") to Goal("", "", GoalKind.BEST_KG, 225 / 2.20462, exercise = "bench") else tr("100 kg en press de banca") to Goal("", "", GoalKind.BEST_KG, 100.0, exercise = "bench")), tr("50 entrenos") to Goal("", "", GoalKind.WORKOUTS, 50.0),
)

@Composable
private fun GoalCard(l: Look2, modifier: Modifier = Modifier) = Box2(modifier, onClick = { Nav.go(Place.OneGoal(l.goal.id)) }) { GoalRow(l) }

@Composable
private fun GoalRow(l: Look2) = Row(verticalAlignment = Alignment.CenterVertically) {
    val g = l.goal
    Ring(l.part, 54.dp, 5.dp, if (l.done) C.done else C.accent) { if (l.done) Icon(I.check, tr("Conseguido"), Modifier.size(24.dp), tint = C.done) else Firm { T("${(l.part * 100).toInt()} %", 12.5.sp, bold = true, tab = true) } }
    Column(Modifier.weight(1f).padding(start = 14.dp)) {
        T(g.title, 16.sp, bold = true, lines = 2)
        Dim(if (l.done) tr("¡Conseguido!") else both(g, l.now), lines = 1)
        pace(l, LocalDate.now())?.let { Dim(it, lines = 1) }
    }
}

/** For Inicio: the three that are going on. */
@Composable
fun GoalsCard() = Box2(onClick = { Nav.go(Place.Goals) }) {
    T(tr("Retos y proyectos"), 16.sp, bold = true)
    val l = Store.goals.map { look(it) }.filter { !it.done }.take(3)
    if (l.isEmpty()) { Gap(4.dp); Dim(if (Store.goals.isEmpty()) tr("Ponte un reto y verás aquí cómo avanzas.") else tr("¡Todos conseguidos! Toca para ponerte otro.")) }
    for (x in l) Box(Modifier.fillMaxWidth().tap { Nav.go(Place.OneGoal(x.goal.id)) }.padding(top = 12.dp)) { GoalRow(x) }
}

@Composable
fun GoalScreen(id: String) {
    val g = Store.goals.firstOrNull { it.id == id }
    if (g == null) { LaunchedEffect(Unit) { Nav.back() }; return }
    val l = look(g)
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf(false) }
    val best = g.kind == GoalKind.BEST_REPS || g.kind == GoalKind.BEST_KG
    // What is counted by itself can also be written: push-ups done at home, without opening a workout.
    val byHand = g.kind == GoalKind.COUNT || best || g.kind == GoalKind.TOTAL_REPS
    Page(g.title, Nav::back, actions = { Tool(I.more, tr("Opciones del reto")) { menu = true } }, bottom = if (!byHand) null else ({ Press(if (best) tr("Apuntar una marca") else tr("Apuntar avance"), Modifier.fillMaxWidth(), icon = I.add) { adding = true } })) {
        Scroll(end = 40.dp) {
            item {
                Box2 {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Gap(6.dp)
                        Ring(l.part, 170.dp, 14.dp, if (l.done) C.done else C.accent) { Column(horizontalAlignment = Alignment.CenterHorizontally) { T("${(l.part * 100).toInt()} %", 36.sp, bold = true, tab = true); Dim(both(g, l.now)) } }
                        Gap(14.dp)
                        if (l.done) T(tr("¡Conseguido!"), 20.sp, C.done, true) else T(tr("Te faltan {0}", say(g, kotlin.math.abs(Goals.target(g) - l.now))), 18.sp, bold = true)
                        pace(l, LocalDate.now())?.let { Gap(2.dp); Dim(it) }
                    }
                }
                if (g.notes.isNotEmpty()) { Gap(12.dp); Box2 { T(g.notes, 15.sp) } }
                if (g.kind == GoalKind.STEPS) {
                    Title(tr("Pasos"))
                    g.steps.forEachIndexed { n, s -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Store.saveGoal(g.copy(steps = g.steps.mapIndexed { i, x -> if (i == n) x.copy(done = !x.done) else x })) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(if (s.done) C.done else Color.Transparent).border(1.5.dp, if (s.done) C.done else C.faint, CircleShape), Alignment.Center) { if (s.done) Icon(I.check, tr("Hecho"), Modifier.size(17.dp), tint = Color.Black) }
                        T(s.text, 16.sp, if (s.done) C.faint else C.text, modifier = Modifier.weight(1f).padding(horizontal = 14.dp)); Tool(I.close, tr("Quitar {0}", s.text), size = 17.dp, tint = C.faint) { Store.saveGoal(g.copy(steps = g.steps.filterIndexed { i, _ -> i != n })); Snack.show(tr("Paso quitado"), tr("Deshacer")) { Store.saveGoal(g) } }
                    } }
                    Gap(8.dp); Press(tr("Añadir paso"), Modifier.fillMaxWidth(), Look.SOFT, I.add, small = true) { step = true }
                } else if (l.line.isNotEmpty()) { Title(tr("Progreso")); Box2 { Curve(l.line.map { (t, v) -> t to if (weighs(g)) Units.shown(v, pounds) else v }, ::dayYear) { "${short(it, 1)} ${unitOf(g)}" } } }
                else { Gap(12.dp); Tip(if (g.kind == GoalKind.COUNT) tr("Apunta cada avance y aquí verás la curva.") else if (g.kind == GoalKind.MEASURE) tr("Avanza cada vez que te midas.") else tr("Avanza solo con los entrenos que apuntes."), C.dim) }
                g.exercise?.let { e -> Gap(8.dp); ExerciseRow(Store.exercise(e)) { Nav.go(Place.Info(e)) } }
                if (g.log.isNotEmpty()) { Title(tr("Apuntado a mano")); for (m in g.log.sortedByDescending { it.at }) Row(verticalAlignment = Alignment.CenterVertically) { T(fullDate(m.at), 15.sp, modifier = Modifier.weight(1f)); T(say(g, m.value), 15.sp, bold = true); Tool(I.close, tr("Quitar"), size = 17.dp, tint = C.faint) { Store.saveGoal(g.copy(log = g.log - m)); Snack.show(tr("Quitado"), tr("Deshacer")) { Store.saveGoal(g) } } } }
            }
        }
    }
    if (menu) Menu(g.title, listOf(Option(tr("Editar"), I.pen) { editing = true }, Option(tr("Borrar"), I.bin, true) { Store.deleteGoal(g.id); Snack.show(tr("Reto borrado"), tr("Deshacer")) { Store.saveGoal(g) } })) { menu = false }
    if (editing) GoalSheet(g) { editing = false }
    if (step) WriteSheet(tr("Nuevo paso"), "", tr("Qué hay que hacer"), button = tr("Añadir"), onClose = { step = false }) { t -> if (t.isNotEmpty()) Store.saveGoal(g.copy(steps = g.steps + Step(t))) }
    if (adding) Sheet({ adding = false }, if (best) tr("Tu marca de hoy") else tr("Cuánto has hecho")) {
        var text by remember { mutableStateOf("") }; val v = number(text)
        Row(verticalAlignment = Alignment.CenterVertically) { Field(text, "0", Modifier.weight(1f), 24.sp, true, number = true, color = C.high) { text = digits(it, 7) }; T("  ${unitOf(g)}", 18.sp, C.dim) }
        if (!best && g.kind != GoalKind.COUNT) { Gap(8.dp); Dim(tr("Solo lo que no esté en tus entrenos: lo de los entrenos ya se cuenta.")) }
        Gap(14.dp); Press(tr("Guardar"), Modifier.fillMaxWidth(), enabled = v != null && v > 0) {
            val x = g.copy(log = g.log + Mark(System.currentTimeMillis(), if (weighs(g)) Units.stored(v!!, pounds) else v!!)); val after = Goals.line(x, Store.history, Store.body)
            Store.saveGoal(x); adding = false
            if (!l.done && Goals.part(x, Goals.now(x, after)) >= 1) Snack.show(tr("¡Reto conseguido!"), good = true)
        }
    }
}

/** To make one or change it. What is asked depends on the kind. */
@Composable
private fun GoalSheet(first: Goal, onClose: () -> Unit) {
    val isNew = Store.goals.none { it.id == first.id }
    val k = first.kind
    var title by remember { mutableStateOf(first.title) }; var notes by remember { mutableStateOf(first.notes) }
    var target by remember { mutableStateOf(if (first.target > 0) short(if (weighs(first)) Units.shown(first.target, pounds) else first.target, 1) else "") }
    var exercise by remember { mutableStateOf(first.exercise) }; var measure by remember { mutableStateOf(first.measure ?: Measure.WEIGHT) }; var word by remember { mutableStateOf(first.unit) }
    var until by remember { mutableStateOf(first.until) }; var steps by remember { mutableStateOf(first.steps.joinToString("\n") { it.text }) }
    var picking by remember { mutableStateOf(false) }; var dating by remember { mutableStateOf(false) }
    val needs = k == GoalKind.BEST_REPS || k == GoalKind.BEST_KG || k == GoalKind.TOTAL_REPS
    Sheet(onClose, if (isNew) k.es else tr("Cambiar reto")) {
        if (k == GoalKind.MEASURE) { Line(tr("Qué medida"), value = measure.es, icon = I.ruler, onClick = { picking = true }) }
        // The list of exercises is a sheet too: going to its screen would lose what is written here.
        if (needs) Line(tr("Ejercicio"), value = exercise?.let { Store.exercise(it).name } ?: tr("Elegir"), icon = I.gym, onClick = { picking = true })
        if (k != GoalKind.STEPS) {
            Gap(6.dp); Row(verticalAlignment = Alignment.CenterVertically) { T(tr("Meta"), 16.sp, modifier = Modifier.weight(1f)); Field(target, "0", Modifier.width(120.dp), 20.sp, true, number = true, color = C.high) { target = digits(it, 7) }; if (k != GoalKind.COUNT) T("  ${unitOf(first.copy(measure = measure))}", 15.sp, C.dim) }
            if (k == GoalKind.COUNT) { Gap(8.dp); Field(word, tr("De qué: km, libros, días…"), Modifier.fillMaxWidth(), color = C.high) { word = it } }
        }
        Gap(8.dp); Field(title, if (k == GoalKind.STEPS) tr("Nombre del proyecto") else tr("Nombre (opcional)"), Modifier.fillMaxWidth(), color = C.high) { title = it }
        if (k == GoalKind.STEPS && isNew) { Gap(8.dp); Field(steps, tr("Los pasos, uno por línea"), Modifier.fillMaxWidth(), lines = 8, color = C.high) { steps = it } }
        Gap(8.dp); Field(notes, tr("Notas (opcional)"), Modifier.fillMaxWidth(), lines = 4, color = C.high) { notes = it }
        Line(tr("Fecha límite"), value = until?.let { day(LocalDate.parse(it)) + " " + LocalDate.parse(it).year } ?: tr("Sin fecha"), icon = I.calendar, onClick = { dating = true })
        if (until != null) Link(tr("Quitar la fecha")) { until = null }
        Gap(14.dp)
        val v = number(target) ?: 0.0
        val ok = if (k == GoalKind.STEPS) title.isNotBlank() else v > 0 && (!needs || exercise != null)
        Press(if (isNew) tr("Empezar") else tr("Guardar"), Modifier.fillMaxWidth(), enabled = ok) {
            val g0 = first.copy(exercise = exercise, measure = if (k == GoalKind.MEASURE) measure else null, unit = word.trim())
            val to = if (weighs(g0)) Units.stored(v, pounds) else v
            val from = if (k != GoalKind.MEASURE) 0.0 else if (isNew || first.measure != measure) Store.body.firstNotNullOfOrNull { it.values[measure] } ?: to else first.from
            val auto = when (k) { GoalKind.BEST_REPS -> tr("{0} de {1}", say(g0, to), Store.exercise(exercise!!).name.lowercase()); GoalKind.TOTAL_REPS -> tr("{0} de {1}", say(g0, to), Store.exercise(exercise!!).name.lowercase()); GoalKind.BEST_KG -> tr("{0} en {1}", say(g0, to), Store.exercise(exercise!!).name.lowercase()); GoalKind.MEASURE -> "${measure.es}: ${say(g0, to)}"; else -> say(g0, to).cap() }
            Store.saveGoal(g0.copy(title = title.trim().ifEmpty { auto }, target = to, from = from, start = if (isNew) System.currentTimeMillis() else first.start, until = until, notes = notes.trim(), steps = if (k == GoalKind.STEPS && isNew) steps.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { Step(it) } else first.steps))
            onClose()
            if (k == GoalKind.MEASURE && Store.body.none { measure in it.values }) Snack.show(tr("Apunta tu {0} para empezar a contar", measure.es.lowercase()), tr("Ir")) { Nav.go(Place.Measuring(listOf(measure))) }
        }
    }
    if (picking && k == GoalKind.MEASURE) Menu(tr("Qué medida"), (listOf(Measure.FAT) + TRACKABLE).map { m -> Option(m.es, I.ruler) { measure = m } }) { picking = false }
    if (picking && needs) Sheet({ picking = false }, tr("Ejercicio")) {
        var words by remember { mutableStateOf("") }
        Field(words, tr("Buscar"), Modifier.fillMaxWidth(), icon = I.search, color = C.high) { words = it }; Gap(8.dp)
        val l = remember(words) { val p = com.nutrigym.training.Library.plain(words.trim()); Store.exercises.filter { e -> (if (k == GoalKind.BEST_KG) e.kind.kg else e.kind.reps) && p in com.nutrigym.training.Library.plain(e.name) }.sortedWith(compareByDescending<com.nutrigym.training.Exercise> { Store.history.of(it.id).size }.thenBy { it.tier }).take(30) }
        for (e in l) ExerciseRow(e) { exercise = e.id; picking = false }
        if (l.isEmpty()) Centre(tr("Ninguno con ese nombre."))
    }
    if (dating) DateDialog(at(until?.let(LocalDate::parse) ?: LocalDate.now().plusMonths(1), LocalTime.NOON), { dating = false }, future = true) { until = it.toString() }
}