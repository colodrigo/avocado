package com.nutrigym.ui

import com.nutrigym.training.tr

import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Files
import com.nutrigym.Rest
import com.nutrigym.Store
import com.nutrigym.training.Backup
import com.nutrigym.training.Csv
import com.nutrigym.training.OneRm
import com.nutrigym.training.PLATES_KG
import com.nutrigym.training.PLATES_LB
import com.nutrigym.training.Plates
import com.nutrigym.training.Units
import com.nutrigym.training.WarmupStep
import com.nutrigym.training.clock
import com.nutrigym.training.round
import com.nutrigym.training.short
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** An import to show as soon as the settings open: only the screenshots of the trailer use it, to show the sheet without a file picker. */
internal var shownImport: Csv.Import? = null

@Composable
fun OptionsScreen() {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = Store.settings
    var sheet by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf<Question?>(null) }
    var found by remember { mutableStateOf<Csv.Import?>(shownImport.also { shownImport = null }) }
    var busy by remember { mutableStateOf(false) }

    /** Files can be big: never on the thread that draws. */
    fun <T> work(does: () -> T, then: (Result<T>) -> Unit) { busy = true; scope.launch { val r = withContext(Dispatchers.IO) { runCatching(does) }; busy = false; then(r) } }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> if (u != null) work({ Files.write(c, c.contentResolver.openOutputStream(u)!!) }) { Snack.show(if (it.isSuccess) tr("Copia guardada") else tr("No se ha podido guardar la copia")) } }
    var table by rememberSaveable { mutableStateOf("") }; var tables by remember { mutableStateOf(false) }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u -> val what = table; if (u != null) run { val days = Store.diary.values.toList(); val bodies = Store.body; val done = Store.history.workouts; work({ c.contentResolver.openOutputStream(u)!!.use { it.write(when (what) { "food" -> "\uFEFF" + com.nutrigym.training.Csv.food(days); "body" -> "\uFEFF" + com.nutrigym.training.Csv.body(bodies); else -> com.nutrigym.training.Csv.write(done, Store::exercise) }.toByteArray()) } }) { Snack.show(if (it.isSuccess) tr("Tabla guardada") else tr("No se ha podido guardar")) } } }
    // A copy with a password asks for it; the file is read again with it.
    var locked by remember { mutableStateOf<Pair<Uri, Boolean>?>(null) }
    fun restore(u: Uri, password: String?) {
        work<Backup?>({ Files.restore(c, c.contentResolver.openInputStream(u)!!, password) }) { r ->
            val x = r.exceptionOrNull(); if (x is com.nutrigym.Locked) { locked = u to x.wrong; return@work }
            val b = r.getOrNull(); Snack.show(if (b == null) tr("Ese archivo no es una copia de Avocado. No se ha cambiado nada") else tr("Restaurados {0} entrenos y {1} rutinas", b.workouts.size, b.routines.size))
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) ask = Question(tr("¿Restaurar esta copia?"), tr("Lo que hay ahora en la app se cambiará por lo que haya en la copia."), tr("Restaurar"), true) { restore(u, null) }
    }
    val openCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) work({ Csv.read(c.contentResolver.openInputStream(u)!!.use { it.readBytes().toString(Charsets.UTF_8) }, Store.exercises, Store.history.workouts.map { it.start }.toSet()) }) { r ->
            val x = r.getOrNull()
            if (x == null) Snack.show(tr("No reconozco ese archivo")) else if (x.workouts.isEmpty()) Snack.show(tr("No hay entrenos nuevos en ese archivo")) else found = x
        }
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) { 
            if (runCatching { c.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }.isFailure) Snack.show(tr("Esa carpeta no deja guardar copias. Elige otra"))
            else { Store.change { it.copy(backupFolder = u.toString()) }; Files.autoCopy(c.applicationContext); Snack.show(tr("Se guardará una copia tras cada entreno")) }
        }
    }

    Page(tr("Ajustes"), Nav::back) {
        Scroll(end = 40.dp) {
            item {
                Title(tr("Entreno"), first = true)
                Line(tr("Objetivo semanal"), tr("Días de entreno"), end = { Stepper("${s.weeklyGoal}", { Store.change { it.copy(weeklyGoal = (it.weeklyGoal - 1).coerceAtLeast(1)) } }, { Store.change { it.copy(weeklyGoal = (it.weeklyGoal + 1).coerceAtMost(7)) } }) })
                Line(tr("Descanso entre series"), value = clock(s.rest.toLong()), onClick = { sheet = "rest" })
                Line(tr("Descanso tras calentar"), value = if (s.warmupRest == 0) "No" else clock(s.warmupRest.toLong()), onClick = { sheet = "warmrest" })
                Toggle(tr("Sonido al acabar el descanso"), s.sound) { on -> Store.change { it.copy(sound = on) }; if (on) Rest.alert(c, true, false) }
                if (s.sound) Toggle(tr("Oírlo como la música"), s.asMusic, tr("Suena en los auriculares aunque el móvil esté en silencio, y baja la música un momento")) { on -> Store.change { it.copy(asMusic = on) }; Rest.alert(c, true, false) }
                Toggle(tr("Aviso 10 s antes"), s.warn, tr("Un pitido corto antes de que acabe el descanso")) { on -> Store.change { it.copy(warn = on) } }
                Toggle(tr("Vibración al acabar el descanso"), s.vibrate) { on -> Store.change { it.copy(vibrate = on) }; if (on) Rest.alert(c, false, true) }
                Toggle(tr("Pantalla encendida al entrenar"), s.keepScreenOn, tr("Apagarla ahorra batería; el aviso del descanso suena igual")) { on -> Store.change { it.copy(keepScreenOn = on) } }
                Toggle(tr("Minimenú con el móvil bloqueado"), s.lockMenu, tr("Tiempos, serie hecha y cambiar de serie o de ejercicio. Para editar hay que desbloquear")) { on -> Store.change { it.copy(lockMenu = on) } }
                Toggle(tr("Apuntar el esfuerzo"), s.showRpe, tr("Una columna más en cada serie")) { on -> Store.change { it.copy(showRpe = on) } }
                if (s.showRpe) Pick(listOf(false to "RPE", true to tr("RIR (en reserva)")), s.rir) { v -> Store.change { it.copy(rir = v) } }
                Line(tr("Calentamiento"), s.warmup.joinToString(" · ") { (if (it.percent == 0) tr("Barra") else "${it.percent} %") + " × ${it.reps}" }, onClick = { sheet = "warm" })

                Title(tr("Idioma")); Pick(listOf("es" to "Español", "en" to "English"), s.language) { Store.language(c, it) }
                Title(tr("Color de la app"))
                TintPick()

                Title(tr("Pesos"))
                Pick(listOf(false to tr("Kilos"), true to tr("Libras")), s.pounds) { v -> if (v != s.pounds) Store.change { it.copy(pounds = v, plates = if (v) PLATES_LB else PLATES_KG, barKg = if (v) 45 * Units.LB else 20.0) } }; Gap(6.dp)
                Line(tr("Barra y discos"), tr("Barra de {0}", kilos(s.barKg)), onClick = { sheet = "plates" })
                Toggle(tr("Contar mi peso en el volumen"), s.bodyweightVolume, tr("En dominadas, fondos y parecidos. Usa tu última medida de peso")) { on -> Store.change { it.copy(bodyweightVolume = on) }; if (on && Store.body.none { com.nutrigym.training.Measure.WEIGHT in it.values }) Snack.show(tr("Apunta tu peso en Medidas"), tr("Ir")) { Nav.go(Place.Bodies) } }
                Toggle(tr("Contar las dos mancuernas"), s.bothDumbbells, tr("El peso que apuntas es el de una; el volumen cuenta las dos")) { on -> Store.change { it.copy(bothDumbbells = on) } }

                Title(tr("Velocidad de los ejercicios"))
                Pick(FIGURE_SPEEDS.map { it to speedName(it) }, s.figureSpeed) { v -> Store.change { it.copy(figureSpeed = v) } }

                Title(tr("Calendario"))
                Pick(listOf(true to tr("Empieza en lunes"), false to tr("En domingo")), s.mondayFirst) { v -> Store.change { it.copy(mondayFirst = v) } }

                Title(tr("Etiquetas"))
                Line(tr("Idiomas de las etiquetas"), tr("Los que entiende el lector"), icon = I.label, onClick = { Nav.go(Place.Languages) })

                Title(tr("Tus datos"))
                Dim(tr("Todo está solo en este móvil. Si lo pierdes o borras la app, se pierde: guarda copias.")); Gap(6.dp)
                Line(tr("Pasar a otro móvil"), tr("Todo en un archivo que abres en el nuevo"), icon = I.swap, onClick = { sheet = "move" })
                Line(tr("Guardar una copia"), tr("Un archivo con todo, también las fotos"), icon = I.file, onClick = { save.launch(Files.copyName()) })
                Line(tr("Copia automática"), if (s.backupFolder == null) tr("Elige una carpeta y se guardará tras cada entreno") else copies(c), icon = I.folder, onClick = { sheet = if (s.backupFolder == null) { folder.launch(null); "" } else "auto" })
                Line(tr("Contraseña de las copias"), if (s.backupPassword.isEmpty()) tr("Sin contraseña: quien tenga el archivo lo puede leer") else tr("Puesta: las copias van cifradas"), icon = I.file, onClick = { sheet = "password" })
                Line(tr("Restaurar una copia"), icon = I.undo, onClick = { open.launch(Files.COPIES) })
                Line(tr("Importar de otra app"), tr("Tablas CSV de Hevy, Strong o FitNotes"), icon = I.into, onClick = { openCsv.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")) })
                Line(tr("Exportar a una tabla"), tr("CSV para una hoja de cálculo: entrenos, comidas o medidas"), icon = I.share, onClick = { tables = true })

                Title(tr("Ayuda"))
                Line(tr("Cómo se usa"), tr("Lo básico en un par de minutos"), icon = I.bulb, onClick = { Nav.go(Place.Guide()) })
                Line(tr("Repetir los primeros pasos"), icon = I.undo, onClick = { Nav.go(Place.Welcome) })
                Line(tr("El aviso del descanso no llega"), tr("Algunos móviles cierran las apps para ahorrar"), icon = I.bell, onClick = { sheet = "help" })
                Line(tr("Acerca de Avocado"), tr("Versión {0}", Files.version(c)), icon = I.info, onClick = { sheet = "about" })
            }
        }
        if (busy) Box(Modifier.fillMaxSize().background(Color(0xAA000000)).tap { }, Alignment.Center) { T(tr("Un momento…"), 18.sp, bold = true) }
    }

    if (tables) Menu(tr("Exportar a una tabla"), listOf(
        Option(tr("Entrenos"), I.gym, detail = tr("como Hevy y Strong: se puede importar")) { if (Store.history.workouts.isEmpty()) Snack.show(tr("Aún no hay nada que exportar")) else { table = "workouts"; saveCsv.launch(tr("avocado-entrenos.csv")) } },
        Option(tr("Comidas"), I.food, detail = tr("cada alimento con su día y su comida")) { if (Store.diary.values.none { it.entries.isNotEmpty() }) Snack.show(tr("Aún no hay nada que exportar")) else { table = "food"; saveCsv.launch(tr("avocado-comidas.csv")) } },
        Option(tr("Medidas"), I.ruler, detail = tr("tu peso y tus medidas, un día por fila")) { if (Store.body.isEmpty()) Snack.show(tr("Aún no hay nada que exportar")) else { table = "body"; saveCsv.launch(tr("avocado-medidas.csv")) } },
    )) { tables = false }
    locked?.let { (u, wrong) -> WriteSheet(if (wrong) tr("Contraseña incorrecta") else tr("Esta copia tiene contraseña"), "", tr("Contraseña"), button = tr("Abrir"), secret = true, onClose = { locked = null }) { p -> locked = null; restore(u, p) } }
    when (sheet) {
        "rest" -> NumberSheet(tr("Descanso entre series"), s.rest, { v -> Store.change { it.copy(rest = v) } }) { sheet = "" }
        "warmrest" -> NumberSheet(tr("Descanso tras calentar"), s.warmupRest, { v -> Store.change { it.copy(warmupRest = v) } }) { sheet = "" }
        "warm" -> WarmupSheet { sheet = "" }
        "plates" -> PlatesSheet { sheet = "" }
        "password" -> PasswordSheet(s.backupPassword, onClose = { sheet = "" }) { p -> Store.change { it.copy(backupPassword = p) }; Snack.show(if (p.isEmpty()) tr("Las copias van sin contraseña") else tr("Hecho. Si la olvidas, las copias no se pueden abrir")) }
        "auto" -> Menu(tr("Copia automática"), listOf(Option(tr("Cambiar de carpeta"), I.folder) { folder.launch(null) }, Option(tr("Desactivar"), I.close, true) { Store.change { it.copy(backupFolder = null) } })) { sheet = "" }
        "help" -> Sheet({ sheet = "" }, tr("El aviso del descanso no llega")) {
            Steps(listOf(tr("Permite las notificaciones de Avocado."), tr("En los ajustes de la app, pon la batería en «Sin restricciones»."), tr("En Xiaomi, Redmi y POCO activa también «Inicio automático»."), tr("Comprueba que el móvil no está en No molestar."))); Gap(16.dp)
            Press(tr("Abrir los ajustes de la app"), Modifier.fillMaxWidth()) { runCatching { c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null))) }; sheet = "" }
        }
        "move" -> Sheet({ sheet = "" }, tr("Pasar a otro móvil")) {
            Steps(listOf(tr("Toca «Enviar el archivo» y mándatelo como quieras: Quick Share, cable, Drive, correo…"), tr("Instala Avocado en el móvil nuevo."), tr("En la primera pantalla toca «Ya tengo una copia» y elige el archivo. Si ya la usabas allí, está en Ajustes, «Restaurar una copia»."))); Gap(12.dp)
            Dim(tr("Lleva todo: entrenos, rutinas, ingredientes, recetas, comidas, medidas, retos, ajustes y fotos. Sin contraseña de las copias no va cifrado: envíalo solo a sitios tuyos.")); Gap(16.dp)
            Press(tr("Enviar el archivo"), Modifier.fillMaxWidth(), icon = I.share) { sheet = ""; work({ Files.shareCopy(c) }) { if (it.isFailure) Snack.show(tr("No se ha podido preparar el archivo")) } }
        }
        "about" -> Sheet({ sheet = "" }, "Avocado ${Files.version(c)}") {
            T(tr("Gratis y sin conexión: la app no tiene permiso para usar internet, así que tus datos no pueden salir del móvil si tú no los compartes.")); Gap(10.dp)
            Dim(tr("Cualquiera puede usarla, copiarla, cambiarla y compartirla gratis, pero no venderla ni ganar dinero con ella (licencia PolyForm Noncommercial 1.0.0). Lleva piezas de otros con su propia licencia: el lector de texto ML Kit de Google, ONNX Runtime (MIT) y los modelos de PaddleOCR (Apache 2.0).")); Gap(10.dp)
            Dim(tr("Los ejercicios en movimiento usan el modelo 3D «Male base muscular anatomy», de Harshit Prajapati (sketchfab.com/harshit77), con licencia CC BY 4.0 (creativecommons.org/licenses/by/4.0), modificado. El rojo es una estimación del esfuerzo, no una medida.")); Gap(10.dp)
            Dim(tr("El dibujo de las medidas está hecho con IA. Las explicaciones son generales: si algo te duele o tienes una lesión, consulta a un profesional."))
            Files.lastCrash(c)?.let { t -> Gap(14.dp); Press(tr("Compartir el último fallo"), Modifier.fillMaxWidth(), Look.SOFT) { Files.shareText(c, t) } }
        }
    }
    found?.let { x ->
        Sheet({ found = null }, tr("Importar {0} entrenos", x.workouts.size)) {
            T(tr("Del {0} al {1}.", dayYear(x.workouts.minOf { it.start }), dayYear(x.workouts.maxOf { it.start }))); Gap(8.dp)
            Dim(tr("{0} ejercicios reconocidos", x.known.size) + (if (x.created.isEmpty()) "." else tr(" y {0} que se crearán como tuyos:", x.created.size)) + if (x.skipped > 0) tr(" {0} entrenos ya estaban o no tenían datos.", x.skipped) else "")
            if (x.created.isNotEmpty()) { Gap(6.dp); T(x.created.joinToString { it.name }, 14.sp, lines = 8) }
            if (x.known.isNotEmpty()) { Title(tr("Así se han reconocido")); for ((n, e) in x.known.entries.sortedBy { it.key }.take(40)) Row(Modifier.padding(vertical = 3.dp)) { T(n, 14.sp, C.dim, modifier = Modifier.weight(1f), lines = 2); T("→", 13.5.sp, C.faint, modifier = Modifier.padding(horizontal = 8.dp)); T(e.name, 13.5.sp, modifier = Modifier.weight(1f), lines = 2) } }
            Gap(16.dp)
            Press(tr("Importar"), Modifier.fillMaxWidth()) { Store.saveExercises(x.created); Store.saveWorkouts(x.workouts); found = null; Snack.show(tr("Importados {0} entrenos", x.workouts.size)) }
        }
    }
    ask?.let { Ask(it) { ask = null } }
}

@Composable
private fun NumberSheet(title: String, now: Int, onPick: (Int) -> Unit, onClose: () -> Unit) = Sheet(onClose, title) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.Center) { Stepper(if (now == 0) "No" else clock(now.toLong()), { onPick((now - 15).coerceAtLeast(0)) }, { onPick((now + 15).coerceAtMost(900)) }) }
    Gap(10.dp); Press(tr("Listo"), Modifier.fillMaxWidth(), onClick = onClose)
}

@Composable
private fun WarmupSheet(onClose: () -> Unit) = Sheet(onClose, tr("Calentamiento")) {
    val l = Store.settings.warmup
    fun set(x: List<WarmupStep>) = Store.change { it.copy(warmup = x.sortedBy { s -> s.percent }) }
    Dim(tr("Parte del peso de tu primera serie. Con 0 % se hace con la barra vacía.")); Gap(10.dp)
    l.forEachIndexed { n, s ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Stepper("${s.percent} %", { set(l.mapIndexed { i, x -> if (i == n) x.copy(percent = (x.percent - 5).coerceAtLeast(0)) else x }) }, { set(l.mapIndexed { i, x -> if (i == n) x.copy(percent = (x.percent + 5).coerceAtMost(95)) else x }) }, Modifier.weight(1f))
            Stepper("${s.reps}", { set(l.mapIndexed { i, x -> if (i == n) x.copy(reps = (x.reps - 1).coerceAtLeast(1)) else x }) }, { set(l.mapIndexed { i, x -> if (i == n) x.copy(reps = x.reps + 1) else x }) })
            Tool(I.close, tr("Quitar"), tint = C.dim, size = 18.dp) { set(l - s) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Press(tr("Añadir"), Modifier.weight(1f), Look.SOFT, I.add, small = true, enabled = l.size < 6) { set(l + WarmupStep(((l.maxOfOrNull { it.percent } ?: 40) + 10).coerceAtMost(95), 2)) }; Press(tr("Como al principio"), Modifier.weight(1f), Look.PLAIN, small = true) { set(com.nutrigym.training.Settings().warmup) } }
    Gap(12.dp); Press(tr("Listo"), Modifier.fillMaxWidth(), onClick = onClose)
}

@Composable
private fun PlatesSheet(onClose: () -> Unit) = Sheet(onClose, tr("Barra y discos")) {
    val s = Store.settings
    val k = if (s.pounds) Units.LB else 1.0
    Line(tr("Peso de la barra"), end = { Stepper(kilos(s.barKg), { Store.change { it.copy(barKg = (it.barKg - k).coerceAtLeast(0.0)) } }, { Store.change { it.copy(barKg = it.barKg + k) } }) })
    Gap(4.dp); Dim(tr("Pares de cada disco que hay en tu gimnasio"))
    for ((p, n) in s.plates) Line("${short(p.toDouble(), 2)} $unit", end = { Stepper("$n", { Store.change { it.copy(plates = it.plates + (p to (n - 1).coerceAtLeast(0))) } }, { Store.change { it.copy(plates = it.plates + (p to (n + 1).coerceAtMost(10))) } }) })
    Gap(8.dp); Press(tr("Listo"), Modifier.fillMaxWidth(), onClick = onClose)
}

// --- Clocks and calculators

@Composable
fun ToolsScreen(first: Int) {
    var tab by rememberSaveable { mutableIntStateOf(first) }
    Page(tr("Herramientas"), Nav::back) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 60.dp)) {
            Pick(listOf(0 to tr("Reloj"), 1 to tr("Intervalos"), 2 to "1RM", 3 to tr("Discos")), tab) { tab = it }
            Gap(20.dp)
            when (tab) { 0 -> Stopwatch(); 1 -> Intervals(); 2 -> MaxTool(); else -> PlateTool() }
        }
    }
}

/** They keep counting when going to another screen. */
private object Watch { var from by mutableLongStateOf(0L); var kept by mutableLongStateOf(0L) }

@Composable
private fun Stopwatch() = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    val c = LocalContext.current
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val on = Watch.from > 0
    Seen(on) { while (on) { now = SystemClock.elapsedRealtime(); delay(100) } }
    val ms = Watch.kept + if (on) (now - Watch.from).coerceAtLeast(0) else 0
    Row(verticalAlignment = Alignment.Bottom) { T(clock(ms / 1000), 64.sp, bold = true, tab = true); T((if (com.nutrigym.training.Numbers.english) "." else ",") + "${ms / 100 % 10}", 34.sp, C.dim, tab = true, modifier = Modifier.padding(bottom = 8.dp)) }
    Gap(12.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Press(if (on) tr("Parar") else if (ms > 0) tr("Seguir") else tr("Empezar"), icon = if (on) I.pause else I.play) { if (on) { Watch.kept = Watch.kept + SystemClock.elapsedRealtime() - Watch.from; Watch.from = 0 } else Watch.from = SystemClock.elapsedRealtime() }
        if (ms > 0) Press(tr("A cero"), look = Look.SOFT) { Watch.from = 0; Watch.kept = 0 }
    }
    Title(tr("Cuenta atrás"))
    if (Rest.end > 0) { Left(44.sp); Gap(10.dp); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Press("−15", look = Look.SOFT) { Rest.add(c, -15) }; Press(tr("Parar")) { Rest.skip(c) }; Press("+15", look = Look.SOFT) { Rest.add(c, 15) } } }
    else for (line in listOf(listOf(30, 60, 90), listOf(120, 180, 300))) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) { for (n in line) Chip(clock(n.toLong()), false, Modifier.weight(1f)) { Rest.start(c, n, tr("Cuenta atrás terminada")) } }
}

@Composable
private fun Intervals() {
    val c = LocalContext.current
    var work by rememberSaveable { mutableIntStateOf(30) }
    var rest by rememberSaveable { mutableIntStateOf(15) }
    var rounds by rememberSaveable { mutableIntStateOf(8) }
    var from by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(0L) }
    val total = 5 + rounds * work + (rounds - 1) * rest
    if (from > 0) {
        val v = LocalView.current
        DisposableEffect(Unit) { v.keepScreenOn = true; onDispose { v.keepScreenOn = false } }
        LaunchedEffect(from) {
            val tone = if (Store.settings.sound) runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull() else null
            fun buzz(p: LongArray) { if (Store.settings.vibrate) Rest.buzz(c, p) }
            var last = -1
            try {
                while (true) {
                    now = SystemClock.elapsedRealtime()
                    val t = ((now - from) / 1000).toInt()
                    if (t >= total) { tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 500); buzz(longArrayOf(0, 500, 150, 500)); delay(600); from = 0; break }
                    if (t != last) { last = t; val (p, left) = phase(t, work, rest); if (left <= 3) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 90) else if (p != phase(t - 1, work, rest).first && t > 0) { tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 250); buzz(longArrayOf(0, 300)) } }
                    delay(1000 - (SystemClock.elapsedRealtime() - from) % 1000 + 5)
                }
            } finally { tone?.release() }
        }
        val t = ((now - from) / 1000).toInt().coerceAtLeast(0)
        val (p, left) = phase(t, work, rest)
        val busy = p % 2 == 1
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            T(if (p == 0) tr("Prepárate") else if (busy) tr("Trabajo") else tr("Descanso"), 26.sp, if (busy) C.accent else if (p == 0) C.warm else C.done, true)
            Gap(14.dp)
            Ring(left / (if (p == 0) 5 else if (busy) work else rest).toFloat(), 230.dp, 14.dp, if (busy) C.accent else C.done) { T("$left", 84.sp, bold = true, tab = true) }
            Gap(14.dp); T(tr("Ronda {0} de {1}", ((p + 1) / 2).coerceIn(1, rounds), rounds), 18.sp); Dim(tr("Quedan {0}", clock((total - t).coerceAtLeast(0).toLong()))); Gap(18.dp)
            Press(tr("Parar"), look = Look.SOFT) { from = 0 }
        }
        return
    }
    Column {
        Line(tr("Trabajo"), end = { Stepper(clock(work.toLong()), { work = (work - 5).coerceAtLeast(5) }, { work += 5 }) })
        Line(tr("Descanso"), end = { Stepper(clock(rest.toLong()), { rest = (rest - 5).coerceAtLeast(0) }, { rest += 5 }) })
        Line(tr("Rondas"), end = { Stepper("$rounds", { rounds = (rounds - 1).coerceAtLeast(1) }, { rounds++ }) })
        Gap(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Tabata 20/10", false) { work = 20; rest = 10; rounds = 8 }; Chip("40/20", false) { work = 40; rest = 20; rounds = 10 }; Chip("1′/1′", false) { work = 60; rest = 60; rounds = 6 } }
        Gap(16.dp); Press(tr("Empezar · {0}", clock(total.toLong())), Modifier.fillMaxWidth(), icon = I.play) { now = SystemClock.elapsedRealtime(); from = now }
    }
}

/** 0: getting ready; odd: work; even: rest. And the seconds left of it. */
internal fun phase(t: Int, work: Int, rest: Int): Pair<Int, Int> {
    if (t < 5) return 0 to 5 - t
    val x = t - 5; val round = x / (work + rest); val y = x % (work + rest)
    return if (y < work) round * 2 + 1 to work - y else round * 2 + 2 to work + rest - y
}

@Composable
private fun MaxTool() = Column {
    var kg by rememberSaveable { mutableStateOf("80") }
    var reps by rememberSaveable { mutableIntStateOf(8) }
    Line(tr("Peso ({0})", unit), end = { Field(kg, "0", Modifier.width(130.dp), 18.sp, true, number = true) { t -> kg = digits(t) } })
    Line(tr("Repeticiones"), end = { Stepper("$reps", { reps = (reps - 1).coerceAtLeast(1) }, { reps = (reps + 1).coerceAtMost(OneRm.MAX_REPS) }) })
    val max = OneRm.of(kg.replace(',', '.').toDoubleOrNull(), reps)
    if (max != null) {
        Gap(8.dp); Box2(color = C.soft) { Dim(tr("Tu máximo estimado a una repetición")); T("${short(round(max, .5), 1)} $unit", 36.sp, bold = true) }; Gap(12.dp)
        Box2 { Row(Modifier.padding(bottom = 4.dp)) { Dim("Reps", Modifier.weight(1f)); Dim(tr("Peso"), Modifier.weight(1f)); Dim("%", Modifier.weight(1f)) }
            for (r in 1..12) Row(Modifier.padding(vertical = 5.dp)) { T("$r", 15.sp, bold = r == reps, modifier = Modifier.weight(1f)); T("${short(round(OneRm.weightFor(max, r), .5), 1)} $unit", 15.sp, if (r == reps) C.accent else C.text, modifier = Modifier.weight(1f), tab = true); T("${Math.round(OneRm.share(r) * 100)} %", 15.sp, C.dim, modifier = Modifier.weight(1f), tab = true) } }
        Gap(8.dp); Dim(tr("Es un cálculo aproximado, mejor cuantas menos repeticiones. No hace falta probarlo."))
    }
}

@Composable
private fun PlateTool() = Column {
    var kg by rememberSaveable { mutableStateOf("100") }
    val s = Store.settings
    Line(tr("Peso total ({0})", unit), end = { Field(kg, "0", Modifier.width(130.dp), 18.sp, true, number = true) { t -> kg = digits(t) } })
    Gap(8.dp)
    val want = kg.replace(',', '.').toDoubleOrNull() ?: 0.0
    if (want > 0) Box2 { PlateView(Plates.load(want, round(Units.shown(s.barKg, s.pounds), .5), s.plates.mapKeys { it.key.toDouble() }), s.barKg) }
    Gap(10.dp); Dim(tr("Cambia la barra y los discos de tu gimnasio en Ajustes."))
}

// How the automatic copies are going: a copy that failed is said, not kept quiet.
private fun copies(c: android.content.Context): String {
    val p = c.getSharedPreferences("copies", android.content.Context.MODE_PRIVATE)
    if (p.getBoolean("failed", false)) return tr("La última copia automática falló")
    val at = p.getLong("at", 0L)
    return if (at == 0L) tr("Activada. Se guardan las 5 últimas") else tr("Última copia automática: {0}", fullDate(at))
}

/** The backup password, written twice: one wrong letter and the copies could not be opened. */
@Composable
private fun PasswordSheet(first: String, onClose: () -> Unit, onSave: (String) -> Unit) = Sheet(onClose, tr("Contraseña de las copias")) {
    var a by remember { mutableStateOf(first) }; var b by remember { mutableStateOf(first) }
    Field(a, tr("Vacía: sin contraseña"), Modifier.fillMaxWidth(), color = C.high, secret = true) { a = it }
    Gap(8.dp)
    Field(b, tr("Repítela"), Modifier.fillMaxWidth().imePadding(), color = C.high, secret = true) { b = it }
    val same = a.trim() == b.trim()
    if (!same) Tip(tr("No coinciden."))
    Tip(tr("Las copias que ya tienes siguen con la contraseña que tenían. Si la olvidas, no hay forma de abrirlas."))
    Gap(14.dp)
    Press(tr("Guardar"), Modifier.fillMaxWidth(), enabled = same) { onClose(); onSave(a.trim()) }
}
