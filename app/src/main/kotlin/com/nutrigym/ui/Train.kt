package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Files
import com.nutrigym.Rest
import com.nutrigym.Store
import com.nutrigym.training.Folder
import com.nutrigym.training.Gear
import com.nutrigym.training.Item
import com.nutrigym.training.Library
import com.nutrigym.training.Muscle
import com.nutrigym.training.Planner
import com.nutrigym.training.Routine
import com.nutrigym.training.SetType
import com.nutrigym.training.estimate

/** Starts, or asks what to do with the workout that was already going on. */
class Starter(val c: android.content.Context) { var ask by mutableStateOf<Question?>(null) }
@Composable
fun rememberStarter(): Starter { val c = LocalContext.current.applicationContext; val s = remember { Starter(c) }; s.ask?.let { Ask(it) { s.ask = null } }; return s }
fun Starter.go(start: () -> Unit) {
    if (Store.live == null) { start(); Nav.live() }
    else ask = Question(tr("Ya hay un entreno en marcha"), tr("Si empiezas otro, se pierde lo que has apuntado en «{0}».", Store.live!!.title.ifEmpty { tr("Entreno") }), tr("Descartarlo y empezar"), true) { Snack.now = null; Store.keepLive(null); Rest.skip(c); start(); Nav.live() }
}

@Composable
fun TrainTab() {
    val c = LocalContext.current
    val starter = rememberStarter()
    var menu by remember { mutableStateOf<Routine?>(null) }
    var sortOf by remember { mutableStateOf<Routine?>(null) }
    var folderMenu by remember { mutableStateOf<Folder?>(null) }
    var moving by remember { mutableStateOf<Routine?>(null) }
    var naming by remember { mutableStateOf<Pair<Folder?, Routine?>?>(null) }
    var ask by remember { mutableStateOf<Question?>(null) }
    val routines = Store.routines
    val next = remember(routines, Store.history) { Store.suggested()?.id }
    Page(tr("Entrenar"), actions = { Tool(I.folder, tr("Carpeta nueva")) { naming = null to null }; Tool(I.timer, tr("Relojes y calculadoras")) { Nav.go(Place.Tools()) } }) {
        Scroll {
            item("top") {
                Press(if (Store.live != null) tr("Volver al entreno") else tr("Entreno vacío"), Modifier.fillMaxWidth(), icon = if (Store.live != null) I.play else I.add) { if (Store.live != null) Nav.live() else starter.go { Store.startEmpty() } }
                if (routines.isEmpty()) Ways()
                Title(tr("Mis rutinas"))
                if (routines.isEmpty()) Nothing(I.gym, tr("Aún no tienes rutinas"), tr("Crea la tuya, coge un programa hecho en Explorar o pide un plan a tu medida."))
            }
            fun list(l: List<Routine>) = items(l, { it.id }, { 1 }) { r -> RoutineCard(r, r.id == next, { starter.go { Store.startRoutine(r) } }) { menu = r } }
            for (f in Store.folders) {
                val inside = routines.filter { it.folder == f.id }
                item("f" + f.id) {
                    Row(Modifier.fillMaxWidth().tap(if (f.open) tr("Plegar") else tr("Abrir")) { Store.saveFolder(f.copy(open = !f.open)) }.padding(top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (f.open) I.down else I.next, null, Modifier.size(18.dp), tint = C.dim); T("  ${f.title}", 16.sp, bold = true, modifier = Modifier.weight(1f), lines = 1); Dim("${inside.size}"); Tool(I.more, tr("Opciones de {0}", f.title), size = 20.dp, tint = C.dim) { folderMenu = f }
                    }
                }
                if (f.open) list(inside)
            }
            val loose = routines.filter { r -> Store.folders.none { it.id == r.folder } }
            if (Store.folders.isNotEmpty() && loose.isNotEmpty()) item("loose") { T(tr("Sin carpeta"), 16.sp, C.dim, true, Modifier.padding(top = 14.dp, bottom = 10.dp)) }
            list(loose)
            // With routines, what matters is starting one: the ways to get more go below.
            if (routines.isNotEmpty()) item("more") { Title(tr("Más rutinas")); Ways() }
        }
    }
    sortOf?.let { r ->
        val near = Store.routines.filter { it.folder == r.folder }
        Sheet({ sortOf = null }, tr("Reordenar"), scroll = false) {
            Sortable(near, { from, to -> Store.reorderRoutines(r.folder, from, to) }) { x -> T(x.title, 15.5.sp, modifier = Modifier.weight(1f).padding(horizontal = 8.dp), lines = 1) }
            Gap(12.dp); Press(tr("Listo"), Modifier.fillMaxWidth()) { sortOf = null }
        }
    }
    menu?.let { r ->
        val near = routines.filter { it.folder == r.folder }
        Menu(r.title, buildList {
            add(Option(tr("Empezar en semana ligera"), I.flame, detail = tr("mitad de series")) { starter.go { Store.startRoutine(r, true) } })
            add(Option(tr("Editar"), I.pen) { Nav.go(Place.Edit(Editor.routine(r))) })
            add(Option(tr("Duplicar"), I.copy) { Store.saveRoutine(r.copy(id = Store.newId(), title = r.title + tr(" (copia)"))) })
            add(Option(tr("Compartir"), I.share) { Files.shareText(c, routineText(r)) })
            add(Option(tr("Mover a una carpeta"), I.folder) { if (Store.folders.isEmpty()) naming = null to r else moving = r })
            if (near.size > 1) add(Option(tr("Reordenar"), I.sort, detail = tr("arrastrando")) { sortOf = r })
            add(Option(tr("Borrar"), I.bin, true) { Store.deleteRoutine(r.id); Snack.show(tr("Rutina borrada"), tr("Deshacer")) { Store.saveRoutine(r) } })
        }) { menu = null }
    }
    folderMenu?.let { f ->
        Menu(f.title, listOf(
            Option(tr("Cambiar nombre"), I.pen) { naming = f to null },
            Option(tr("Borrar solo la carpeta"), I.folder) { Store.deleteFolder(f.id) },
            Option(tr("Borrar carpeta y rutinas"), I.bin, true) { ask = Question(tr("¿Borrar «{0}» y sus rutinas?", f.title), tr("Los entrenos que ya hiciste se quedan en tu historial."), tr("Borrar"), true) { Store.deleteFolder(f.id, true) } },
        )) { folderMenu = null }
    }
    moving?.let { r ->
        Menu(tr("Mover «{0}»", r.title), Store.folders.filter { it.id != r.folder }.map { f -> Option(f.title, I.folder) { Store.saveRoutine(r.copy(folder = f.id)) } } + listOfNotNull(if (r.folder != null) Option(tr("Sin carpeta"), I.close) { Store.saveRoutine(r.copy(folder = null)) } else null, Option(tr("Carpeta nueva"), I.add) { naming = null to r })) { moving = null }
    }
    naming?.let { (f, r) ->
        WriteSheet(if (f == null) tr("Carpeta nueva") else tr("Cambiar nombre"), f?.title ?: "", tr("Nombre de la carpeta"), onClose = { naming = null }) { t ->
            if (t.isNotEmpty()) { val x = f?.copy(title = t) ?: Folder(Store.newId(), t, (Store.folders.maxOfOrNull { it.order } ?: 0) + 1); Store.saveFolder(x); if (r != null) Store.saveRoutine(r.copy(folder = x.id)) }
        }
    }
    ask?.let { Ask(it) { ask = null } }
}

@Composable
private fun Ways() = Column {
                Gap(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Press(tr("Rutina nueva"), Modifier.weight(1f), Look.SOFT, I.note) { Nav.go(Place.Edit(Editor.routine(null))) }
                    Press(tr("Explorar"), Modifier.weight(1f), Look.SOFT, I.compass) { Nav.go(Place.Explore) }
                }
                Gap(10.dp)
                Box2(color = C.soft, onClick = { Nav.go(Place.Coach) }) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(I.wand, null, Modifier.size(26.dp), tint = C.accent); Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { T(tr("Plan a tu medida"), 16.sp, bold = true); Dim(tr("Entreno, calorías y medidas según tus datos")) }; Icon(I.next, null, Modifier.size(20.dp), tint = C.dim) } }
}

@Composable
private fun RoutineCard(r: Routine, next: Boolean, onStart: () -> Unit, onMenu: () -> Unit) = Box2(Modifier.padding(bottom = 12.dp), pad = 0.dp, onClick = { Nav.go(Place.Plan(r, true)) }) {
    Row(Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) { T(r.title, 17.sp, bold = true, modifier = Modifier.weight(1f), lines = 1); if (next) Badge(tr("Te toca")); Tool(I.more, tr("Opciones de {0}", r.title), size = 20.dp, tint = C.dim, onClick = onMenu) }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
        Dim(Store.names(r.items).ifEmpty { tr("Sin ejercicios") }, lines = 2)
        Gap(12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Dim(tr("{0} min aprox.", estimate(r.items, Store.settings.rest))); Store.lastTime(r.id)?.let { Dim(tr("Última vez {0}", ago(it))) } }
            Press(tr("Empezar"), small = true, onClick = onStart)
        }
    }
}

private fun routineText(r: Routine) = buildString {
    append(r.title + "\n"); if (r.notes.isNotEmpty()) append(r.notes + "\n")
    for (i in r.items) append("\n• ${Store.exercise(i.exercise).name}: ${target(i, Store.exercise(i.exercise).kind)}${if (i.superset != null) tr(" (superserie {0})", 'A' + i.superset!! - 1) else ""}")
}

// --- A routine, own or from a programme, before starting it

@Composable
fun RoutineScreen(p: Place.Plan) {
    val r = if (p.own) Store.routines.firstOrNull { it.id == p.routine.id } ?: return else p.routine
    val starter = rememberStarter()
    Page(r.title, Nav::back, actions = { if (p.own) Tool(I.pen, tr("Editar")) { Nav.go(Place.Edit(Editor.routine(r))) } }, bottom = {
        Press(tr("Empezar"), Modifier.fillMaxWidth(), icon = I.play) { starter.go { Store.startRoutine(r) } }
        if (!p.own) { Gap(8.dp); Press(tr("Guardar en mis rutinas"), Modifier.fillMaxWidth(), Look.SOFT) { Store.saveRoutine(r.copy(id = Store.newId(), folder = null)); Snack.show(tr("Guardada en Mis rutinas")) } }
    }) {
        Scroll(end = 20.dp) {
            item {
                Dim(tr("{0} ejercicios · {1} series · {2} min aprox.", r.items.size, r.items.sumOf { i -> i.sets.count { it.type != SetType.WARMUP } }, estimate(r.items, Store.settings.rest)))
                if (r.notes.isNotEmpty()) { Gap(8.dp); T(r.notes) }
                Gap(10.dp)
            }
            lines(r.items)
            item { Title(tr("Series por músculo")); Box2 { MuscleList(remember(r) { planned(r.items) }) } }
        }
    }
}

private fun LazyListScope.lines(l: List<Item>) = items(l.size) { n ->
    val i = l[n]; val e = Store.exercise(i.exercise)
    ExerciseRow(e, target(i, e.kind) + tr(" · descanso {0}", restText(i.rest).lowercase()) + if (i.superset != null) tr(" · superserie {0}", 'A' + i.superset!! - 1) else "") { Nav.go(Place.Info(e.id)) }
}

private fun planned(l: List<Item>): Map<Muscle, Double> { val m = HashMap<Muscle, Double>(); for (i in l) { val e = Store.exercise(i.exercise); val n = i.sets.count { it.type != SetType.WARMUP }.toDouble(); m.merge(e.main, n, Double::plus); for (x in e.also) m.merge(x, n / 2, Double::plus) }; return m }

// --- Programmes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen() {
    var level by rememberSaveable { mutableStateOf<String?>(null) }
    var place by rememberSaveable { mutableStateOf<String?>(null) }
    val all = Store.programs
    Page(tr("Explorar"), Nav::back) {
        Scroll(end = 40.dp) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (l in all.map { it.level }.distinct()) Chip(l, l == level) { level = if (l == level) null else l }; for (l in all.map { it.place }.distinct()) Chip(l, l == place) { place = if (l == place) null else l } }
                Gap(14.dp)
            }
            val l = all.filter { (level == null || it.level == level) && (place == null || it.place == place) }
            items(l, { it.id }) { p ->
                Box2(Modifier.padding(bottom = 12.dp), onClick = { Nav.go(Place.ProgramInfo(p)) }) {
                    T(p.title, 17.sp, bold = true); Gap(3.dp)
                    Dim("${p.level} · ${p.goal} · ${count(p.days, "entreno")}"); Gap(8.dp); T(p.text, 14.sp, C.dim, lines = 3)
                }
            }
            if (l.isEmpty()) item { Centre(tr("No hay programas con esos filtros.")) }
        }
    }
}

@Composable
fun ProgramScreen(p: Library.Program) {
    Page(p.title, Nav::back, bottom = {
        Press(tr("Guardar el programa"), Modifier.fillMaxWidth(), icon = I.folder) { Store.addFolder(p.title, p.routines.map { r -> r.copy(items = r.items.map { i -> i.copy(progress = Store.exercise(i.exercise).kind.let { it.kg && it.reps }) }) }); Nav.home(1); Snack.show(tr("Guardado en Mis rutinas")) }
    }) {
        Scroll(end = 20.dp) {
            item { Dim("${p.level} · ${p.goal} · ${p.place}"); Gap(8.dp); T(p.text); Gap(14.dp) }
            days(p.routines)
            item { Title(tr("Series por semana")); Box2 { MuscleList(remember(p) { planned(p.routines.flatMap { it.items }) }, 12) } }
        }
    }
}

internal fun LazyListScope.days(l: List<Routine>) = items(l, { it.id }) { r ->
    Box2(Modifier.padding(bottom = 12.dp), onClick = { Nav.go(Place.Plan(r, false)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) { T(r.title, 17.sp, bold = true, modifier = Modifier.weight(1f)); Dim("${estimate(r.items, Store.settings.rest)} min"); Icon(I.next, null, Modifier.size(18.dp), tint = C.faint) }
        Gap(6.dp)
        for (i in r.items) { val e = Store.exercise(i.exercise); Row(Modifier.padding(vertical = 2.dp)) { T(e.name, 14.sp, C.dim, modifier = Modifier.weight(1f), lines = 1); T("  " + target(i, e.kind), 14.sp, C.dim, tab = true) } }
    }
}

@Composable fun Bullet(n: Int) = Box(Modifier.size(26.dp).clip(CircleShape).background(C.soft), Alignment.Center) { T("$n", 13.sp, C.accent, true) }
