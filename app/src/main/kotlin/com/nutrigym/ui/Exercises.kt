package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Store
import com.nutrigym.training.Best
import com.nutrigym.training.Exercise
import com.nutrigym.training.Gear
import com.nutrigym.training.History
import com.nutrigym.training.Kind
import com.nutrigym.training.Library
import com.nutrigym.training.Muscle
import com.nutrigym.training.Pattern
import com.nutrigym.training.grouped
import com.nutrigym.training.round
import com.nutrigym.training.short

@Composable
fun ChooseScreen(p: Place.Choose, title: String = if (p.like != null) tr("Cambiar ejercicio") else if (p.many) tr("Añadir ejercicios") else tr("Elegir ejercicio")) {
    var words by rememberSaveable { mutableStateOf("") }
    var gear by remember { mutableStateOf(emptySet<Gear>()) }
    var muscles by remember { mutableStateOf(emptySet<Muscle>()) }
    var chosen by remember { mutableStateOf(emptyList<Exercise>()) }
    var sheet by remember { mutableIntStateOf(0) }
    val used = remember(Store.history) { Store.history.used() }
    val all = Store.exercises
    val list = remember(words, gear, muscles, all, used) { Library.search(all, words, gear, muscles, used, Tr::t) }
    val plain = words.isBlank() && gear.isEmpty() && muscles.isEmpty()
    val recent = remember(Store.history) { Store.history.workouts.take(12).flatMap { it.items }.map { it.exercise }.distinct().take(8).map(Store::exercise) }
    val like = remember(p.like) { p.like?.let { Library.substitutes(it, all, used) }.orEmpty() }
    fun pick(e: Exercise) {
        if (p.many) chosen = if (e in chosen) chosen - e else chosen + e
        else if (title == tr("Ejercicios")) p.onPick(listOf(e)) else { Nav.back(); p.onPick(listOf(e)) }
    }
    val letters = remember(list, like, plain) { if (!plain) emptyList() else list.filter { like.isEmpty() || it !in like }.map { Library.plain(it.name) to it }.sortedBy { it.first }.groupBy({ it.first.take(1).uppercase() }, { it.second }).toList() }
    Page(title, Nav::back, actions = { Tool(I.add, tr("Crear ejercicio")) { Nav.go(Place.NewExercise(name = words.trim()) { e -> if (p.many) chosen = chosen + e }) } }, bottom = if (chosen.isEmpty()) null else ({
        Press(if (chosen.size == 1) tr("Añadir 1 ejercicio") else tr("Añadir {0} ejercicios", chosen.size), Modifier.fillMaxWidth()) { Nav.back(); p.onPick(chosen) }
    })) {
        Column(Modifier.fillMaxSize()) {
            Field(words, tr("Buscar ejercicio"), Modifier.padding(horizontal = 16.dp).fillMaxWidth(), icon = I.search) { words = it }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
                Chip(if (muscles.isEmpty()) tr("Todos los músculos") else muscles.joinToString { it.es }, muscles.isNotEmpty(), Modifier.weight(1f)) { sheet = 1 }
                Chip(if (gear.isEmpty()) tr("Todo el equipo") else gear.joinToString { it.es }, gear.isNotEmpty(), Modifier.weight(1f)) { sheet = 2 }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 60.dp)) {
                fun group(name: String, l: List<Exercise>) {
                    if (l.isEmpty()) return
                    item("t$name") { T(name, 14.sp, C.dim, true, Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                    items(l, { name + it.id }, { 1 }) { e -> PickRow(e, used[e.id] ?: 0, chosen.indexOf(e)) { pick(e) } }
                }
                if (plain && like.isNotEmpty()) group(tr("Parecidos"), like)
                if (plain && like.isEmpty()) group(tr("Recientes"), recent)
                if (plain) for ((k, l) in letters) group(k, l)
                else group(if (list.size == 1) tr("1 resultado") else tr("{0} resultados", list.size), list)
                if (list.isEmpty()) item { Nothing(I.search, tr("No está"), tr("Puedes crearlo tú, con los músculos que trabaja."), tr("Crear «{0}»", words.trim().ifEmpty { tr("ejercicio") })) { Nav.go(Place.NewExercise(name = words.trim()) { e -> if (p.many) chosen = chosen + e }) } }
            }
        }
    }
    if (sheet == 1) FilterSheet(tr("Músculos"), Muscle.entries.map { it to it.es }, muscles, { sheet = 0 }) { muscles = it }
    if (sheet == 2) FilterSheet(tr("Equipo"), Gear.entries.map { it to it.es }, gear, { sheet = 0 }) { gear = it }
}

@Composable
private fun PickRow(e: Exercise, times: Int, order: Int, onClick: () -> Unit) = ExerciseRow(e, e.main.es + if (times > 0) " · ${if (times == 1) tr("1 vez") else tr("{0} veces", times)}" else if (e.custom) tr(" · propio") else "", {
    if (order >= 0) Box(Modifier.size(28.dp).clip(CircleShape).background(C.accent), Alignment.Center) { T("${order + 1}", 14.sp, C.onAccent, true) }
    else Tool(I.info, tr("Ficha de {0}", e.name), tint = C.faint, size = 20.dp) { Nav.go(Place.Info(e.id)) }
}, onClick)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> FilterSheet(title: String, options: List<Pair<T, String>>, now: Set<T>, onClose: () -> Unit, onChange: (Set<T>) -> Unit) = Sheet(onClose, title) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for ((v, name) in options) Chip(name, v in now) { onChange(if (v in now) now - v else now + v) } }
    Gap(18.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (now.isNotEmpty()) Press(tr("Quitar filtro"), Modifier.weight(1f), Look.SOFT) { onChange(emptySet()); onClose() }
        Press(tr("Ver"), Modifier.weight(1f), onClick = onClose)
    }
}

/** The exercise chosen to merge into, kept while the list to choose from is open. */
private var merging by androidx.compose.runtime.mutableStateOf<Pair<String, com.nutrigym.training.Exercise>?>(null)

@Composable
fun ExerciseScreen(id: String) {
    val e = Store.exercise(id)
    val h = Store.history
    var tab by rememberSaveable { mutableIntStateOf(if (h.of(id).isEmpty()) 1 else 0) }
    var menu by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(false) }
    var prefs by remember { mutableStateOf(false) }
    Page(e.name, Nav::back, actions = { Tool(I.more, tr("Opciones")) { menu = true } }) {
        Column {
            Pick(listOf(0 to tr("Progreso"), 1 to tr("Técnica"), 2 to tr("Historial")), tab, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { tab = it }
            when (tab) { 0 -> Progress(e); 1 -> Technique(e) { note = true }; else -> Past(e) }
        }
    }
    if (menu) Menu(e.name, buildList {
        add(Option(if (Store.prefs(id).note.isEmpty()) tr("Añadir nota fija") else tr("Cambiar nota fija"), I.pin) { note = true })
        if (e.kind.kg) add(Option(tr("Saltos de peso y barra"), I.plates) { prefs = true })
        add(Option(if (e.custom) tr("Editar ejercicio") else tr("Crear uno a partir de este"), I.pen) { Nav.go(Place.NewExercise(if (e.custom) e else e.copy(id = "", name = e.name + tr(" (mío)"), custom = true))) })
        if (e.custom && Nav.pile.none { it is Place.Edit }) add(Option(tr("Unir con otro ejercicio"), I.link, detail = tr("si es el mismo con otro nombre")) { Nav.go(Place.Choose(false, e) { l -> l.firstOrNull()?.takeIf { it.id != id }?.let { if (it.kind != e.kind) Snack.show(tr("Solo se puede unir con uno que se apunte igual")) else merging = id to it } }) })
        if (e.custom) add(Option(tr("Borrar ejercicio"), I.bin, true) { if (Store.uses(id)) Snack.show(tr("Lo usas en entrenos o rutinas, no se puede borrar")) else { Nav.back(); Store.deleteExercise(id) } })
    }) { menu = false }
    merging?.takeIf { it.first == id }?.let { (_, into) -> Ask(Question(tr("¿Unir con {0}?", into.name), tr("Todo lo que hiciste con {0} pasa a {1}: entrenos, rutinas, récords y metas. Después {2} se borra. No se puede deshacer.", e.name, into.name, e.name), tr("Unir"), true) { Nav.back(); Store.mergeExercise(id, into.id); Snack.show(tr("Unido a {0}", into.name)) }) { merging = null } }
    if (note) WriteSheet(tr("Nota fija"), Store.prefs(id).note, tr("Asiento en el 4, agarre ancho…"), 5, onClose = { note = false }) { Store.setPrefs(id, Store.prefs(id).copy(note = it)) }
    if (prefs) PrefsSheet(e) { prefs = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Technique(e: Exercise, onNote: () -> Unit) = Scroll(end = 40.dp) {
    // The figure on its own: scrolled out of sight to read the steps, its video stops and frees the decoder.
    item { Gap(8.dp); Figure(e) }
    item {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), Alignment.Center) { BodyMap(remember(e) { mapOf(e.main to 1.0) + e.also.associateWith { .45 } - Muscle.CARDIO - Muscle.FULL_BODY - Muscle.OTHER }, Modifier.width(240.dp)) }
        Gap(14.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Badge(e.main.es); for (m in e.also) Badge(m.es, C.dim); Badge(e.gear.es, C.drop) }
        Gap(18.dp)
        if (e.steps.isEmpty()) Dim(tr("Este ejercicio es tuyo y no tiene explicación."))
        Steps(e.steps)
        Gap(18.dp)
        val mine = Store.prefs(e.id).note
        Box2(onClick = onNote) { Row { Icon(I.pin, null, Modifier.size(18.dp), tint = C.warm); Column(Modifier.padding(start = 12.dp)) { T(tr("Nota fija"), 15.sp, bold = true); Dim(mine.ifEmpty { tr("La verás cada vez que lo hagas. Por ejemplo, la altura del asiento.") }) } } }
        val others = remember(e) { Library.substitutes(e, Store.exercises).take(5) }
        if (others.isNotEmpty()) { Title(tr("Parecidos")); for (o in others) ExerciseRow(o) { Nav.go(Place.Info(o.id)) } }
    }
}

private val RANGES get() = listOf(90 to tr("3 meses"), 365 to tr("1 año"), 0 to tr("Todo"))

@Composable
private fun Progress(e: Exercise) {
    val h = Store.history
    if (h.of(e.id).isEmpty()) { Nothing(I.chart, tr("Todavía no lo has hecho"), tr("Cuando lo hagas verás aquí tus gráficas y tus récords.")); return }
    val options = h.metrics(e.kind)
    var metric by rememberSaveable { mutableStateOf(options[0]) }
    var range by rememberSaveable { mutableIntStateOf(90) }
    val all = remember(h, metric) { h.series(e.id, metric) }
    val from = if (range == 0) 0L else System.currentTimeMillis() - range * History.DAY
    val points = remember(all, range) { all.filter { it.first >= from } }
    val marks = remember(h) { h.marks(e.id) }
    val table = remember(h) { h.repMaxes(e.id) }
    val heavy = metric.unit == "kg"
    Scroll(end = 40.dp) {
        item {
            Row(Modifier.padding(vertical = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { for (o in options) Chip(o.es, o == metric) { metric = o } }
            Box2 {
                if (points.isEmpty()) Centre(tr("Nada en este tiempo."))
                else Curve(points.map { it.first to if (heavy) com.nutrigym.training.Units.shown(it.second, pounds) else it.second }, ::dayYear) { v -> if (heavy) "${if (v >= 1000) grouped(v) else short(round(v, .1), 1)} $unit" else "${short(v, 1)} ${metric.unit}" }
                Gap(12.dp); Pick(RANGES, range, onPick = { range = it })
            }
            if (marks.best.isNotEmpty()) {
                Title(tr("Récords"))
                Box2 { for (b in Best.entries) marks.best[b]?.let { v -> Row(Modifier.padding(vertical = 6.dp)) { T(b.es, 15.sp, C.dim, modifier = Modifier.weight(1f)); T(recordText(b, v), 16.sp, bold = true, tab = true) } }
                    Row(Modifier.padding(vertical = 6.dp)) { T(tr("Veces"), 15.sp, C.dim, modifier = Modifier.weight(1f)); T("${marks.times}", 16.sp, bold = true) } }
            }
            if (table.isNotEmpty()) {
                Title(tr("Mejor peso por repeticiones"))
                Box2 {
                    val max = marks.best[Best.ONE_RM]
                    Row(Modifier.padding(bottom = 4.dp)) { Dim("Reps", Modifier.width(52.dp)); Dim(tr("Tu mejor"), Modifier.weight(1f)); if (max != null) Dim(tr("Estimado"), Modifier.weight(1f)); Dim(tr("Fecha"), Modifier.width(84.dp)) }
                    for ((r, k, at) in table) Row(Modifier.padding(vertical = 5.dp)) {
                        T("$r", 15.sp, bold = true, modifier = Modifier.width(52.dp)); T(kilos(k), 15.sp, modifier = Modifier.weight(1f), tab = true)
                        if (max != null) T(if (r <= 12) kilos(round(com.nutrigym.training.OneRm.weightFor(max, r), .5)) else "–", 15.sp, C.dim, modifier = Modifier.weight(1f), tab = true)
                        Dim(dayYear(at), Modifier.width(84.dp), 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun Past(e: Exercise) {
    val l = Store.history.of(e.id)
    if (l.isEmpty()) { Nothing(I.history, tr("Sin historial"), tr("Aquí verás cada vez que lo hagas.")); return }
    Scroll(end = 40.dp) {
        items(l, { it.first.id + it.second.key }) { (w, i) ->
            Box2(Modifier.padding(top = 12.dp), onClick = { Nav.go(Place.Done(w.id)) }) {
                T(w.title, 16.sp, bold = true, lines = 1); Dim(fullDate(w.start)); if (i.note.isNotEmpty()) Dim(i.note); Gap(6.dp)
                var n = 0
                for (s in i.sets) { if (s.type == com.nutrigym.training.SetType.NORMAL || s.type == com.nutrigym.training.SetType.FAILURE) n++
                    Row(Modifier.padding(vertical = 2.dp)) { T(s.type.letter.ifEmpty { "$n" }, 15.sp, typeColor(s.type), true, Modifier.width(30.dp)); T(phrase(e.kind, s), 15.sp, modifier = Modifier.weight(1f), tab = true); com.nutrigym.training.OneRm.of(s.kg, s.reps)?.takeIf { e.kind == Kind.WEIGHT_REPS && !s.type.light }?.let { Dim("1RM ${kg(round(it, .1))}") } } }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewExerciseScreen(p: Place.NewExercise) {
    val old = p.from
    var name by rememberSaveable { mutableStateOf(old?.name ?: p.name) }
    var gear by rememberSaveable { mutableStateOf(old?.gear ?: Gear.BARBELL) }
    var main by rememberSaveable { mutableStateOf(old?.main ?: Muscle.CHEST) }
    var also by remember { mutableStateOf(old?.also?.toSet() ?: emptySet()) }
    var kind by rememberSaveable { mutableStateOf(old?.kind ?: Kind.WEIGHT_REPS) }
    var steps by rememberSaveable { mutableStateOf(old?.steps?.joinToString("\n").orEmpty()) }
    val locked = old != null && old.id.isNotEmpty() && Store.history.of(old.id).isNotEmpty()
    fun save() {
        val e = Exercise(old?.id?.ifEmpty { null } ?: ("x" + Store.newId()), name.trim(), gear, main, (also - main).toList(), kind, old?.pattern ?: Pattern.ISOLATION, 2, steps.lines().map { it.trim() }.filter { it.isNotEmpty() }, true)
        Store.saveExercise(e); Nav.back(); p.onDone(e); Snack.show(tr("Ejercicio guardado"))
    }
    Page(if (old != null && old.id.isNotEmpty()) tr("Editar ejercicio") else tr("Ejercicio nuevo"), Nav::back, bottom = { Press(tr("Guardar"), Modifier.fillMaxWidth(), enabled = name.isNotBlank(), onClick = ::save) }) {
        Scroll(end = 20.dp) {
            item {
                @Composable fun <T> options(title: String, l: List<Pair<T, String>>, on: (T) -> Boolean, pick: (T) -> Unit) { Title(title); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for ((v, t) in l) Chip(t, on(v)) { pick(v) } } }
                Field(name, tr("Nombre del ejercicio"), Modifier.fillMaxWidth(), 18.sp, true) { name = it }
                if (!locked) options(tr("Qué se apunta"), Kind.entries.map { it to it.es }, { it == kind }) { kind = it }
                options(tr("Equipo"), Gear.entries.map { it to it.es }, { it == gear }) { gear = it }
                options(tr("Músculo principal"), Muscle.entries.map { it to it.es }, { it == main }) { main = it }
                options(tr("También trabaja"), Muscle.BODY.filter { it != main }.map { it to it.es }, { it in also }) { also = if (it in also) also - it else also + it }
                Title(tr("Explicación"))
                Field(steps, tr("Un paso en cada línea (opcional)"), Modifier.fillMaxWidth(), lines = 8) { steps = it }
            }
        }
    }
}
