package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nutrigym.Files
import com.nutrigym.Rest
import com.nutrigym.Store
import com.nutrigym.training.Best
import com.nutrigym.training.Item
import com.nutrigym.training.Routine
import com.nutrigym.training.Session
import com.nutrigym.training.SetType
import com.nutrigym.training.Summary
import com.nutrigym.training.WorkSet
import com.nutrigym.training.Workout
import com.nutrigym.training.compare
import com.nutrigym.training.round
import com.nutrigym.training.short
import com.nutrigym.training.span
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

private val FEEL get() = listOf(tr("Muy mal"), tr("Flojo"), "Normal", tr("Bien"), tr("Genial"))

/** A name for a workout without routine: the part of the day. */
private fun named(at: Long): String = when (Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).hour) { in 5..11 -> tr("Entreno de mañana"); in 12..19 -> tr("Entreno de tarde"); else -> tr("Entreno de noche") }

@Composable
fun FinishScreen(e: Editor) {
    val c = LocalContext.current
    val w = e.workout
    val live = e.mode == Mode.LIVE
    var title by remember { mutableStateOf(w.title.ifEmpty { named(w.start) }) }
    var notes by remember { mutableStateOf(w.notes) }
    var feel by remember { mutableStateOf(w.feel) }
    var photo by remember { mutableStateOf(w.photo) }
    var start by remember { mutableLongStateOf(w.start) }
    // Forgot to finish: the workout ended with its last set, not now.
    // The time stopped with "Pausar" does not count, also if it is still paused.
    val stopped = remember { w.paused + if (w.pausedAt > 0) (System.currentTimeMillis() - w.pausedAt).coerceAtLeast(0) else 0 }
    val forgot = remember { live && w.pausedAt == 0L && w.touched > w.start && System.currentTimeMillis() - w.touched > 45 * 60_000L }
    var minutes by remember { mutableIntStateOf((((if (forgot) w.touched else if (live) System.currentTimeMillis() else w.end) - w.start - (if (live) stopped else w.paused)) / 60_000).toInt().coerceAtLeast(1)) }
    var touched by remember { mutableStateOf(forgot) }
    var shape by remember { mutableStateOf(false) }
    var weights by remember { mutableStateOf(true) }
    var whenOpen by remember { mutableStateOf(0) }
    val sum = remember { Store.history.summary(Session.finished(w, w.end)) }
    val routine = remember { if (live && !w.deload) Store.routines.firstOrNull { it.id == w.routine } else null }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) Files.keepPhoto(c, u) { n -> if (n != null) photo = n else Snack.show(tr("Esa foto no se puede abrir")) } }

    fun save() {
        val end = if (live && !touched && start == w.start) System.currentTimeMillis() else start + minutes * 60_000L
        val x = Session.finished(w, end).copy(id = if (live || w.id.isEmpty()) Store.newId() else w.id, title = title.trim().ifEmpty { named(start) }, touched = 0, notes = notes.trim(), feel = feel, photo = photo, start = start, end = end).let { if (end == start + minutes * 60_000L) it.copy(paused = 0, pausedAt = 0) else it }
        if (routine != null) {
            val r = Session.learn(routine, w, shape).let { if (!shape && !weights) routine else it }
            if (r != routine) Store.saveRoutine(r)
        }
        // First the finished one: if the app dies between both, nothing is lost.
        Store.saveWorkout(x) { Files.autoCopy(c.applicationContext) }
        if (live) { Snack.now = null; Store.keepLive(null); Rest.skip(c) }
        Nav.home()
        // A workout just done opens its summary, with its records, and from there it is shared. An old one, as saved.
        if (live) Nav.go(Place.Summary(x.id)) else { Nav.go(Place.Done(x.id)); if (e.fresh) Snack.show(tr("Entreno guardado"), good = true) }
    }

    Page(tr("Guardar entreno"), Nav::back, bottom = { Press(tr("Guardar"), Modifier.fillMaxWidth(), onClick = ::save) }) {
        Scroll(end = 20.dp) {
            item {
                Field(title, tr("Nombre"), Modifier.fillMaxWidth(), 20.sp, true) { title = it }
                Gap(14.dp)
                Box2 { Row { Fact(span(minutes * 60L), tr("Duración"), Modifier.weight(1f)); Fact(tons(sum.volume), tr("Volumen"), Modifier.weight(1f)); Fact("${sum.sets}", tr("Series"), Modifier.weight(.8f)); if (live) Fact("${sum.records.size}", tr("Récords"), Modifier.weight(.8f), if (sum.records.isNotEmpty()) C.warm else C.text) } }
                if (forgot) { Gap(8.dp); T(tr("Parece que se te olvidó terminar: la duración va hasta tu última serie."), 14.sp, C.warm) }
                if (minutes > 180 && live && !touched) { Gap(8.dp); T(tr("Han pasado {0} desde que empezaste. Si se te olvidó terminar, corrige la duración.", span(minutes * 60L)), 14.sp, C.warm) }
                Gap(6.dp)
                Line(tr("Fecha"), value = fullDate(start), icon = I.calendar, onClick = { whenOpen = 1 })
                Line(tr("Hora de inicio"), value = hour(start), icon = I.timer, onClick = { whenOpen = 2 })
                Line(tr("Duración"), icon = I.history) { Stepper(span(minutes * 60L), { minutes = (minutes - if (minutes > 150) 30 else if (minutes > 10) 5 else 1).coerceAtLeast(1); touched = true }, { minutes += if (minutes >= 150) 30 else if (minutes >= 10) 5 else 1; touched = true }) }
                Gap(10.dp)
                T(tr("¿Cómo ha ido?"), 15.sp, bold = true); Gap(8.dp)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                    FEEL.forEachIndexed { n, t -> val on = feel == n + 1
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) C.accent else C.card).clickable { feel = if (on) null else n + 1 }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            T("${n + 1}", 18.sp, if (on) C.onAccent else C.text, bold = true); T(t, 11.5.sp, if (on) C.onAccent else C.dim, lines = 1) }
                    }
                }
                Gap(14.dp)
                Field(notes, tr("Notas del entreno"), Modifier.fillMaxWidth(), lines = 6) { notes = it }
                Gap(14.dp)
                if (photo != null) {
                    Picture(photo!!, Modifier.fillMaxWidth().height(220.dp)); Gap(8.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Press(tr("Cambiar foto"), Modifier.weight(1f), Look.SOFT, small = true) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        Press(tr("Quitar"), Modifier.weight(1f), Look.SOFT, small = true) { photo = null }
                    }
                } else Press(tr("Añadir foto"), Modifier.fillMaxWidth(), Look.SOFT, I.photo) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                if (routine != null && Session.changed(routine, w)) Toggle(tr("Cambiar también la rutina"), shape, tr("Hoy has cambiado ejercicios o series de «{0}». Lo que no te ha dado tiempo a hacer se queda en ella", routine.title)) { shape = it }
                if (routine != null && !shape && Session.learn(routine, w, false) != routine) Toggle(tr("Guardar los pesos de hoy en la rutina"), weights) { weights = it }
            }
        }
    }
    if (whenOpen == 1) DateDialog(start, { whenOpen = 0 }) { d -> start = at(d, Instant.ofEpochMilli(start).atZone(java.time.ZoneId.systemDefault()).toLocalTime()) }
    if (whenOpen == 2) HourDialog(start, { whenOpen = 0 }) { t -> start = at(date(start), t) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(now: Long, onClose: () -> Unit, future: Boolean = false, onPick: (LocalDate) -> Unit) {
    val s = rememberDatePickerState(date(now).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), selectableDates = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long) = if (future) utcTimeMillis >= LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() else utcTimeMillis <= LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    })
    DatePickerDialog(onClose, { Press(tr("Elegir"), look = Look.PLAIN) { s.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }; onClose() } }) { DatePicker(s, title = null) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HourDialog(now: Long, onClose: () -> Unit, onPick: (LocalTime) -> Unit) {
    val t = Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
    val s = rememberTimePickerState(t.hour, t.minute, true)
    Dialog(onClose) {
        Column(Modifier.clip(RoundedCornerShape(22.dp)).background(C.card).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            TimePicker(s); Press(tr("Elegir"), Modifier.fillMaxWidth()) { onPick(LocalTime.of(s.hour, s.minute)); onClose() }
        }
    }
}

@Composable
fun Picture(name: String, modifier: Modifier = Modifier, size: Int = 900, fit: Boolean = false) {
    val b = rememberPicture("$name@$size") { Files.picture(it, name, size) }
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(C.card)) { if (b != null) Image(b, tr("Foto"), Modifier.fillMaxSize(), contentScale = if (fit) ContentScale.Fit else ContentScale.Crop) }
}

// --- A finished workout

@Composable
fun WorkoutScreen(id: String) {
    val c = LocalContext.current
    val h = Store.history
    val w = h.workouts.firstOrNull { it.id == id }
    if (w == null) { if (id in Store.saving) Box(Modifier.fillMaxSize().background(C.bg)) else Page(tr("Entreno"), Nav::back) { Centre(tr("Este entreno ya no está.")) }; return }
    val s = h.summary(id) ?: return
    var menu by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Question?>(null) }
    Page(w.title, Nav::back, actions = { Tool(I.share, tr("Compartir")) { Nav.go(Place.Share(id)) }; Tool(I.more, tr("Opciones")) { menu = true } }) {
        Scroll(end = 40.dp) {
            item("top") {
                Dim("${fullDate(w.start)} · ${hour(w.start)}" + (if (w.deload) tr(" · semana ligera") else "") + (w.feel?.let { " · ${FEEL[it - 1]}" } ?: ""))
                if (w.notes.isNotEmpty()) { Gap(8.dp); T(w.notes) }
                Gap(14.dp); Box2 { Facts(w, s) }
                if (w.photo != null) { Gap(12.dp); Picture(w.photo!!, Modifier.fillMaxWidth().height(260.dp)) }
                if (s.records.isNotEmpty()) { Title(tr("Récords")); Box2 { Records(s) } }
                Title(tr("Músculos")); Box2 { BodyMap(remember(w) { h.muscles(listOf(w)) }); MuscleList(remember(w) { h.muscles(listOf(w)) }, 6, share = true) }
                Title(tr("Ejercicios"))
            }
            items(w.items.size, { "i$it" }) { i -> ItemDone(w.items[i], s.records.filter { it.item == i }.map { it.set }.toSet()) }
        }
    }
    if (menu) Menu(w.title, buildList {
        add(Option(tr("Repetir este entreno"), I.play) { if (Store.live != null) Snack.show(tr("Ya hay un entreno en marcha")) else { Store.startAgain(w); Nav.home(); Nav.live() } })
        add(Option(tr("Guardar como rutina"), I.gym) {
            val r = Routine(Store.newId(), w.title, w.items.map { i -> i.copy(note = "", sets = i.sets.map { WorkSet(it.type, reps = it.reps, seconds = it.seconds, meters = it.meters, key = it.key) }, progress = Store.exercise(i.exercise).kind.let { it.kg && it.reps }) })
            Store.saveRoutine(r); Snack.show(tr("Rutina guardada"), tr("Ver")) { Nav.home(1); Nav.go(Place.Plan(r, true)) }
        })
        add(Option(tr("Editar"), I.pen) { Nav.go(Place.Edit(Editor.past(w))) })
        add(Option(tr("Compartir como texto"), I.note) { Files.shareText(c, told(w, s)) })
        add(Option(tr("Borrar"), I.bin, true) { ask = Question(tr("¿Borrar este entreno?"), tr("Desaparecerá de tu historial, de las gráficas y de los récords."), tr("Borrar"), true) { Store.deleteWorkout(id); Nav.back(); Snack.show(tr("Entreno borrado"), tr("Deshacer")) { Store.saveWorkout(w) } } })
    }) { menu = false }
    ask?.let { Ask(it) { ask = null } }
}

@Composable
private fun Records(s: Summary) = Column {
    for ((e, l) in s.records.groupBy { it.exercise }) Row(Modifier.fillMaxWidth().tap { Nav.go(Place.Info(e)) }.padding(vertical = 6.dp)) {
        Icon(I.trophy, null, Modifier.padding(top = 2.dp).size(17.dp), tint = C.warm)
        Column(Modifier.weight(1f).padding(start = 12.dp)) { T(Store.exercise(e).name, 15.sp, lines = 1); Dim(l.sortedBy { it.best }.joinToString(" · ") { "${it.best.es} ${recordText(it.best, it.value)}".replace(' ', '\u00A0') }) }
    }
}

/** The sets of an exercise as they were done. */
@Composable
fun ItemDone(i: Item, records: Set<Int> = emptySet()) {
    val e = Store.exercise(i.exercise)
    Column(Modifier.padding(bottom = 18.dp)) {
        ExerciseRow(e, if (i.superset != null) tr("Superserie {0}", 'A' + i.superset!! - 1) else tr("{0} series", i.sets.size)) { Nav.go(Place.Info(e.id)) }
        if (i.note.isNotEmpty()) Dim(i.note, Modifier.padding(top = 2.dp, bottom = 4.dp))
        var n = 0
        i.sets.forEachIndexed { j, s ->
            if (!s.type.light && s.type != SetType.DROP) n++
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                T(s.type.letter.ifEmpty { "$n" }, 15.sp, typeColor(s.type), true, Modifier.width(52.dp), align = TextAlign.Center)
                T(phrase(e.kind, s), 16.sp, modifier = Modifier.weight(1f).padding(start = 13.dp), tab = true)
                if (s.rpe != null) Dim(if (Store.settings.rir) "RIR ${short(10 - s.rpe!!, 1)}" else "RPE ${short(s.rpe!!, 1)}")
                if (j in records) Icon(I.trophy, tr("Récord"), Modifier.padding(start = 10.dp).size(16.dp), tint = C.warm)
            }
        }
    }
}

/** The workout as a text, to send to somebody. */
internal fun told(w: Workout, s: Summary) = buildString {
    append(tr("{0} · {1}\n{2} · {3} · {4} series\n", w.title, fullDate(w.start), span(w.seconds), tons(s.volume), s.sets))
    for (i in w.items) { val e = Store.exercise(i.exercise); append("\n${e.name}\n"); i.sets.forEach { append("  ${it.type.letter.let { l -> if (l.isEmpty()) "" else "$l " }}${phrase(e.kind, it)}\n") } }
}

// --- Well done


@Composable
internal fun Card(kind: Int, w: Workout, s: Summary, week: Int, streak: Int) = when (kind) {
    0 -> Column {
        T(w.title, 23.sp, bold = true, lines = 2); Gap(16.dp); Facts(w, s); Gap(16.dp)
        for (i in w.items.take(6)) {
            val e = Store.exercise(i.exercise)
            val best = com.nutrigym.training.bestSet(e.kind, i.sets)
            Row(Modifier.padding(vertical = 4.dp)) { T("${i.sets.size} × ${e.name}", 14.5.sp, modifier = Modifier.weight(1f), lines = 1); if (best != null) T("  " + phrase(e.kind, best), 14.sp, C.dim, tab = true) }
        }
        if (w.items.size > 6) Dim(tr("y {0} más", w.items.size - 6))
    }
    1 -> Column { T(if (s.records.size == 1) tr("1 récord nuevo") else tr("{0} récords nuevos", s.records.size), 23.sp, C.warm, true); Gap(14.dp)
        for (r in s.records.sortedBy { listOf(Best.WEIGHT, Best.ONE_RM).indexOf(it.best).let { n -> if (n < 0) 9 else n } }.take(6)) Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(Store.exercise(r.exercise).name, 15.sp, lines = 1); Dim(r.best.es) }; T(recordText(r.best, r.value), 17.sp, bold = true) } }
    2 -> Column { T(tr("Lo que has trabajado"), 23.sp, bold = true); Gap(14.dp); val m = remember(w) { Store.history.muscles(listOf(w)) }; BodyMap(m, Modifier.width(230.dp).align(Alignment.CenterHorizontally)); Gap(8.dp); MuscleList(m, 6, share = true) }
    3 -> Column { Dim(tr("Has movido en total"), size = 16.sp); T(tons(s.volume), 42.sp, C.accent, true); Gap(10.dp); T(compare(s.volume)!!, 22.sp, bold = true) }
    else -> Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(week / Store.settings.weeklyGoal.toFloat(), 108.dp, 10.dp) { Column(horizontalAlignment = Alignment.CenterHorizontally) { T("$week/${Store.settings.weeklyGoal}", 26.sp, bold = true); Dim(tr("esta semana"), size = 11.5.sp) } }
            Column(Modifier.padding(start = 20.dp)) { if (streak > 0) Row(verticalAlignment = Alignment.CenterVertically) { Icon(I.flame, null, Modifier.size(28.dp), tint = C.accent); T(" $streak", 30.sp, bold = true) }; Dim(if (streak == 0) tr("Cumple tu objetivo esta semana y empieza tu racha") else if (streak == 1) tr("semana cumpliendo tu objetivo") else tr("semanas seguidas cumpliendo tu objetivo"), size = 15.sp) }
        }
    }
}
