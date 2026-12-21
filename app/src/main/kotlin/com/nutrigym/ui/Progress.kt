package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Files
import com.nutrigym.Store
import com.nutrigym.training.Body
import com.nutrigym.training.History
import com.nutrigym.training.Library
import com.nutrigym.training.Measure
import com.nutrigym.training.Muscle
import com.nutrigym.training.Units
import com.nutrigym.training.Workout
import com.nutrigym.training.grouped
import com.nutrigym.training.round
import com.nutrigym.training.short
import com.nutrigym.training.span
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

private enum class What(private val es0: String) { TIME("Duración"), VOLUME("Volumen"), SETS("Series"), DAYS("Entrenos"), KCAL("Calorías"), PROTEIN("Proteína"); val es get() = tr(es0); val food get() = this == KCAL || this == PROTEIN }

@Composable
fun ProgressTab() {
    val h = Store.history
    var words by rememberSaveable { mutableStateOf("") }
    val list = remember(h, words) { val x = Library.plain(words.trim()); if (x.isEmpty()) h.workouts else h.workouts.filter { w -> x in Library.plain(w.title + " " + w.notes + " " + fullDate(w.start) + " " + Store.names(w.items)) } }
    Page(tr("Progreso"), actions = { Tool(I.calendar, tr("Calendario")) { Nav.go(Place.Days) }; Tool(I.gear, tr("Ajustes")) { Nav.go(Place.Options) } }) {
        Scroll {
            item("chart") { Weekly(h) }
            item("links") {
                Gap(6.dp)
                Line(tr("Estadísticas"), tr("Músculos, comparaciones, calorías y gasto real"), icon = I.chart, onClick = { Nav.go(Place.Stats()) })
                Line(tr("Tu estado"), tr("Grasa corporal, gasto basal y otros indicadores"), icon = I.heart, onClick = { Nav.go(Place.Health) })
                Line(tr("Retos y proyectos"), Store.goals.size.let { if (it == 0) tr("Ponte una meta y mira cómo avanzas") else if (it == 1) tr("1 en marcha o conseguido") else tr("{0} en marcha o conseguidos", it) }, icon = I.target, onClick = { Nav.go(Place.Goals) })
                Line(tr("Calendario"), tr("Entrenos, comidas y medidas de cada día"), icon = I.calendar, onClick = { Nav.go(Place.Days) })
                Line(tr("Ejercicios"), tr("Tus marcas, la técnica y el historial de cada uno"), icon = I.gym, onClick = { Nav.go(Place.Exercises) })
                Line(tr("Medidas y fotos"), Store.body.firstNotNullOfOrNull { it.values[Measure.WEIGHT] }?.let { tr("Peso: {0}", kilos(round(it, .1))) } ?: tr("Peso, contornos y fotos de progreso"), icon = I.ruler, onClick = { Nav.go(Place.Bodies) })
                Title(if (h.workouts.isEmpty()) tr("Historial") else tr("Historial · {0}", h.workouts.size))
                if (h.workouts.isEmpty()) Nothing(I.history, tr("Aquí irán tus entrenos"), tr("Termina el primero y empezarás a ver tu progreso. También puedes apuntar entrenos pasados desde el calendario."))
                if (h.workouts.size > 8) { Field(words, tr("Buscar por rutina, ejercicio o mes"), Modifier.fillMaxWidth(), icon = I.search) { words = it }; Gap(10.dp) }
                if (h.workouts.isNotEmpty() && list.isEmpty()) Centre(tr("Ningún entreno con eso."))
            }
            items(list, { it.id }, { 1 }) { w -> WorkoutCard(w, h.summary(w.id), Modifier.padding(bottom = 12.dp)) }
        }
    }
}

@Composable
private fun Weekly(h: History) {
    var what by rememberSaveable { mutableStateOf(What.TIME) }
    var range by rememberSaveable { mutableIntStateOf(13) }
    val today = LocalDate.now()
    fun of(l: List<Workout>) = h.total(l).let { t -> when (what) { What.TIME -> t.seconds / 3600.0; What.VOLUME -> Units.shown(t.volume, pounds); What.SETS -> t.sets.toDouble(); else -> t.workouts.toDouble() } }
    // Food goes by the mean of the days that were noted.
    // Never what is written for days to come. Today, half eaten, only when nothing else of the bar is written down.
    fun ate(from: LocalDate, to: LocalDate): Double {
        fun mean(last: LocalDate): Double? { var sum = 0.0; var n = 0; var d = from; while (d < to && d <= last) { Store.diary[d.toString()]?.total?.let { sum += if (what == What.KCAL) it.kcal else it.protein; n++ }; d = d.plusDays(1) }; return if (n == 0) null else sum / n }
        return mean(today.minusDays(1)) ?: mean(today) ?: 0.0
    }
    val goal = when (what) { What.DAYS -> Store.settings.weeklyGoal.toDouble(); What.KCAL -> Store.settings.diet?.kcal?.toDouble(); What.PROTEIN -> Store.settings.diet?.protein?.toDouble(); else -> null }
    fun side(v: Double) = short(v, 1) + if (what == What.TIME && v > 0) " h" else ""
    fun say(v: Double) = when (what) { What.TIME -> span((v * 3600).toLong()).let { if (v == 0.0) "0 min" else it }; What.VOLUME -> "${grouped(v)} $unit"; What.SETS -> tr("{0} series", v.toInt()); What.KCAL -> tr("{0} kcal al día", kcal(v)); What.PROTEIN -> tr("{0} g al día", v.toInt()); What.DAYS -> if (v == 1.0) tr("1 entreno") else tr("{0} entrenos", v.toInt()) }
    Box2 {
        // A long time is seen better by months than in a hundred thin bars.
        if (range == 13) {
            val l = remember(h, what, pounds, today, Store.diary) { h.byWeek(today, 13, ::of).map { (d, v) -> d to if (what.food) ate(d, d.plusDays(7)) else v } }
            Bars(l.map { it.second }, l.mapIndexed { n, (d, _) -> if (n == l.lastIndex) tr("Esta semana") else tr("Semana del {0}", day(d)) }, l.mapIndexed { n, (d, _) -> if (n % 4 == 0) day(d) else null }, goal = goal, value = ::say, axis = ::side)
        } else {
            val count = if (range == 12) 12 else ((h.weeksSinceStart(today) / 4.35).toInt() + 1).coerceIn(12, 60)
            val l = remember(h, what, pounds, count, today, Store.diary) { h.byMonth(YearMonth.from(today), count, ::of).map { (m, v) -> m to if (what.food) ate(m.atDay(1), m.plusMonths(1).atDay(1)) else v } }
            Bars(l.map { it.second }, l.map { MONTH.format(it.first).cap() }, l.mapIndexed { n, (m, _) -> if (count <= 12) MONTH.format(m).take(1).uppercase() else if (m.monthValue == 1) "${m.year}" else null }, value = ::say, axis = ::side)
        }
        Gap(12.dp)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { for (w in What.entries) Chip(w.es, w == what) { what = w } }
        Gap(8.dp)
        Pick(listOf(13 to tr("3 meses"), 12 to tr("1 año"), 0 to tr("Todo")), range) { range = it }
    }
}

// --- Statistics

private val GROUPS get() = listOf(tr("Pecho") to listOf(Muscle.CHEST), tr("Espalda") to listOf(Muscle.LATS, Muscle.UPPER_BACK, Muscle.TRAPS, Muscle.LOWER_BACK), tr("Hombros") to listOf(Muscle.SHOULDERS), tr("Brazos") to listOf(Muscle.BICEPS, Muscle.TRICEPS, Muscle.FOREARMS), tr("Abdomen") to listOf(Muscle.ABS), tr("Pierna") to listOf(Muscle.QUADS, Muscle.HAMS, Muscle.GLUTES, Muscle.CALVES, Muscle.ADDUCTORS, Muscle.ABDUCTORS))

@Composable
fun StatsScreen(first: Int = 0) {
    var part by rememberSaveable { mutableIntStateOf(first) }
    val h = Store.history
    val today = LocalDate.now()
    var days by rememberSaveable { mutableIntStateOf(7) }
    var of by remember { mutableStateOf<Muscle?>(null) }
    // 0: since the first of January, against the same days of the year before.
    val length = if (days == 0) today.dayOfYear else days
    val now = remember(h, days, today) { h.between(today.minusDays(length - 1L), today) }
    val before = remember(h, days, today) { if (days == 0) today.minusYears(1).let { h.between(it.withDayOfYear(1), it) } else h.between(today.minusDays(2L * days - 1), today.minusDays(days.toLong())) }
    Page(tr("Estadísticas"), Nav::back) {
        Column {
        Pick(listOf(0 to tr("Entreno"), 1 to tr("Nutrición")), part, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { part = it }
        if (part == 1) { FoodStats(); return@Column }
        if (h.workouts.isEmpty()) { Nothing(I.chart, tr("Sin datos todavía"), tr("Termina un entreno y vuelve.")); return@Column }
        Scroll(end = 40.dp) {
            item("range") { Pick(listOf(7 to tr("7 días"), 30 to tr("30 días"), 90 to tr("3 meses"), 365 to tr("1 año"), 0 to "${today.year}"), days) { days = it }; Gap(12.dp) }
            item("facts") {
                val a = h.total(now); val b = h.total(before)
                Box2 {
                    @Composable fun line(name: String, x: Double, y: Double, text: (Double) -> String) = Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(name, 15.sp, C.dim, modifier = Modifier.weight(1f)); T(text(x), 17.sp, bold = true, tab = true)
                        val d = if (y == 0.0) null else Math.round((x / y - 1) * 100)
                        T(if (d == null) tr("nuevo").takeIf { x > 0 } ?: "–" else if (d > 0) "▲ $d %" else if (d < 0) "▼ ${-d} %" else tr("igual"), 13.5.sp, if (d == null || d == 0L) C.faint else if (d > 0) C.done else C.warm, modifier = Modifier.width(76.dp), align = TextAlign.End, tab = true)
                    }
                    line(tr("Entrenos"), a.workouts.toDouble(), b.workouts.toDouble()) { "${it.toInt()}" }
                    line(tr("Tiempo"), a.seconds.toDouble(), b.seconds.toDouble()) { span(it.toLong()) }
                    line(tr("Volumen"), a.volume, b.volume) { tons(it) }
                    line(tr("Series"), a.sets.toDouble(), b.sets.toDouble()) { "${it.toInt()}" }
                    line(tr("Récords"), a.records.toDouble(), b.records.toDouble()) { "${it.toInt()}" }
                    Gap(4.dp); Dim(if (days == 0) tr("Comparado con los mismos días del año pasado.") else tr("Comparado con los {0} anteriores.", if (days == 365) tr("12 meses") else tr("{0} días", days)))
                }
            }
            item("muscles") {
                val m = remember(now) { h.muscles(now) }; val old = remember(before) { h.muscles(before) }
                val weeks = (length / 7.0).coerceAtLeast(1.0)
                Title(tr("Músculos trabajados"))
                Box2 { BodyMap(m, names = true) { of = it }; Gap(6.dp); Dim(tr("Series de este periodo: más rojo, más series. Las secundarias cuentan media. Toca un músculo para ver de dónde salen.")) }
                Title(tr("Series por músculo y semana"))
                Box2 {
                    val top = maxOf(22.0, (m.values.maxOrNull() ?: 0.0) / weeks, (old.values.maxOrNull() ?: 0.0) / weeks)
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Key(C.accent, tr("Ahora")); Key(C.faint, tr("Antes")); Key(C.text.copy(alpha = .2f), tr("10 a 20")) }; Gap(8.dp)
                    for (x in Muscle.BODY.sortedByDescending { m[it] ?: 0.0 }) { val v = (m[x] ?: 0.0) / weeks; val o = (old[x] ?: 0.0) / weeks; if (v > 0 || o > 0) Meter(x.es, v, top, short(v, 1), o, 10.0..20.0) { of = x } }
                    Gap(6.dp); Dim(tr("Para ganar músculo suelen bastar entre 10 y 20 series por semana."))
                }
                Title(tr("Equilibrio"))
                Box2 {
                    val sum = m.values.sum().coerceAtLeast(.01); val osum = old.values.sum().coerceAtLeast(.01)
                    for ((name, l) in GROUPS) { val v = l.sumOf { m[it] ?: 0.0 } / sum; Meter(name, v, .6, "${Math.round(v * 100)} %", l.sumOf { old[it] ?: 0.0 } / osum) }
                }
            }
            item("most") {
                val l = remember(now) { now.flatMap { w -> w.items.map { it.exercise }.distinct() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(10) }
                if (l.isNotEmpty()) { Title(tr("Ejercicios más hechos")); for ((id, n) in l) { val e = Store.exercise(id); ExerciseRow(e, end = { T(if (n == 1) tr("1 vez") else tr("{0} veces", n), 14.sp, C.dim) }) { Nav.go(Place.Info(id)) } } }
            }
            item("months") {
                Title(tr("Informes mensuales"))
                val l = remember(h) { h.workouts.map { YearMonth.from(date(it.start)) }.distinct().take(12) }
                for (m in l) Line(MONTH.format(m).cap(), value = h.workouts.count { YearMonth.from(date(it.start)) == m }.let { if (it == 1) tr("1 entreno") else tr("{0} entrenos", it) }, onClick = { Nav.go(Place.Month(m)) })
            }
        }
        }
    }
    of?.let { MuscleSheet(it, now) { of = null } }
}

/** The exercises behind the number of a muscle. */
@Composable
private fun MuscleSheet(m: Muscle, l: List<Workout>, onClose: () -> Unit) = Sheet(onClose, m.es) {
    val sets = remember(m, l) {
        l.flatMap { it.items }.filter { i -> Store.exercise(i.exercise).let { it.main == m || m in it.also } }.groupBy { it.exercise }
            .map { (id, x) -> id to Store.history.muscles(listOf(Workout("", "", 0, items = x)))[m].let { it ?: 0.0 } }.filter { it.second > 0 }.sortedByDescending { it.second }
    }
    if (sets.isEmpty()) Dim(tr("En este tiempo no lo has trabajado."), size = 15.sp)
    for ((id, n) in sets) { val e = Store.exercise(id); ExerciseRow(e, if (e.main == m) tr("Músculo principal") else tr("Secundario: cada serie cuenta media"), { T(if (n == 1.0) tr("1 serie") else tr("{0} series", short(n, 1)), 14.sp, C.dim) }) { onClose(); Nav.go(Place.Info(id)) } }
}

@Composable
fun MonthScreen(m: YearMonth) {
    val h = Store.history
    val l = remember(h, m) { h.between(m.atDay(1), m.atEndOfMonth()) }
    val old = remember(h, m) { m.minusMonths(1).let { h.between(it.atDay(1), it.atEndOfMonth()) } }
    val t = h.total(l); val o = h.total(old)
    Page(MONTH.format(m).cap(), Nav::back) {
        Scroll(end = 40.dp) {
            item {
                Box2(color = C.soft) {
                    T(if (t.workouts == 1) tr("1 entreno") else tr("{0} entrenos", t.workouts), 32.sp, bold = true)
                    Dim(when { o.workouts == 0 -> tr("Tu primer mes, o vuelves tras un descanso"); t.workouts > o.workouts -> tr("{0} más que el mes anterior", t.workouts - o.workouts); t.workouts < o.workouts -> tr("{0} menos que el mes anterior", o.workouts - t.workouts); else -> tr("Los mismos que el mes anterior") }, size = 15.sp)
                    Gap(14.dp); Row { Fact(span(t.seconds), tr("Tiempo"), Modifier.weight(1f)); Fact(tons(t.volume), tr("Volumen"), Modifier.weight(1f)); Fact("${t.records}", tr("Récords"), Modifier.weight(.8f), if (t.records > 0) C.warm else C.text) }
                }
                Gap(12.dp); Box2 { MonthGrid(m, h, LocalDate.now()) { d -> Nav.go(Place.OnDay(d)) } }
                Title(tr("Músculos")); Box2 { val x = remember(l) { h.muscles(l) }; BodyMap(x, names = true) }
                val r = remember(l) { l.flatMap { w -> h.summary(w.id)?.records.orEmpty() }.groupBy { it.exercise to it.best }.map { (_, v) -> v.maxBy { it.value } }.sortedBy { it.best }.take(12) }
                if (r.isNotEmpty()) { Title(tr("Récords")); Box2 { for (x in r) Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(Store.exercise(x.exercise).name, 15.sp, lines = 1); Dim(x.best.es) }; T(recordText(x.best, x.value), 16.sp, bold = true) } } }
                Title(tr("Entrenos"))
            }
            items(l, { it.id }) { w -> WorkoutCard(w, h.summary(w.id), Modifier.padding(bottom = 12.dp)) }
        }
    }
}

// --- Calendar

@Composable
private fun MonthGrid(m: YearMonth, h: History, today: LocalDate, onDay: (LocalDate) -> Unit) = Column {
    val first = h.weekStart(m.atDay(1))
    Row { for (n in 0..6) T(WEEK[first.plusDays(n.toLong()).dayOfWeek.value - 1].toString(), 12.sp, C.faint, modifier = Modifier.weight(1f), align = TextAlign.Center) }
    var d = first
    while (d <= m.atEndOfMonth()) {
        Row(Modifier.fillMaxWidth()) {
            for (n in 0..6) { val x = d.plusDays(n.toLong()); val inside = YearMonth.from(x) == m; val l = if (inside) h.on(x) else emptyList()
                Box(Modifier.weight(1f).padding(2.dp).height(42.dp).let { if (inside && x <= today) it.clip(CircleShape).clickable { onDay(x) } else it }, Alignment.Center) {
                    if (inside) Box(Modifier.size(38.dp).clip(CircleShape).background(if (l.isNotEmpty()) C.accent else Color.Transparent).let { if (x == today) it.border(1.5.dp, C.accent, CircleShape) else it }, Alignment.Center) { T("${x.dayOfMonth}", 15.sp, if (l.isNotEmpty()) C.onAccent else if (x > today) C.faint else C.text, l.isNotEmpty()) }
                    if (inside && Store.diary.containsKey(x.toString())) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)) { Spot(if (l.isNotEmpty()) C.onAccent else C.done, 5) }
                }
            }
        }
        d = d.plusWeeks(1)
    }
}

@Composable
fun DaysScreen() {
    val h = Store.history
    val today = LocalDate.now()
    var year by rememberSaveable { mutableStateOf(false) }
    val first = listOfNotNull(h.workouts.lastOrNull()?.let { YearMonth.from(date(it.start)) }, Store.diary.keys.minOrNull()?.let { YearMonth.from(LocalDate.parse(it)) }, YearMonth.from(today)).min()
    val months = remember(first, today) { generateSequence(YearMonth.from(today)) { it.minusMonths(1) }.takeWhile { it >= first.minusMonths(1) }.toList() }
    fun open(d: LocalDate) = Nav.go(Place.OnDay(d))
    Page(tr("Calendario"), Nav::back) {
        Scroll(end = 40.dp) {
            item {
                Box2 {
                    Row {
                        Fact(count(h.streak(today, Store.settings.weeklyGoal), tr("semana")), tr("Racha"), Modifier.weight(1f), C.accent); Fact(count(h.bestStreak(Store.settings.weeklyGoal), tr("semana")), tr("Mejor racha"), Modifier.weight(1f))
                        Fact(h.workouts.firstOrNull()?.let { java.time.temporal.ChronoUnit.DAYS.between(date(it.start), today).toInt().let { n -> when { n <= 0 -> tr("Hoy"); n == 1 -> tr("Ayer"); else -> tr("Hace {0} días", n) } } } ?: "–", tr("Último entreno"), Modifier.weight(1f))
                    }
                }
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(18.dp)) { Key(C.accent, tr("Entreno")); Key(C.done, tr("Comidas apuntadas")) }
                Gap(12.dp); Pick(listOf(false to tr("Meses"), true to tr("Años")), year) { year = it }; Gap(8.dp)
            }
            if (!year) items(months, { it.toString() }) { m ->
                Row(Modifier.padding(top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { T(MONTH.format(m).cap(), 18.sp, bold = true, modifier = Modifier.weight(1f)); Dim(h.between(m.atDay(1), m.atEndOfMonth()).size.let { if (it == 1) tr("1 entreno") else tr("{0} entrenos", it) }) }
                MonthGrid(m, h, today, ::open)
            } else items((today.year downTo first.year).toList(), { it }) { y ->
                Row(Modifier.padding(top = 14.dp, bottom = 10.dp)) { T("$y", 18.sp, bold = true, modifier = Modifier.weight(1f)); Dim(count(h.between(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31)).size, tr("entreno"))) }
                for (row in 0..2) Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(12.dp)) { for (n in 1..4) SmallMonth(YearMonth.of(y, row * 4 + n), h, today, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SmallMonth(m: YearMonth, h: History, today: LocalDate, modifier: Modifier) = Column(modifier) {
    Dim(MONTH.format(m).take(3).cap(), size = 12.sp); Gap(4.dp)
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().aspectRatio(7 / 6f)) {
        val s = size.width / 7; var d = h.weekStart(m.atDay(1)); var row = 0
        while (d <= m.atEndOfMonth()) { for (n in 0..6) { val x = d.plusDays(n.toLong()); if (YearMonth.from(x) == m) drawCircle(if (h.on(x).isNotEmpty()) C.accent else if (x > today) C.card else C.high, s * .38f, androidx.compose.ui.geometry.Offset(s * (n + .5f), s * (row + .5f))) }; row++; d = d.plusWeeks(1) }
    }
}

// --- Body

private fun unitOf(m: Measure) = if (m == Measure.WEIGHT) unit else m.unit
private fun shownBody(m: Measure, v: Double) = if (m == Measure.WEIGHT) round(Units.shown(v, pounds), .1) else v

@Composable
fun BodiesScreen() {
    var adding by remember { mutableStateOf<Body?>(null) }
    var pair by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    val l = Store.body
    Page(tr("Medidas y fotos"), Nav::back, bottom = { Press(tr("Medirme paso a paso"), Modifier.fillMaxWidth(), icon = I.ruler) { choosing = true }; Gap(8.dp); Press(tr("Apuntar medidas o una foto"), Modifier.fillMaxWidth(), Look.SOFT) { adding = Body(Store.newId(), System.currentTimeMillis()) } }) {
        Scroll(end = 20.dp) {
            item {
                val known = Measure.entries.filter { m -> l.any { m in it.values } }
                if (l.isEmpty()) Nothing(I.ruler, tr("Aún no hay medidas"), tr("Apunta tu peso, tus contornos o una foto. Se quedan solo en este móvil."))
                for (m in known) { val v = l.mapNotNull { it.values[m] }; val change = if (v.size > 1) v[0] - v[1] else null
                    Line(m.es, change?.let { c -> val x = shownBody(m, kotlin.math.abs(c)); if (x == 0.0) tr("Sin cambios") else tr("{0}{1} {2} desde la vez anterior", if (c > 0) "+" else "−", short(x, 1), unitOf(m)) }, "${short(shownBody(m, v[0]), 1)} ${unitOf(m)}", onClick = { Nav.go(Place.OneMeasure(m)) }) }
                val photos = l.filter { it.photo != null }
                if (photos.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Title(tr("Fotos"), Modifier.weight(1f)); if (photos.size > 1) Press(tr("Comparar"), look = Look.PLAIN, small = true) { pair = true } }
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) { for (b in photos) Column { Picture(b.photo!!, Modifier.width(120.dp).height(160.dp).tap { adding = b }, 400); Gap(4.dp); Dim(dayYear(b.at)) } }
                }
                if (l.isNotEmpty()) { Title(tr("Todas")); for (b in l) Line(fullDate(b.at), b.values.entries.joinToString(" · ") { (m, v) -> "${m.es} ${short(shownBody(m, v), 1)} ${unitOf(m)}" }.ifEmpty { tr("Foto") }, onClick = { adding = b }) }
            }
        }
    }
    adding?.let { BodySheet(it) { adding = null } }
    if (choosing) Sheet({ choosing = false }, tr("Qué te mides")) {
        val p = Store.settings.profile; var list by remember { mutableStateOf(p?.track?.takeIf { it.isNotEmpty() } ?: BASIC) }; var every by remember { mutableIntStateOf(p?.every ?: 14) }
        TrackPicker(list, every, { every = it }) { list = it }; Gap(18.dp)
        Press(tr("Empezar"), Modifier.fillMaxWidth(), enabled = list.isNotEmpty()) { Store.change { it.copy(profile = (it.profile ?: com.nutrigym.training.Profile()).copy(track = list, every = every)) }; choosing = false; Nav.go(Place.Measuring(list)) }
    }
    if (pair) PairSheet(l.filter { it.photo != null }) { pair = false }
}

@Composable
private fun PairSheet(l: List<Body>, onClose: () -> Unit) = Sheet(onClose, tr("Antes y después")) {
    var a by remember { mutableIntStateOf(l.lastIndex) }; var b by remember { mutableIntStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable fun side(n: Int, set: (Int) -> Unit, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Picture(l[n].photo!!, Modifier.fillMaxWidth().height(280.dp)); Gap(6.dp); Dim(dayYear(l[n].at)); l[n].values[Measure.WEIGHT]?.let { T(kilos(round(it, .1)), 15.sp, bold = true) }
            Row { Tool(I.back, tr("Anterior"), enabled = n < l.lastIndex) { set(n + 1) }; Tool(I.next, tr("Siguiente"), enabled = n > 0) { set(n - 1) } }
        }
        side(a, { a = it }, Modifier.weight(1f)); side(b, { b = it }, Modifier.weight(1f))
    }
}

@Composable
private fun BodySheet(first: Body, onClose: () -> Unit) {
    val c = LocalContext.current
    val isNew = Store.body.none { it.id == first.id }
    val typed = remember { mutableStateMapOf<Measure, String>().also { t -> for ((m, v) in first.values) t[m] = short(shownBody(m, v), 1) } }
    val open = remember { mutableStateListOf<Measure>().also { it += (listOf(Measure.WEIGHT) + first.values.keys + (if (isNew) Store.body.firstOrNull()?.values?.keys.orEmpty() else emptySet())).distinct() } }
    var at by remember { mutableLongStateOf(first.at) }
    var photo by remember { mutableStateOf(first.photo) }
    var dating by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) Files.keepPhoto(c, u) { n -> if (n != null) photo = n else Snack.show(tr("Esa foto no se puede abrir")) } }
    Sheet(onClose, if (isNew) tr("Apuntar medidas") else tr("Cambiar medidas")) {
        Line(tr("Fecha"), value = fullDate(at), icon = I.calendar, onClick = { dating = true })
        for (m in open) Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { T(m.es, 15.5.sp, modifier = Modifier.weight(1f)); Field(typed[m].orEmpty(), "–", Modifier.width(110.dp), number = true, color = C.high) { t -> typed[m] = t.filter { it.isDigit() || it in ",." }.take(6) }; T("  ${unitOf(m)}", 15.sp, C.dim, modifier = Modifier.width(36.dp)) }
        var more by remember { mutableStateOf(false) }
        if (open.size < Measure.entries.size) Link(if (more) tr("Menos medidas") else tr("Otra medida")) { more = !more }
        if (more) for (line in (Measure.entries - open.toSet()).chunked(2)) Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) { for (m in line) Chip(m.es, false, Modifier.weight(1f)) { open += m } }
        Gap(8.dp)
        if (photo != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Picture(photo!!, Modifier.width(110.dp).height(140.dp), 400); Press(tr("Quitar foto"), look = Look.SOFT, small = true) { photo = null } }
        else Press(tr("Añadir foto"), Modifier.fillMaxWidth(), Look.SOFT, I.photo) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        Gap(14.dp)
        Press(tr("Guardar"), Modifier.fillMaxWidth(), enabled = photo != null || typed.values.any { (number(it) ?: 0.0) > 0 }) {
            val v = typed.mapNotNull { (m, t) -> t.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { x -> m to if (m == Measure.WEIGHT) Units.stored(x, pounds) else x } }.toMap()
            Store.saveBody(first.copy(at = at, values = v, photo = photo))
            onClose()
        }
        if (!isNew) Press(tr("Borrar"), Modifier.fillMaxWidth().padding(top = 8.dp), Look.DANGER) { Store.deleteBody(first.id); onClose(); Snack.show(tr("Medidas borradas"), tr("Deshacer")) { Store.saveBody(first) } }
    }
    if (dating) DateDialog(at, { dating = false }) { at = at(it, LocalTime.now()) }
}

@Composable
fun MeasureScreen(m: Measure) {
    val l = Store.body.filter { m in it.values }
    var range by rememberSaveable { mutableIntStateOf(0) }
    val from = if (range == 0) 0L else System.currentTimeMillis() - range * History.DAY
    val points = l.filter { it.at >= from }.map { it.at to shownBody(m, it.values.getValue(m)) }.reversed()
    Page(m.es, Nav::back) {
        Scroll(end = 40.dp) {
            item {
                Box2 { if (points.isEmpty()) Centre(tr("Nada en este tiempo.")) else Curve(points, ::dayYear) { "${short(it, 1)} ${unitOf(m)}" }; Gap(12.dp); Pick(listOf(90 to tr("3 meses"), 365 to tr("1 año"), 0 to tr("Todo")), range) { range = it } }
                if (points.size > 1) { Gap(12.dp); Box2 { Row { val d = points.last().second - points.first().second; Fact("${if (d > 0) "+" else if (d < 0) "−" else ""}${short(kotlin.math.abs(d), 1)} ${unitOf(m)}", tr("Cambio"), Modifier.weight(1f)); Fact("${short(points.minOf { it.second }, 1)} ${unitOf(m)}", tr("Mínimo"), Modifier.weight(1f)); Fact("${short(points.maxOf { it.second }, 1)} ${unitOf(m)}", tr("Máximo"), Modifier.weight(1f)) } } }
                Title(tr("Historial")); for (b in l) Row(Modifier.padding(vertical = 8.dp)) { T(fullDate(b.at), 15.sp, modifier = Modifier.weight(1f)); T("${short(shownBody(m, b.values.getValue(m)), 1)} ${unitOf(m)}", 15.sp, bold = true, tab = true) }
            }
        }
    }
}
