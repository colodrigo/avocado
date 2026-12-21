package com.nutrigym.ui

import com.nutrigym.training.tr

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nutrigym.Files
import com.nutrigym.Rest
import com.nutrigym.Store
import com.nutrigym.training.Exercise
import com.nutrigym.training.Library
import com.nutrigym.training.Measure
import com.nutrigym.training.Routine
import com.nutrigym.training.Summary
import com.nutrigym.training.Units
import com.nutrigym.training.Workout
import com.nutrigym.training.clock
import com.nutrigym.training.grouped
import com.nutrigym.training.short
import com.nutrigym.training.span
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Where the user is. Screens on top of the three tabs form a pile. */
sealed interface Place {
    data object Live : Place
    class Edit(val editor: Editor) : Place
    data class Done(val id: String) : Place
    data class Info(val exercise: String) : Place
    class Choose(val many: Boolean, val like: Exercise? = null, val onPick: (List<Exercise>) -> Unit) : Place
    class NewExercise(val from: Exercise? = null, val name: String = "", val onDone: (Exercise) -> Unit = {}) : Place
    class Plan(val routine: Routine, val own: Boolean) : Place
    data object Explore : Place
    class ProgramInfo(val program: Library.Program) : Place
    data object Coach : Place
    class Finish(val editor: Editor) : Place
    data class Summary(val id: String) : Place
    data class Share(val id: String) : Place
    data class Stats(val tab: Int = 0) : Place
    data class OnDay(val date: LocalDate) : Place
    data class Measuring(val list: List<Measure>) : Place
    data class AddFood(val date: LocalDate, val meal: com.nutrigym.training.Meal) : Place
    data class Pantry(val tab: Int = 0) : Place
    class PickFood(val cook: Cook) : Place
    class EditRecipe(val cook: Cook, val onDone: (com.nutrigym.training.Recipe) -> Unit = {}) : Place
    data object Languages : Place
    data object Welcome : Place
    data class Guide(val page: Int = 0) : Place
    class EditFood(val food: com.nutrigym.training.Food, val scan: Boolean = false, val onDone: (com.nutrigym.training.Food) -> Unit = {}) : Place
    data class Month(val month: YearMonth) : Place
    data object Days : Place
    data object Exercises : Place
    data object Bodies : Place
    data class OneMeasure(val measure: Measure) : Place
    data object Options : Place
    data class Tools(val tab: Int = 0) : Place
    data object Health : Place
    data object Supplements : Place
    data object Goals : Place
    data class OneGoal(val id: String) : Place
}

object Nav {
    var tab by mutableIntStateOf(0)
    val pile = mutableStateListOf<Place>()
    fun go(p: Place) { pile += p }
    fun back() { pile.removeLastOrNull() }
    /** Changes the screen on top for another. */
    fun swap(p: Place) { pile.removeLastOrNull(); pile += p }
    fun home(t: Int = tab) { pile.clear(); tab = t }
    fun live() { if (pile.none { it == Place.Live }) go(Place.Live) else while (pile.last() != Place.Live) back() }

    // If Android closes the app while it is in the background, it comes back where it was: the tab and the screens on top,
    // up to the first one that cannot be written down (one that is editing something keeps it in memory only).
    private var kept: String? = null
    fun save(): String = buildList { add(tab.toString()); for (p in pile) add(code(p) ?: break) }.joinToString("\n")
    fun keep(s: String?) { if (pile.isEmpty() && tab == 0) kept = s }
    /** Once the data is read. */
    fun restore() {
        val l = kept?.lines() ?: return; kept = null
        // A notification already chose where to go.
        if (pile.isNotEmpty()) return
        tab = l[0].toIntOrNull() ?: 0
        for (x in l.drop(1)) pile += runCatching { place(x.split("|")) }.getOrNull() ?: break
    }
    private fun code(p: Place): String? = when (p) {
        Place.Live -> "live"; Place.Explore -> "explore"; Place.Coach -> "coach"; Place.Languages -> "languages"; Place.Days -> "days"; Place.Exercises -> "exercises"
        Place.Bodies -> "bodies"; Place.Options -> "options"; Place.Health -> "health"; Place.Supplements -> "supplements"; Place.Goals -> "goals"
        is Place.Done -> "done|${p.id}"; is Place.Info -> "info|${p.exercise}"; is Place.Summary -> "summary|${p.id}"; is Place.Share -> "share|${p.id}"
        is Place.Stats -> "stats|${p.tab}"; is Place.OnDay -> "day|${p.date}"; is Place.AddFood -> "food|${p.date}|${p.meal.name}"; is Place.Pantry -> "pantry|${p.tab}"
        is Place.Guide -> "guide|${p.page}"; is Place.Month -> "month|${p.month}"; is Place.OneMeasure -> "measure|${p.measure.name}"; is Place.Tools -> "tools|${p.tab}"
        is Place.OneGoal -> "goal|${p.id}"
        else -> null
    }
    private fun place(x: List<String>): Place? = when (x[0]) {
        "live" -> Place.Live.takeIf { Store.live != null }; "explore" -> Place.Explore; "coach" -> Place.Coach; "languages" -> Place.Languages; "days" -> Place.Days
        "exercises" -> Place.Exercises; "bodies" -> Place.Bodies; "options" -> Place.Options; "health" -> Place.Health; "supplements" -> Place.Supplements; "goals" -> Place.Goals
        "done" -> Place.Done(x[1]).takeIf { Store.history.workouts.any { it.id == x[1] } }; "info" -> Place.Info(x[1])
        "summary" -> Place.Summary(x[1]).takeIf { Store.history.workouts.any { it.id == x[1] } }; "share" -> Place.Share(x[1]).takeIf { Store.history.workouts.any { it.id == x[1] } }
        "stats" -> Place.Stats(x[1].toInt()); "day" -> Place.OnDay(LocalDate.parse(x[1])); "food" -> Place.AddFood(LocalDate.parse(x[1]), com.nutrigym.training.Meal.valueOf(x[2]))
        "pantry" -> Place.Pantry(x[1].toInt()); "guide" -> Place.Guide(x[1].toInt()); "month" -> Place.Month(YearMonth.parse(x[1])); "measure" -> Place.OneMeasure(Measure.valueOf(x[1]))
        "tools" -> Place.Tools(x[1].toInt()); "goal" -> Place.OneGoal(x[1])
        else -> null
    }
}

@Composable
fun App(onUnlock: () -> Unit = {}) = NightTheme {
    Box(Modifier.fillMaxSize().background(C.bg)) {
        // Asked this way on purpose: if the data were ready just while the first screen is being composed, reading it
        // directly could lose the notice and leave the app black for ever.
        var open by remember { mutableStateOf(Store.ready) }
        LaunchedEffect(Unit) { snapshotFlow { Store.ready }.first { it }; open = true }
        if (!open) return@Box
        LaunchedEffect(Unit) { Nav.restore() }
        val keep = rememberSaveableStateHolder()
        Store.live?.let { if (Lock.on) { BackHandler { }; LockScreen(it, onUnlock); return@Box } }
        if (Store.fresh) { WelcomeScreen(); SnackBar(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 78.dp)); return@Box }
        val top = Nav.pile.lastOrNull()
        val c = LocalContext.current
        LaunchedEffect(Rest.end) { if (Rest.end > 0) { delay(Rest.end - System.currentTimeMillis() + 1500); Rest.late(c) } }
        // What a closed screen remembered is not needed any more.
        val known = remember { HashSet<Int>() }
        LaunchedEffect(top) { val now = Nav.pile.map { System.identityHashCode(it) }.toSet(); (known - now).forEach { keep.removeState("$it") }; known.clear(); known += now }
        BackHandler(top != null || Nav.tab != 0) { if (top != null) Nav.back() else Nav.tab = 0 }
        if (top == null) Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { keep.SaveableStateProvider("tab${Nav.tab}") { when (Nav.tab) { 0 -> HomeTab(); 1 -> TrainTab(); 3 -> FoodTab(); else -> ProgressTab() } } }
            if (Store.live != null) LiveBar()
            Tabs()
        } else keep.SaveableStateProvider("${System.identityHashCode(top)}") { Show(top) }
        SnackBar(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (top == null) 70.dp else 78.dp))
    }
}

@Composable
private fun Show(p: Place) = when (p) {
    Place.Live -> { val w = Store.live; if (w != null) { val e = remember(w.start) { Editor.live(w) }; EditorScreen(e) } else LaunchedEffect(Unit) { Nav.back() } }
    is Place.Edit -> EditorScreen(p.editor)
    is Place.Done -> WorkoutScreen(p.id)
    is Place.Info -> ExerciseScreen(p.exercise)
    is Place.Choose -> ChooseScreen(p)
    is Place.NewExercise -> NewExerciseScreen(p)
    is Place.Plan -> RoutineScreen(p)
    Place.Explore -> ExploreScreen()
    is Place.ProgramInfo -> ProgramScreen(p.program)
    Place.Coach -> CoachScreen()
    is Place.Finish -> FinishScreen(p.editor)
    is Place.Summary -> SummaryScreen(p.id)
    is Place.Share -> ShareScreen(p.id)
    is Place.Stats -> StatsScreen(p.tab)
    is Place.OnDay -> OnDayScreen(p.date)
    is Place.Measuring -> MeasuringScreen(p.list)
    is Place.AddFood -> PantryScreen(p.date, p.meal)
    is Place.Pantry -> PantryScreen(first = p.tab)
    is Place.PickFood -> PantryScreen(into = p.cook)
    is Place.EditRecipe -> RecipeScreen(p)
    Place.Languages -> LanguagesScreen()
    Place.Welcome -> WelcomeScreen()
    is Place.Guide -> GuideScreen(p.page)
    is Place.EditFood -> EditFoodScreen(p)
    is Place.Month -> MonthScreen(p.month)
    Place.Days -> DaysScreen()
    Place.Exercises -> ChooseScreen(Place.Choose(false) { Nav.go(Place.Info(it[0].id)) }, title = tr("Ejercicios"))
    Place.Bodies -> BodiesScreen()
    is Place.OneMeasure -> MeasureScreen(p.measure)
    Place.Options -> OptionsScreen()
    is Place.Tools -> ToolsScreen(p.tab)
    Place.Health -> HealthScreen()
    Place.Supplements -> SupplementsScreen()
    Place.Goals -> GoalsScreen()
    is Place.OneGoal -> GoalScreen(p.id)
}

@Composable
private fun Tabs() = Row(Modifier.fillMaxWidth().background(Color(0xFF0B0B0C)).navigationBarsPadding()) {
    for ((n, icon, name) in listOf(Triple(0, I.home, tr("Inicio")), Triple(3, I.food, tr("Nutrición")), Triple(1, I.gym, tr("Entrenar")), Triple(2, I.chart, tr("Progreso")))) {
        val on = Nav.tab == n
        Column(Modifier.weight(1f).clickable(role = Role.Tab) { Nav.tab = n }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(24.dp), tint = if (on) C.accent else C.faint)
            T(name, 12.sp, if (on) C.text else C.faint, bold = on)
        }
    }
}

/** The workout that goes on while looking at other things. */
@Composable
private fun LiveBar() {
    val w = Store.live ?: return
    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.soft).clickable { Nav.live() }.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(I.gym, null, Modifier.size(22.dp), tint = C.accent)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { T(w.title.ifEmpty { tr("Entreno") }, 15.sp, bold = true, lines = 1); Running(w, 13.sp, C.dim) }
        if (Rest.end > 0) { Icon(I.timer, tr("Descanso"), Modifier.size(18.dp), tint = C.accent); Spacer(Modifier.width(5.dp)); Left(16.sp); Spacer(Modifier.width(10.dp)) }
        Icon(I.up, tr("Abrir"), Modifier.size(20.dp), tint = C.dim)
    }
}

@Composable
private fun SnackBar(modifier: Modifier) {
    val m = Snack.now ?: return
    LaunchedEffect(m) { delay(if (m.action != null) 5000 else 3000); if (Snack.now === m) Snack.now = null }
    Row(modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (m.good) Color(0xFF3B2A08) else Color(0xFF2C2C31)).padding(start = 16.dp, end = if (m.action != null) 2.dp else 16.dp, top = 4.dp, bottom = 4.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        if (m.good) { Icon(I.trophy, null, Modifier.size(20.dp), tint = C.warm); Spacer(Modifier.width(10.dp)) }
        T(m.text, 14.5.sp, modifier = Modifier.weight(1f), lines = 2, bold = m.good)
        if (m.action != null) Press(m.action, look = Look.PLAIN, small = true) { Snack.now = null; m.onAction() }
    }
}

// --- Clocks. They are the only things that change by themselves, and only while they can be seen.

/** Runs only while the screen can be seen. */
@Composable
fun Seen(key: Any?, run: suspend () -> Unit) { val owner = LocalLifecycleOwner.current; LaunchedEffect(key) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { run() } } }

/** The time now, refreshed when the number of seconds since [from] changes. */
@Composable
fun tick(from: Long): Long {
    val owner = LocalLifecycleOwner.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(from) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { now = System.currentTimeMillis(); delay(1000 - Math.floorMod(now - from, 1000L) + 5) } } }
    return now
}
/** The clock of a workout going on: stopped while it is paused. */
@Composable fun Running(w: Workout, size: TextUnit, color: Color = C.text, bold: Boolean = false) { if (w.pausedAt > 0) T(clock((w.pausedAt - w.clockFrom) / 1000) + tr(" · en pausa"), size, color, bold, tab = true) else Elapsed(w.clockFrom, size, color, bold) }
@Composable fun Elapsed(from: Long, size: TextUnit, color: Color = C.text, bold: Boolean = false) = T(clock((tick(from) - from) / 1000), size, color, bold, tab = true)
/** What is left of the rest. */
@Composable fun Left(size: TextUnit, color: Color = C.text) { val end = Rest.end; val now = tick(end); if (end > 0) T(clock((end - now + 999) / 1000), size, color, bold = true, tab = true) }

// --- Dates and numbers

/** The language of dates and names of days: that of the app. */
val ES: Locale get() = if (Tr.on) Locale.ENGLISH else SPANISH
private val SPANISH = Locale("es")
val WEEK get() = if (Tr.on) "MTWTFSS" else "LMXJVSD"
private fun local(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
// Made once for each language: a list of dates would otherwise make one for every date.
private fun both(pattern: String) = DateTimeFormatter.ofPattern(pattern, SPANISH) to DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)
private val DAY_MONTH2 = both("d MMM"); private val FULL2 = both("EEE d MMM yyyy"); private val DAY_YEAR2 = both("d MMM yy"); private val MONTH2 = both("LLLL yyyy")
private val DAY_MONTH get() = if (Tr.on) DAY_MONTH2.second else DAY_MONTH2.first
private val FULL get() = if (Tr.on) FULL2.second else FULL2.first
private val HOUR = DateTimeFormatter.ofPattern("H:mm", ES)
private val DAY_YEAR get() = if (Tr.on) DAY_YEAR2.second else DAY_YEAR2.first
val MONTH: DateTimeFormatter get() = if (Tr.on) MONTH2.second else MONTH2.first
fun String.cap() = replaceFirstChar { it.uppercase(ES) }
fun day(d: LocalDate): String = DAY_MONTH.format(d).replace(".", "")
fun dayYear(at: Long): String = DAY_YEAR.format(local(at)).replace(".", "")
fun hour(at: Long): String = HOUR.format(local(at))
fun fullDate(at: Long): String = FULL.format(local(at)).replace(".", "").cap()
fun date(at: Long): LocalDate = local(at).toLocalDate()
fun at(d: LocalDate, t: LocalTime) = d.atTime(t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
/** "hoy", "ayer", "hace 3 días" or the date. */
fun ago(at: Long, today: LocalDate = LocalDate.now()): String {
    val n = ChronoUnit.DAYS.between(date(at), today)
    return when { n <= 0 -> tr("hoy"); n == 1L -> tr("ayer"); n < 7 -> tr("hace {0} días", n); n < 14 -> tr("hace una semana"); n < 60 -> tr("hace {0} semanas", n / 7); else -> dayYear(at) }
}

val pounds get() = Store.settings.pounds
val unit get() = if (pounds) "lb" else "kg"
/** Kilos in the unit in use, without its name. */
fun kg(x: Double) = short(Units.shown(x, pounds), if (pounds) 1 else 2)
fun kilos(x: Double) = "${kg(x)} $unit"
fun tons(x: Double) = "${grouped(Units.shown(x, pounds))} $unit"

// --- Pieces used in several places

@Composable
fun rememberPicture(key: String, load: (android.content.Context) -> ImageBitmap?): ImageBitmap? {
    val c = LocalContext.current
    val first = remember(key) { Files.cached(key) }
    val late by produceState(first, key) { if (value == null) value = withContext(Dispatchers.IO) { load(c) } }
    return late
}

/** The small picture of an exercise: its figure or, while it has none, its equipment. */
@Composable
fun Thumb(e: Exercise, size: Dp = 52.dp) {
    val c = LocalContext.current
    val drawn = remember(e.id) { Files.figure(c, e.id) != null }
    Box(Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(C.high), Alignment.Center) {
        // Decoded at the size it is shown, not the whole drawing: lists of exercises scroll without filling the memory.
        val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() * 3 / 2 }
        val b = if (!drawn) null else "figures/${e.id}.jpg".let { p -> rememberPicture("$p@$px") { Files.asset(it, p, px) } }
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(I.of(e.gear), null, Modifier.size(size * .52f), tint = C.dim)
    }
}

@Composable
fun ExerciseRow(e: Exercise, detail: String = listOf(e.main.es, e.gear.es).joinToString(" · "), end: @Composable () -> Unit = {}, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Thumb(e)
    Column(Modifier.weight(1f).padding(horizontal = 13.dp)) { T(e.name, 16.sp, lines = 2); Dim(detail, lines = 1) }
    end()
}

@Composable
fun WorkoutCard(w: Workout, s: Summary?, modifier: Modifier = Modifier) = Box2(modifier, onClick = { Nav.go(Place.Done(w.id)) }) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T(w.title, 17.sp, bold = true, lines = 1); Dim("${fullDate(w.start)} · ${hour(w.start)}") }
        if (s != null && s.records.isNotEmpty()) { Icon(I.trophy, tr("Récords"), Modifier.size(18.dp), tint = C.warm); T(" ${s.records.size}", 14.sp, C.warm, bold = true) }
    }
    Gap(10.dp)
    Facts(w, s)
    Gap(10.dp)
    for (i in w.items.take(3)) Dim("${i.sets.size} × ${Store.exercise(i.exercise).name}", lines = 1)
    if (w.items.size > 3) Dim(tr("y {0} más", w.items.size - 3))
}

@Composable
fun Facts(w: Workout, s: Summary?) = Row {
    Fact(span(w.seconds), tr("Duración"), Modifier.weight(1f))
    if ((s?.volume ?: 0.0) > 0) Fact(tons(s!!.volume), tr("Volumen"), Modifier.weight(1f)) else Fact("${s?.reps ?: 0}", tr("Repeticiones"), Modifier.weight(1f))
    Fact("${s?.sets ?: 0}", tr("Series"), Modifier.weight(1f))
}

/** The muscles of one or more workouts, the most worked first. */
@Composable
fun MuscleList(sets: Map<com.nutrigym.training.Muscle, Double>, most: Int = 8, share: Boolean = false) {
    val l = sets.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(most)
    val top = l.firstOrNull()?.value ?: return
    val all = sets.values.sum()
    Column { for ((m, v) in l) Meter(m.es, v, top, if (share) "${Math.round(v / all * 100)} %" else short(v, 1)) }
}

@Composable fun Centre(text: String) = Box(Modifier.fillMaxWidth().padding(30.dp), Alignment.Center) { T(text, 15.sp, C.dim, align = TextAlign.Center) }
