package com.nutrigym.ui

import com.nutrigym.training.tr

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nutrigym.Rest
import com.nutrigym.Store
import com.nutrigym.training.Exercise
import com.nutrigym.training.Gear
import com.nutrigym.training.History
import com.nutrigym.training.Item
import com.nutrigym.training.Kind
import com.nutrigym.training.Plates
import com.nutrigym.training.Progression
import com.nutrigym.training.Routine
import com.nutrigym.training.Session
import com.nutrigym.training.SetType
import com.nutrigym.training.WorkSet
import com.nutrigym.training.clock
import com.nutrigym.training.short
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val GROUP = listOf(C.drop, C.warm, Color(0xFFC58BFF), Color(0xFF4FD0C6))
fun groupColor(n: Int) = GROUP[(n - 1).mod(GROUP.size)]

/** The same screen for the workout of now, to correct an old one and to make a routine. */
@Composable
fun EditorScreen(e: Editor) {
    val c = LocalContext.current
    val w = e.workout
    val live = e.mode == Mode.LIVE
    // Only the sets done count: typing in one still to do does not work it all out again.
    val sum = remember(w.items.map { i -> i.exercise to i.sets.map { if (it.done) it else null } }, Store.history) { Store.history.summary(w) }
    var menu by remember { mutableStateOf<Int?>(null) }
    var typeOf by remember { mutableStateOf<Int?>(null) }
    var rpeOf by remember { mutableStateOf<Int?>(null) }
    var restOf by remember { mutableStateOf<Int?>(null) }
    var noteOf by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
    var joinOf by remember { mutableStateOf<Int?>(null) }
    var warmOf by remember { mutableStateOf<Int?>(null) }
    var prefsOf by remember { mutableStateOf<String?>(null) }
    var pastOf by remember { mutableStateOf<String?>(null) }
    var sorting by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Question?>(null) }
    var more by remember { mutableStateOf(false) }
    // Paused, the clock stops and the rest is dropped; what was stopped is taken off the length of the workout.
    fun pause(on: Boolean) {
        val now = System.currentTimeMillis(); val x = e.workout
        if ((x.pausedAt > 0) == on) return
        e.workout = if (on) Session.pause(x, now) else Session.resume(x, now)
        if (on) { if (e.watch > 0) e.stopWatch(); com.nutrigym.Rest.skip(c) }
        com.nutrigym.Rest.show(c)
    }

    fun leave() {
        if (e.focus != null) e.leave()
        else if (e.mode != Mode.LIVE && e.changed) ask = Question(tr("¿Salir sin guardar?"), tr("Se perderán los cambios."), tr("Salir sin guardar"), true) { Nav.back() }
        else Nav.back()
    }
    BackHandler { leave() }
    if (live) LiveEffects()

    fun finish() {
        e.leave()
        val done = w.items.sumOf { i -> i.sets.count { it.done } }
        val open = w.items.sumOf { i -> i.sets.count { !it.done && it.type != SetType.WARMUP } }
        when {
            done == 0 -> ask = Question(tr("No has marcado ninguna serie"), tr("Marca al menos una, o cancela el entreno."), tr("Cancelar entreno"), true) { discard(c) }
            open > 0 -> ask = Question(if (open == 1) tr("Queda 1 serie sin marcar") else tr("Quedan {0} series sin marcar", open), tr("Solo se guarda lo que está marcado."), tr("Terminar igualmente")) { Nav.go(Place.Finish(e)) }
            else -> Nav.go(Place.Finish(e))
        }
    }
    fun save() {
        if (w.items.isEmpty()) { Snack.show(tr("Añade al menos un ejercicio")); return }
        e.leave()
        if (e.mode == Mode.ROUTINE) {
            val old = e.routine
            Store.saveRoutine(Routine(old?.id ?: Store.newId(), w.title.trim().ifEmpty { tr("Rutina nueva") }, w.items, old?.folder, old?.order ?: 0, w.notes.trim()))
            Nav.back(); Snack.show(tr("Rutina guardada"))
        } else {
            // In a past workout what is written was done: no need to tick it.
            if (e.fresh) e.edit { l -> l.map { i -> val k = Store.exercise(i.exercise).kind; i.copy(sets = i.sets.map { if (it.done) it else Session.tick(k, it, WorkSet()) ?: it }) } }
            if (e.workout.items.none { i -> i.sets.any { it.done } }) Snack.show(tr("Escribe al menos una serie")) else Nav.go(Place.Finish(e))
        }
    }

    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Tool(if (live) I.down else I.close, if (live) tr("Minimizar") else tr("Cerrar"), onClick = ::leave)
            if (live) Column(Modifier.weight(1f).padding(start = 4.dp)) {
                T(w.title.ifEmpty { tr("Entreno") } + if (w.deload) tr(" · ligero") else "", 14.sp, C.dim, lines = 1)
                Running(w, 20.sp, bold = true)
            } else T(if (e.mode == Mode.PAST) (if (e.fresh) tr("Entreno pasado") else tr("Editar entreno")) else if (e.fresh) tr("Rutina nueva") else tr("Editar rutina"), 18.sp, bold = true, modifier = Modifier.weight(1f).padding(start = 4.dp))
            if (live) Tool(I.timer, tr("Reloj")) { Nav.go(Place.Tools(0)) }
            if (live) Tool(I.more, tr("Más opciones")) { more = true }
            Press(if (live) tr("Terminar") else if (e.mode == Mode.ROUTINE) tr("Guardar") else tr("Seguir"), small = true) { if (live) finish() else save() }
        }
        if (live && w.pausedAt > 0) Row(Modifier.fillMaxWidth().background(C.soft).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            T(tr("En pausa: el reloj está parado"), 15.sp, modifier = Modifier.weight(1f)); Press(tr("Seguir"), small = true) { pause(false) }
        }
        if (live) {
            val all = w.items.sumOf { i -> i.sets.count { it.type != SetType.WARMUP } }; val done = sum.sets
            Row(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Dim(tr("{0} de {1} series", done, all), Modifier.weight(1f)); if (sum.records.isNotEmpty()) { Icon(I.trophy, tr("Récords"), Modifier.size(15.dp), tint = C.warm); T(" ${sum.records.size}   ", 13.5.sp, C.warm, bold = true) }; if (sum.volume > 0) Dim(tons(sum.volume))
            }
            Canvas(Modifier.fillMaxWidth().height(3.dp)) { drawRect(C.high); if (all > 0) drawRect(C.done, size = Size(size.width * done / all, size.height)) }
        }
        val list = rememberLazyListState()
        // The cell being written must not stay behind the keypad.
        LaunchedEffect(e.focus) {
            val f = e.focus ?: return@LaunchedEffect
            delay(60)
            val row = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "s${f.set}" }
            val end = list.layoutInfo.viewportEndOffset
            if (row == null || row.offset < 0 || row.offset + row.size > end - 10) e.rowOf(f.set)?.let { list.animateScrollToItem(it, -(end * .4f).toInt()) }
        }
        // In a superset, or at the end of an exercise, the next set may be out of sight.
        LaunchedEffect(e.follow) {
            val k = e.follow ?: return@LaunchedEffect
            try { delay(250)
            val i = list.layoutInfo
            val row = i.visibleItemsInfo.firstOrNull { it.key == "s$k" }
            if (row != null && row.offset >= 0 && row.offset + row.size <= i.viewportEndOffset - 20) return@LaunchedEffect
            e.rowOf(k)?.let { list.animateScrollToItem(it, -(i.viewportEndOffset * .4f).toInt()) } } finally { if (e.follow == k) e.follow = null }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, PaddingValues(bottom = 40.dp)) {
            if (e.mode == Mode.ROUTINE) item("title") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Field(w.title, tr("Nombre de la rutina"), Modifier.fillMaxWidth(), 20.sp, true) { e.workout = e.workout.copy(title = it) }
                    Gap(8.dp)
                    Field(w.notes, tr("Notas (opcional)"), Modifier.fillMaxWidth(), 15.sp, lines = 4) { e.workout = e.workout.copy(notes = it) }
                }
            }
            w.items.forEachIndexed { i, item ->
                val x = Store.exercise(item.exercise)
                item("h${item.key}", "head") { Head(e, item, x, i, { menu = i }, { pastOf = x.id }, { restOf = i }, { noteOf = i to it }) }
                item("c${item.key}", "columns") { Firm { Columns(x.kind, e.mode, item.superset) } }
                item.sets.forEachIndexed { j, s ->
                    item("s${s.key}", "set") {
                        Firm { SetRow(e, item, x, s, j, e.mode == Mode.LIVE && sum.records.any { it.item == i && it.set == j }, { typeOf = s.key }, { rpeOf = s.key }) }
                    }
                }
                item("f${item.key}", "foot") {
                    Box(Modifier.strip(item.superset).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 22.dp)) {
                        Press(tr("Añadir serie"), Modifier.fillMaxWidth(), Look.SOFT, I.add, small = true) { e.addSet(i) }
                    }
                }
            }
            item("end") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    if (w.items.isEmpty()) Nothing(I.gym, if (e.mode == Mode.ROUTINE) tr("Rutina vacía") else tr("Todo listo"), if (e.mode == Mode.ROUTINE) tr("Añade los ejercicios que quieras hacer, con sus series y repeticiones.") else tr("Añade el primer ejercicio. Se guarda solo, aunque cierres la app."))
                    Press(tr("Añadir ejercicio"), Modifier.fillMaxWidth(), icon = I.add) { e.leave(); Nav.go(Place.Choose(true) { e.add(it) }) }
                    if (w.items.size > 1) { Gap(8.dp); Press(tr("Reordenar"), Modifier.fillMaxWidth(), Look.SOFT, I.sort) { e.leave(); sorting = true } }
                    if (live) { Gap(8.dp); Press(tr("Cancelar entreno"), Modifier.fillMaxWidth(), Look.DANGER) { ask = Question(tr("¿Cancelar el entreno?"), tr("Se borrará todo lo apuntado hoy, también las series hechas. No se puede deshacer."), tr("Cancelar entreno"), true) { discard(c) } } }
                }
            }
        }
        if (live) Firm { RestBar() }
        if (e.focus != null) Firm { Keypad(e) } else Spacer(Modifier.navigationBarsPadding())
    }

    // --- Sheets
    if (more) Menu(null, listOf(
        if (w.pausedAt > 0) Option(tr("Seguir entreno"), I.play) { pause(false) } else Option(tr("Pausar entreno"), I.pause) { pause(true) },
        Option(tr("Cancelar entreno"), I.close, danger = true) { ask = Question(tr("¿Cancelar el entreno?"), tr("Se borrará todo lo apuntado hoy, también las series hechas. No se puede deshacer."), tr("Cancelar entreno"), true) { discard(c) } },
    )) { more = false }
    menu?.let { i ->
        val item = w.items.getOrNull(i)
        if (item == null) { menu = null; return@let }
        val x = Store.exercise(item.exercise)
        Menu(x.name, buildList {
            add(Option(tr("Ver ficha y técnica"), I.info) { Nav.go(Place.Info(x.id)) })
            if (x.kind.kg && x.kind.reps) add(Option(tr("Añadir calentamiento"), I.flame) { warmOf = i })
            e.before(item)?.takeIf { b -> b.sets.count { it.done } > item.sets.count { it.done } }?.let { b -> add(Option(tr("Copiar la última vez"), I.history, detail = b.sets.filter { it.done }.joinToString("  ") { phrase(x.kind, it, false) }) { e.copyLast(i, b) }) }
            add(Option(tr("Cambiar por otro ejercicio"), I.swap) { Nav.go(Place.Choose(false, x) { l -> e.replace(i, l[0]) }) })
            if (item.superset == null && w.items.size > 1) add(Option(tr("Hacer superserie con…"), I.link) { joinOf = i })
            if (item.superset != null) add(Option(tr("Sacar de la superserie"), I.link) { e.edit { Session.split(it, i) } })
            add(Option(tr("Descanso"), I.timer, detail = restText(item.rest)) { restOf = i })
            if (e.mode == Mode.ROUTINE && x.kind.kg && x.kind.reps) add(Option(if (item.progress) tr("Quitar subida automática") else tr("Subir peso automáticamente"), I.chart) { e.change(i) { it.copy(progress = !it.progress) } })
            add(Option(if (e.mode == Mode.ROUTINE) tr("Nota en la rutina") else tr("Nota de hoy"), I.note) { noteOf = i to false })
            add(Option(tr("Nota fija del ejercicio"), I.pin) { noteOf = i to true })
            if (x.kind.kg) add(Option(tr("Saltos de peso y barra"), I.plates) { prefsOf = x.id })
            if (w.items.size > 1) add(Option(tr("Reordenar"), I.sort) { sorting = true })
            add(Option(tr("Quitar ejercicio"), I.bin, true) { e.remove(i) })
        }) { menu = null }
    }
    typeOf?.let { key -> TypeSheet(e, key) { typeOf = null } }
    rpeOf?.let { key -> RpeSheet(w.items.flatMap { it.sets }.firstOrNull { it.key == key }?.rpe, { e.setRpe(key, it) }) { rpeOf = null } }
    restOf?.let { i -> w.items.getOrNull(i)?.let { item -> RestSheet(Store.exercise(item.exercise).name, item.rest, { r -> e.change(i) { it.copy(rest = r) } }) { restOf = null } } }
    noteOf?.let { (i, fixed) ->
        w.items.getOrNull(i)?.let { item ->
            if (fixed) WriteSheet(tr("Nota fija"), Store.prefs(item.exercise).note, tr("Asiento en el 4, agarre ancho…"), 5, onClose = { noteOf = null }) { Store.setPrefs(item.exercise, Store.prefs(item.exercise).copy(note = it)) }
            else WriteSheet(if (e.mode == Mode.ROUTINE) tr("Nota en la rutina") else tr("Nota de hoy"), item.note, tr("Escribe una nota"), 5, onClose = { noteOf = null }) { t -> e.change(i) { it.copy(note = t) } }
        }
    }
    joinOf?.let { i ->
        Sheet({ joinOf = null }, tr("Superserie con…")) {
            Dim(tr("Se hacen por turnos, y el descanso llega al acabar la ronda.")); Gap(8.dp)
            w.items.forEachIndexed { x, it -> if (x != i) ExerciseRow(Store.exercise(it.exercise)) { e.join(i, x); joinOf = null } }
        }
    }
    pastOf?.let { id -> PastSheet(Store.exercise(id)) { pastOf = null } }
    warmOf?.let { i -> WarmSheet(e, i) { warmOf = null } }
    prefsOf?.let { PrefsSheet(Store.exercise(it)) { prefsOf = null } }
    if (sorting) Sheet({ sorting = false }, tr("Reordenar"), scroll = false) {
        Sortable(w.items, { from, to -> e.edit { l -> Session.move(l, from, to) } }) { item -> val x = Store.exercise(item.exercise); Thumb(x, 40.dp); T(x.name, 15.5.sp, modifier = Modifier.weight(1f).padding(horizontal = 12.dp), lines = 1) }
        Gap(12.dp); Press(tr("Listo"), Modifier.fillMaxWidth()) { sorting = false }
    }
    ask?.let { Ask(it) { ask = null } }
}

// With a way back for a few seconds: one tap too many should not lose a whole workout.
private fun discard(c: android.content.Context) {
    val w = Store.live; Snack.now = null; Store.keepLive(null); Rest.skip(c); Nav.home()
    if (w != null && w.items.any { i -> i.sets.any { it.done } }) Snack.show(tr("Entreno cancelado"), tr("Deshacer")) { Store.keepLive(w); Rest.show(c); Nav.live() }
}

fun restText(r: Int?) = when (r) { null -> clock(Store.settings.rest.toLong()); 0 -> "No"; else -> clock(r.toLong()) }

/** The screen stays on, and the phone asks once for permission to tell when the rest ends. */
@Composable
private fun LiveEffects() {
    val c = LocalContext.current
    val v = LocalView.current
    val on = Store.settings.keepScreenOn
    DisposableEffect(on) { v.keepScreenOn = on; onDispose { v.keepScreenOn = false } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Rest.show(c) }
    LaunchedEffect(Unit) {
        val p = c.getSharedPreferences("rest", android.content.Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !p.getBoolean("asked", false)) {
            p.edit().putBoolean("asked", true).apply(); ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else Rest.show(c)
    }
}

/** The line on the left that holds a superset together. */
private fun Modifier.strip(group: Int?) = if (group == null) this else drawWithContent { drawContent(); drawRect(groupColor(group), size = Size(4.dp.toPx(), size.height)) }

@Composable
private fun Head(e: Editor, item: Item, x: Exercise, i: Int, onMenu: () -> Unit, onPast: () -> Unit, onRest: () -> Unit, onNote: (Boolean) -> Unit) = Column(Modifier.strip(item.superset).fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.tap { Nav.go(Place.Info(x.id)) }) { Thumb(x, 46.dp) }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            T(x.name, 17.sp, C.accent, bold = true, lines = 2, modifier = Modifier.tap { Nav.go(Place.Info(x.id)) })
            val goal = if (e.mode == Mode.LIVE && item.sets.any { it.plan != null }) target(item, x.kind) else null
            if (item.superset != null || goal != null) Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.superset != null) T(tr("Superserie {0}", 'A' + item.superset!! - 1), 13.sp, groupColor(item.superset!!), bold = true)
                if (goal != null) Dim((if (item.superset != null) " · " else "") + tr("Objetivo {0}", goal), lines = 1)
            }
        }
        if (e.mode != Mode.ROUTINE && Store.history.of(x.id).isNotEmpty()) Tool(I.history, tr("Últimas veces y récords"), tint = C.dim, size = 21.dp, onClick = onPast)
        Tool(I.more, tr("Opciones de {0}", x.name), onClick = onMenu)
    }
    Row(Modifier.padding(top = 6.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onRest).padding(vertical = 7.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(I.timer, null, Modifier.size(17.dp), tint = C.dim); T(tr(" Descanso: {0}", restText(item.rest).lowercase()), 14.sp, C.dim)
        }
        if (e.mode == Mode.ROUTINE && item.progress) { Spacer(Modifier.width(14.dp)); Icon(I.chart, null, Modifier.size(15.dp), tint = C.done); T(tr(" Sube sola"), 13.5.sp, C.done) }
    }
    val fixed = Store.prefs(x.id).note
    if (fixed.isNotEmpty()) NoteLine(I.pin, fixed) { onNote(true) }
    if (item.note.isNotEmpty()) NoteLine(I.note, item.note) { onNote(false) }
    else if (e.mode == Mode.LIVE) remember(item.exercise, Store.history) { e.before(item)?.note }?.takeIf { it.isNotEmpty() }?.let { T(tr("La última vez: {0}", it), 13.5.sp, C.faint, lines = 2, modifier = Modifier.padding(end = 12.dp, top = 2.dp)) }
    val advice = remember(item.exercise, item.sets, Store.prefs(x.id), pounds, item.progress, Store.history) { e.advice(item) }
    if (advice != null) Row(Modifier.padding(end = 12.dp, top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.soft).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (advice.why == Progression.Why.MORE_WEIGHT) I.up else I.bulb, null, Modifier.size(16.dp), tint = C.accent)
        Column(Modifier.padding(start = 10.dp)) { T(tr("Hoy: {0}{1} × {2}", if (x.kind == Kind.ASSISTED) "−" else "", kilos(advice.kg), advice.reps), 14.sp, bold = true); T(advice.text, 13.sp, C.dim, lines = 2) }
    }
}

@Composable
private fun NoteLine(icon: ImageVector, text: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().padding(end = 12.dp).tap(onClick = onClick).padding(vertical = 4.dp)) {
    Icon(icon, null, Modifier.padding(top = 2.dp).size(15.dp), tint = C.warm); T("  $text", 14.sp, lines = 4)
}

// The same widths in the headings and in every row.
private val BADGE = 44.dp
private val TICK = 52.dp
private val RPE = 46.dp

@Composable
private fun RowScope.Head(text: String, weight: Float) = T(text, 11.5.sp, C.faint, true, Modifier.weight(weight), 1, TextAlign.Center)
@Composable
private fun Columns(k: Kind, mode: Mode, group: Int?) = Row(Modifier.strip(group).fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    T(tr("SERIE"), 11.5.sp, C.faint, true, Modifier.width(BADGE), 1, TextAlign.Center)
    if (mode != Mode.ROUTINE) Head(tr("ANTERIOR"), 1.25f)
    for (x in cells(k)) Head(heading(x, k), 1f)
    if (mode != Mode.ROUTINE && Store.settings.showRpe) T(if (Store.settings.rir) "RIR" else "RPE", 11.5.sp, C.faint, true, Modifier.width(RPE), 1, TextAlign.Center)
    if (mode != Mode.ROUTINE) Box(Modifier.width(TICK), Alignment.Center) { Icon(I.check, tr("Hecha"), Modifier.size(15.dp), tint = C.faint) }
}

@Composable
private fun SetRow(e: Editor, item: Item, x: Exercise, s: WorkSet, j: Int, record: Boolean, onType: () -> Unit, onRpe: () -> Unit) {
    val c = LocalContext.current
    val v = LocalView.current
    val h = Store.history
    val before = remember(item.exercise, h) { e.before(item) }
    val advice = e.adviceOf(item, Store.prefs(x.id), pounds)
    val old = remember(item.sets, before) { Session.previous(before, item.sets, j) }
    val hint = e.hintsOf(item, before, advice)[j]
    Swipe({ e.dropSet(s.key) }, Modifier.strip(item.superset)) {
        Row(Modifier.fillMaxWidth().background(if (s.done && e.mode != Mode.ROUTINE) C.doneRow else C.bg).padding(horizontal = 10.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            val n = item.sets.take(j + 1).count { it.type != SetType.WARMUP && it.type != SetType.DROP }
            Box(Modifier.width(BADGE).height(44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = tr("Tipo de serie"), onClick = onType), Alignment.Center) {
                T(s.type.letter.ifEmpty { "$n" }, 16.sp, typeColor(s.type), bold = true)
                if (record) Icon(I.trophy, tr("Récord"), Modifier.align(Alignment.TopEnd).padding(3.dp).size(13.dp), tint = C.warm)
            }
            if (e.mode != Mode.ROUTINE) { val last = old?.let { phrase(x.kind, it, false) } ?: "–"; T(last, if (last.length > 10) 11.5.sp else if (last.length > 8) 13.sp else 14.sp, C.dim, modifier = Modifier.weight(1.25f).tap(tr("Copiar lo de la última vez")) { e.copyBefore(s.key) }.padding(vertical = 12.dp), lines = 1, align = TextAlign.Center, tab = true) }
            for (cell in cells(x.kind)) ValueCell(e, s, x.kind, cell, shown(cell, x.kind, hint), Modifier.weight(1f))
            if (e.mode != Mode.ROUTINE && Store.settings.showRpe) Box(Modifier.width(RPE).height(44.dp).tap(tr("Esfuerzo"), onClick = onRpe), Alignment.Center) {
                T(s.rpe?.let { if (Store.settings.rir) short(10 - it, 1) else short(it, 1) } ?: "–", 15.sp, if (s.rpe == null) C.faint else C.text, tab = true)
            }
            if (e.mode != Mode.ROUTINE) Box(Modifier.width(TICK).height(48.dp).tap(if (s.done) tr("Desmarcar la serie") else tr("Marcar la serie"), Role.Checkbox) {
                val ok = e.tick(c, s.key)
                v.performHapticFeedback(if (!ok) HapticFeedbackConstants.LONG_PRESS else if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
            }, Alignment.Center) {
                Box(Modifier.size(width = 38.dp, height = 34.dp).clip(RoundedCornerShape(10.dp)).background(if (s.done) C.done else C.high), Alignment.Center) { Icon(I.check, if (s.done) tr("Hecha") else tr("Sin hacer"), Modifier.size(20.dp), tint = if (s.done) C.bg else C.dim) }
            }
        }
    }
}

fun typeColor(t: SetType) = when (t) { SetType.NORMAL -> C.text; SetType.WARMUP -> C.warm; SetType.DROP -> C.drop; SetType.FAILURE -> C.fail; SetType.DELOAD -> C.dim }

@Composable
private fun ValueCell(e: Editor, s: WorkSet, k: Kind, cell: Cell, hint: String, modifier: Modifier) {
    val on = e.focus?.let { it.set == s.key && it.cell == cell } == true
    val typed = e.typing(s.key, cell)?.let { if (com.nutrigym.training.Numbers.english) it.replace(',', '.') else it }
    val text = when { typed == null || cell == Cell.TIME -> shown(cell, k, s); else -> typed }
    Box(
        modifier.padding(horizontal = 4.dp).height(42.dp).clip(RoundedCornerShape(10.dp)).background(if (s.done && e.mode != Mode.ROUTINE && !on) Color.Transparent else C.card)
            .let { if (on) it.border(2.dp, C.accent, RoundedCornerShape(10.dp)) else it }.tap(heading(cell, k).lowercase()) { e.touch(s.key, cell) }, Alignment.Center,
    ) {
        if (on && cell == Cell.TIME && e.watch > 0) Watch(e.watch)
        // Just touched: the number is marked, and the first digit replaces it.
        else T(text.ifEmpty { hint.ifEmpty { if (e.mode == Mode.ROUTINE) "–" else "" } }, if (maxOf(text.length, if (text.isEmpty()) hint.length else 0).let { it > 5 || it > 4 && LocalDensity.current.fontScale > 1.15f }) 13.5.sp else 17.sp, if (text.isEmpty()) C.faint else C.text, text.isNotEmpty(), Modifier.let { if (on && typed == null && text.isNotEmpty()) it.clip(RoundedCornerShape(4.dp)).background(C.accent.copy(alpha = .35f)).padding(horizontal = 4.dp) else it }, 1, tab = true)
    }
}

@Composable
private fun Watch(from: Long) {
    var now by remember { mutableIntStateOf(0) }
    Seen(from) { while (true) { val ms = SystemClock.elapsedRealtime() - from; now = (ms / 1000).toInt(); delay(1005 - ms % 1000) } }
    T(clock(now.toLong()), 17.sp, C.accent, true, tab = true)
}

/** To the left until it goes away. */
@Composable
private fun Swipe(onAway: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val width = remember { floatArrayOf(1f) }
    val far by remember { derivedStateOf { x.value < -60 } }
    Box(modifier.drawBehind { if (x.value < 0) { width[0] = size.width; drawRect(Color(0xFF7A1F28), Offset(size.width + x.value, 0f), Size(-x.value, size.height)) } }) {
        if (far) Icon(I.bin, null, Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).size(22.dp), tint = C.text)
        Box(Modifier.offset { IntOffset(x.value.roundToInt(), 0) }.draggable(
            rememberDraggableState { d -> scope.launch { x.snapTo((x.value + d).coerceAtMost(0f)) } }, Orientation.Horizontal,
            onDragStopped = { if (x.value < -width[0] * .4f) { x.animateTo(-width[0]); onAway(); x.snapTo(0f) } else x.animateTo(0f) },
        )) { content() }
    }
}

/** What is left of the rest, without covering the workout. */
@Composable
private fun RestBar() {
    val end = Rest.end
    if (end == 0L) return
    val c = LocalContext.current
    val now = tick(end)
    val left = (end - now).coerceAtLeast(0)
    Column(Modifier.fillMaxWidth().background(C.soft)) {
        Canvas(Modifier.fillMaxWidth().height(3.dp)) { drawRect(C.high); drawRect(C.accent, size = Size(size.width * left / Rest.total.coerceAtLeast(1), size.height)) }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Press("−15", look = Look.SOFT, small = true) { Rest.add(c, -15) }
            T(clock((left + 999) / 1000), 26.sp, bold = true, modifier = Modifier.weight(1f), align = TextAlign.Center, tab = true)
            Press("+15", look = Look.SOFT, small = true) { Rest.add(c, 15) }
            Spacer(Modifier.width(8.dp))
            Press(tr("Saltar"), look = Look.SOFT, small = true) { Rest.pass(c) }
        }
    }
}

// --- The keypad

@Composable
private fun RowScope.KeyBox(text: String = "", icon: ImageVector? = null, label: String? = null, color: Color = C.card, ink: Color = C.text, weight: Float = 1f, onClick: () -> Unit) {
    val v = LocalView.current
    Box(Modifier.weight(weight).padding(3.dp).height(52.dp).clip(RoundedCornerShape(12.dp)).background(color).clickable(role = Role.Button, onClickLabel = label) { v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onClick() }, Alignment.Center) {
        if (icon != null) Icon(icon, label, Modifier.size(23.dp), tint = ink) else T(text, if (text.length > 2) 15.sp else 22.sp, ink, text.length > 2, lines = 1)
    }
}

@Composable
private fun Keypad(e: Editor) {
    val c = LocalContext.current
    val now = e.current ?: return
    val x = now.third
    val cell = e.focus?.cell ?: return
    Column(Modifier.fillMaxWidth().background(Color(0xFF0B0B0C)).navigationBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp)) {
        val loads = cell == Cell.KG && (x.gear == Gear.BARBELL || x.gear == Gear.MACHINE)
        if (e.plates && loads) {
            val l = e.plateLoad()
            if (l == null) Dim(tr("Escribe un peso para ver los discos"), Modifier.padding(12.dp)) else PlateView(l, barOf(x.id))
        }
        Row {
            for (k in "123") KeyBox("$k") { e.press(k) }
            KeyBox(icon = I.backspace, label = tr("Borrar"), color = C.high) { e.erase() }
        }
        Row {
            for (k in "456") KeyBox("$k") { e.press(k) }
            KeyBox(icon = I.minus, label = tr("Menos"), color = C.high, weight = .5f) { e.step(-1) }
            KeyBox(icon = I.add, label = tr("Más"), color = C.high, weight = .5f) { e.step(1) }
        }
        Row {
            for (k in "789") KeyBox("$k") { e.press(k) }
            when {
                loads -> KeyBox(tr("Discos"), color = if (e.plates) C.soft else C.high, ink = if (e.plates) C.accent else C.text) { e.plates = !e.plates }
                cell == Cell.REPS && e.mode == Mode.ROUTINE -> KeyBox("8-12", label = tr("Intervalo"), color = C.high) { e.press('-') }
                cell == Cell.TIME && e.mode == Mode.LIVE -> KeyBox(icon = if (e.watch > 0) I.pause else I.play, label = tr("Cronómetro"), color = if (e.watch > 0) C.accent else C.high, ink = if (e.watch > 0) C.onAccent else C.text) { if (e.watch > 0) e.stopWatch() else e.startWatch() }
                else -> KeyBox(tr("Vaciar"), color = C.high) { e.clear() }
            }
        }
        Row {
            if (cell == Cell.KG || cell == Cell.DIST) KeyBox(if (com.nutrigym.training.Numbers.english) "." else ",") { e.press(',') } else KeyBox(icon = I.down, label = tr("Cerrar teclado")) { e.leave() }
            KeyBox("0") { e.press('0') }
            if (cell == Cell.KG || cell == Cell.DIST) KeyBox(icon = I.down, label = tr("Cerrar teclado")) { e.leave() } else KeyBox("00") { e.press('0'); e.press('0') }
            if (e.last && e.mode != Mode.ROUTINE) KeyBox(icon = I.check, label = tr("Hecha"), color = C.done, ink = C.bg) { e.next(c) } else KeyBox(tr("Sigue"), color = C.accent, ink = C.onAccent) { e.next(c) }
        }
    }
}

private val PLATE = mapOf(25.0 to 0xFFE0453A, 20.0 to 0xFF3D7BE0, 15.0 to 0xFFEFC02F, 10.0 to 0xFF3FB062, 5.0 to 0xFFE9E9EC, 2.5 to 0xFF55555C, 1.25 to 0xFF9A9AA2, 45.0 to 0xFF3D7BE0, 35.0 to 0xFFEFC02F)

/** One side of the bar, with the colours of the competition plates. */
@Composable
fun PlateView(l: Plates.Load, barKilos: Double) {
    val m = rememberTextMeasurer()
    val say = if (l.side.isEmpty()) if (barKilos > 0) tr("Solo la barra") else tr("Sin discos") else l.side.groupBy { it }.entries.joinToString(" + ") { (p, n) -> if (n.size > 1) "${n.size}×${short(p)}" else short(p) } + tr(" por lado")
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).semantics { contentDescription = say }) {
        Row(verticalAlignment = Alignment.CenterVertically) { T(say, 16.sp, bold = true, modifier = Modifier.weight(1f), lines = 2); if (barKilos > 0) Dim(tr("Barra de {0}", kilos(barKilos))) }
        if (l.missing != 0.0) T(tr("Con tus discos, lo más cerca es {0} {1}", short(l.total), unit), 13.5.sp, C.warm)
        Gap(6.dp)
        Canvas(Modifier.fillMaxWidth().height(86.dp)) {
            val mid = size.height / 2
            drawRoundRect(Color(0xFF8A8A92), Offset(0f, mid - 4.dp.toPx()), Size(size.width, 8.dp.toPx()), CornerRadius(4.dp.toPx()))
            drawRoundRect(Color(0xFFB9B9C0), Offset(30.dp.toPx(), mid - 12.dp.toPx()), Size(8.dp.toPx(), 24.dp.toPx()), CornerRadius(3.dp.toPx()))
            var x = 42.dp.toPx()
            val top = (l.side.maxOrNull() ?: 1.0)
            for (p in l.side) {
                val h = size.height * (.42f + .58f * Math.sqrt(p / maxOf(top, 20.0)).toFloat())
                val w = (if (p >= 10) 26.dp else 22.dp).toPx().coerceAtMost((size.width - 60.dp.toPx()) / l.side.size)
                val col = Color(PLATE[p] ?: 0xFF77777F)
                drawRoundRect(col, Offset(x, mid - h / 2), Size(w - 2.dp.toPx(), h), CornerRadius(4.dp.toPx()))
                val t = m.measure(short(p), TextStyle(fontSize = if (short(p).length > 3) 8.sp else 10.sp, fontWeight = FontWeight.Bold, color = if (p in setOf(15.0, 35.0, 5.0, 1.25)) Color.Black else Color.White))
                drawText(t, topLeft = Offset(x + (w - 2.dp.toPx() - t.size.width) / 2, mid - t.size.height / 2))
                x += w
            }
        }
    }
}

// --- The small sheets

@Composable
private fun TypeSheet(e: Editor, key: Int, onClose: () -> Unit) = Sheet(onClose, tr("Tipo de serie")) {
    val now = e.workout.items.flatMap { it.sets }.firstOrNull { it.key == key }?.type
    val why = mapOf(SetType.NORMAL to tr("La de siempre"), SetType.WARMUP to tr("No cuenta para los récords ni las gráficas"), SetType.DROP to tr("Justo después de otra, con menos peso"), SetType.FAILURE to tr("Hasta no poder hacer ni una más"), SetType.DELOAD to tr("Más suave a propósito: no cuenta para los récords ni las gráficas"))
    for (t in SetType.entries) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (t == now) C.high else Color.Transparent).clickable { e.setType(key, t); onClose() }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp), Alignment.Center) { T(t.letter.ifEmpty { "1" }, 18.sp, typeColor(t), bold = true) }
        Column(Modifier.padding(start = 10.dp)) { T(t.es, 16.sp); Dim(why.getValue(t)) }
    }
    Gap(6.dp)
    Press(tr("Quitar serie"), Modifier.fillMaxWidth(), Look.DANGER, I.bin) { onClose(); e.dropSet(key) }
}

@Composable
private fun RpeSheet(now: Double?, onPick: (Double?) -> Unit, onClose: () -> Unit) {
    val rir = Store.settings.rir
    Sheet(onClose, if (rir) tr("Repeticiones en reserva") else tr("Esfuerzo percibido (RPE)")) {
        val say = mapOf(10.0 to tr("No podías ni una más"), 9.5 to tr("Quizá una más"), 9.0 to tr("Podías hacer 1 más"), 8.5 to tr("Podías hacer 1 o 2 más"), 8.0 to tr("Podías hacer 2 más"), 7.5 to tr("Podías hacer 2 o 3 más"), 7.0 to tr("Podías hacer 3 más"), 6.0 to tr("Podías hacer 4 o más"))
        for ((v, t) in say) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (v == now) C.high else Color.Transparent).clickable { onPick(v); onClose() }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            T(short(if (rir) 10 - v else v, 1), 18.sp, C.accent, true, Modifier.width(52.dp)); T(t, 15.sp)
        }
        if (now != null) Press(tr("Quitar"), Modifier.fillMaxWidth(), Look.PLAIN) { onPick(null); onClose() }
    }
}

@Composable
fun RestSheet(name: String, now: Int?, onPick: (Int?) -> Unit, onClose: () -> Unit) = Sheet(onClose, tr("Descanso")) {
    Dim(name, lines = 1); Gap(14.dp)
    val v = now ?: Store.settings.rest
    Row(Modifier.fillMaxWidth(), Arrangement.Center) { Stepper(if (v == 0) "No" else clock(v.toLong()), { onPick((v - 15).coerceAtLeast(0)) }, { onPick((v + 15).coerceAtMost(900)) }) }
    Gap(16.dp)
    for (line in listOf(listOf(null, 0, 30, 45), listOf(60, 75, 90, 120), listOf(150, 180, 240, 300))) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
        for (r in line) Chip(if (r == null) tr("General") else if (r == 0) "No" else clock(r.toLong()), r == now, Modifier.weight(1f)) { onPick(r) }
    }
    Gap(8.dp)
    Press(tr("Listo"), Modifier.fillMaxWidth(), onClick = onClose)
}

@Composable
private fun WarmSheet(e: Editor, i: Int, onClose: () -> Unit) = Sheet(onClose, tr("Calentamiento")) {
    val l = remember { e.warmups(i) }
    if (l.isEmpty()) Dim(tr("Escribe antes el peso de la primera serie, y que sea más que la barra vacía."), size = 15.sp)
    else {
        Dim(tr("Para llegar a tu primera serie. Los porcentajes se cambian en Ajustes.")); Gap(10.dp)
        for (s in l) Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) { T(SetType.WARMUP.letter, 16.sp, C.warm, true, Modifier.width(34.dp)); T("${kilos(s.kg!!)} × ${s.reps}", 16.sp, tab = true) }
        Gap(12.dp)
        Press(tr("Añadir {0} series", l.size), Modifier.fillMaxWidth()) { e.addWarmups(i, l); onClose() }
    }
}

/** The last times of an exercise, without leaving the workout. */
@Composable
private fun PastSheet(x: Exercise, onClose: () -> Unit) = Sheet(onClose, x.name) {
    val best = Store.history.marks(x.id).best
    if (best.isNotEmpty()) Dim(best.entries.sortedBy { it.key }.joinToString(" · ") { (b, v) -> "${b.es} ${recordText(b, v)}".replace(' ', '\u00A0') })
    for ((w, i) in Store.history.of(x.id).take(5)) {
        Gap(14.dp); Row { T(ago(w.start).cap(), 15.sp, bold = true, modifier = Modifier.weight(1f)); Dim(w.title, lines = 1) }
        T(i.sets.filter { it.type != SetType.WARMUP }.joinToString("   ") { phrase(x.kind, it, false) + if (it.type == SetType.NORMAL) "" else " ${it.type.letter}" }, 15.sp, C.dim, tab = true)
        if (i.note.isNotEmpty()) Dim(i.note)
    }
}

/** How much the weight grows with each touch, and what its bar weighs. */
@Composable
fun PrefsSheet(x: Exercise, onClose: () -> Unit) = Sheet(onClose, tr("Saltos de peso y barra")) {
    val p = Store.prefs(x.id)
    val k = if (pounds) com.nutrigym.training.Units.LB else 1.0
    Dim(x.name); Gap(14.dp)
    T(tr("Cada salto"), 15.sp, bold = true); Gap(8.dp)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        Chip(tr("General"), p.step == null) { Store.setPrefs(x.id, p.copy(step = null)) }
        for (s in if (pounds) listOf(1.0, 2.5, 5.0, 10.0, 20.0) else listOf(.5, 1.0, 1.25, 2.0, 2.5, 4.0, 5.0, 10.0)) Chip("${short(s)} $unit", p.step != null && kotlin.math.abs(p.step!! - s * k) < .001) { Store.setPrefs(x.id, p.copy(step = s * k)) }
    }
    if (x.gear == Gear.BARBELL || x.gear == Gear.MACHINE) {
        Gap(18.dp); T(if (x.gear == Gear.BARBELL) tr("Peso de la barra") else tr("Peso de la máquina sin discos"), 15.sp, bold = true); Gap(8.dp)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            Chip(if (x.gear == Gear.BARBELL) "General (${kilos(Store.settings.barKg)})" else tr("Sin contar"), p.bar == null) { Store.setPrefs(x.id, p.copy(bar = null)) }
            for (s in if (pounds) listOf(15.0, 25.0, 35.0, 45.0, 55.0) else listOf(5.0, 8.0, 10.0, 12.0, 15.0, 20.0, 25.0)) Chip("${short(s)} $unit", p.bar != null && kotlin.math.abs(p.bar!! - s * k) < .001) { Store.setPrefs(x.id, p.copy(bar = s * k)) }
        }
    }
    Gap(20.dp); Press(tr("Listo"), Modifier.fillMaxWidth(), onClick = onClose)
}

/** A short list whose rows are dragged by the handle. */
@Composable
fun <T> Sortable(items: List<T>, onMove: (Int, Int) -> Unit, most: androidx.compose.ui.unit.Dp = 520.dp, row: @Composable RowScope.(T) -> Unit) {
    val h = with(LocalDensity.current) { 58.dp.toPx() }
    var from by remember { mutableIntStateOf(-1) }
    var y by remember { mutableFloatStateOf(0f) }
    val to = if (from < 0) -1 else (from + y / h).roundToInt().coerceIn(0, items.lastIndex)
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = most), userScrollEnabled = from < 0) {
        items(items.size) { i ->
            val push = when { from < 0 || i == from -> 0f; i in (from + 1)..to -> -h; i in to until from -> h; else -> 0f }
            Row(Modifier.fillMaxWidth().height(58.dp).zIndex(if (i == from) 1f else 0f).graphicsLayer { translationY = if (i == from) y else push }.clip(RoundedCornerShape(12.dp)).background(if (i == from) C.high else C.card).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                row(items[i])
                Box(Modifier.size(52.dp).pointerInput(items) {
                    detectDragGestures({ from = i; y = 0f }, { val a = from; val b = (from + y / h).roundToInt().coerceIn(0, items.lastIndex); from = -1; y = 0f; if (a != b) onMove(a, b) }, { from = -1; y = 0f }) { ch, d -> ch.consume(); y += d.y }
                }, Alignment.Center) { Icon(I.grip, tr("Arrastrar"), Modifier.size(22.dp), tint = C.dim) }
            }
        }
    }
}
