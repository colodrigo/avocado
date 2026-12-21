package com.nutrigym.ui

import com.nutrigym.training.tr

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Files
import com.nutrigym.Reminders
import com.nutrigym.Store
import com.nutrigym.training.Energy
import com.nutrigym.training.Planner
import com.nutrigym.training.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private val EATING = listOf("FOOD", "SHORTCUTS", "WEIGHT", "HEALTH")
private val TRAINING = listOf("WEEK", "NEXT", "RECOVERY", "LAST")

@Composable
private fun Offer(icon: ImageVector, title: String, text: String, onClick: () -> Unit) = Box2(Modifier.padding(bottom = 8.dp), pad = 14.dp, onClick = onClick) {
    Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, Modifier.size(26.dp), tint = C.accent); Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { T(title, 16.sp, bold = true); Dim(text) }; Icon(I.next, null, Modifier.size(20.dp), tint = C.faint) }
}

/** The first steps. Everything can be skipped, and done again from the settings. */
@Composable
fun WelcomeScreen() {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = Store.settings
    var step by remember { mutableIntStateOf(0) }
    var gym by remember { mutableStateOf(s.home != EATING) }
    var eat by remember { mutableStateOf(s.home != TRAINING) }
    var p by remember { mutableStateOf(s.profile ?: Profile()) }
    val me = remember { Person(p) }
    var busy by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(Reminders.allowed(c)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it; if (!it) Snack.show(tr("Puedes permitirlos cuando quieras en los ajustes del móvil")) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) if (runCatching { c.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }.isFailure) Snack.show(tr("Esa carpeta no deja guardar copias. Elige otra")) else Store.change { it.copy(backupFolder = u.toString()) }
    }
    var locked by remember { mutableStateOf<Pair<android.net.Uri, Boolean>?>(null) }
    fun restore(u: android.net.Uri, password: String?) {
        busy = true; scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Files.restore(c, c.contentResolver.openInputStream(u)!!, password) } }
            busy = false
            (r.exceptionOrNull() as? com.nutrigym.Locked)?.let { locked = u to it.wrong; return@launch }
            val b = r.getOrNull()
            if (b == null) Snack.show(tr("Ese archivo no es una copia de Avocado")) else { Nav.home(0); Snack.show(tr("Todo en su sitio: {0}, {1} y {2}", count(b.workouts.size, "entreno"), count(b.foods.size, "ingrediente"), count(b.recipes.size, "receta")), good = true) }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) restore(u, null) }
    val last = 4
    /** [keep]: with what was answered. Skipping keeps nothing. */
    fun finish(keep: Boolean, vararg to: Place, tab: Int = 0) {
        if (keep) {
            // Calories here only for who does not want to train: the plan works them out with the training.
            val diet = if (eat && !gym && s.diet?.own != true) Energy.diet(p.copy(days = 0), me.kilos, LocalDate.now().year)?.diet else null
            Store.change { x -> x.copy(profile = p, diet = diet ?: x.diet, home = if (gym && eat) x.home.takeIf { it != EATING && it != TRAINING } else if (eat) EATING else TRAINING) }
            me.saveWeight()
        }
        Store.change { it.copy(started = true) }
        Nav.home(tab); to.forEach(Nav::go)
    }
    fun next() { if (step == 2) { p = me.into(p) ?: return; Snack.now = null }; step++ }
    BackHandler(step > 0) { step-- }
    Page(
        "", if (step > 0) ({ step-- ; Unit }) else if (!Store.fresh) ({ Nav.back() }) else null, actions = { if (step in 1 until last) Press(tr("Saltar"), look = Look.PLAIN, small = true) { if (step == 2 || step == 3) step++ else finish(false) } },
        bottom = when (step) {
            0 -> ({ Press(tr("Empezar"), Modifier.fillMaxWidth()) { step = 1 }; Gap(8.dp); Press(if (busy) tr("Un momento…") else tr("Ya tengo una copia"), Modifier.fillMaxWidth(), Look.SOFT, I.file, enabled = !busy) { open.launch(Files.COPIES) }; Press(tr("Saltar y entrar"), Modifier.fillMaxWidth(), Look.PLAIN) { finish(false) } })
            last -> ({ Press(tr("Entrar"), Modifier.fillMaxWidth(), Look.SOFT) { finish(true) } })
            else -> ({ Press(tr("Siguiente"), Modifier.fillMaxWidth(), enabled = gym || eat) { next() } })
        },
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
            if (step > 0) Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.spacedBy(5.dp)) { for (n in 1..last) Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (n <= step) C.accent else C.high)) }
            when (step) {
                0 -> {
                    Gap(30.dp); Box(Modifier.size(84.dp).clip(RoundedCornerShape(24.dp)).background(C.soft), Alignment.Center) { Icon(I.gym, null, Modifier.size(56.dp), tint = C.accent) }
                    Gap(22.dp); T("Avocado", 36.sp, bold = true); Gap(6.dp); T(tr("Entrena, come y mira cómo avanzas."), 18.sp, C.dim); Gap(26.dp)
                    Pick(listOf("es" to "Español", "en" to "English"), s.language) { Store.language(c, it) }; Gap(14.dp)
                    for ((i, t, x) in listOf(Triple(I.gym, tr("Entrenos"), tr("Rutinas, series, descansos y récords")), Triple(I.recipe, tr("Comida"), tr("Tus ingredientes y recetas, leyendo la etiqueta una sola vez")), Triple(I.heart, tr("Solo tuyo"), tr("Sin cuenta, sin anuncios y sin internet: todo se queda en el móvil"))))
                        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Icon(i, null, Modifier.size(26.dp), tint = C.accent); Column(Modifier.padding(start = 16.dp)) { T(t, 17.sp, bold = true); Dim(x) } }
                }
                1 -> {
                    T(tr("¿Para qué la quieres?"), 26.sp, bold = true); Gap(6.dp); Dim(tr("Elige una o las dos. Así Inicio te enseña lo que te sirve; lo demás sigue ahí.")); Gap(16.dp)
                    Choice(tr("Entrenar"), tr("Rutinas, series, músculos y récords"), gym) { gym = !gym }
                    Choice(tr("Comer mejor"), tr("Calorías, proteína, ingredientes y recetas"), eat) { eat = !eat }
                    Title(tr("Pesos en")); Pick(listOf(false to tr("Kilos"), true to tr("Libras")), s.pounds) { v -> if (v != s.pounds) { val kg = me.kilos; Store.change { it.copy(pounds = v, plates = if (v) com.nutrigym.training.PLATES_LB else com.nutrigym.training.PLATES_KG, barKg = if (v) 45 * com.nutrigym.training.Units.LB else 20.0) }; if (kg != null) me.heavy = com.nutrigym.training.short(com.nutrigym.training.round(com.nutrigym.training.Units.shown(kg, v), .1), 1) } }
                    Title(tr("Color de la app")); TintPick(); Gap(4.dp); Dim(tr("Se puede cambiar en cualquier momento desde Ajustes."))
                }
                2 -> {
                    T(tr("Sobre ti"), 26.sp, bold = true); Gap(6.dp); AboutYou(me, p) { p = it }
                    if (eat && !gym) { Title(tr("Qué buscas")); for (g in listOf(Planner.Goal.LOSE, Planner.Goal.FITNESS, Planner.Goal.MUSCLE)) Choice(when (g) { Planner.Goal.LOSE -> tr("Perder grasa"); Planner.Goal.FITNESS -> tr("Mantenerme"); else -> tr("Ganar peso") }, when (g) { Planner.Goal.LOSE -> tr("Comiendo algo menos de lo que gastas"); Planner.Goal.FITNESS -> tr("Comiendo lo que gastas"); else -> tr("Comiendo algo más de lo que gastas") }, p.goal == g) { p = p.copy(goal = g) } }
                }
                3 -> {
                    T(tr("Avisos y copias"), 26.sp, bold = true); Gap(6.dp); Dim(tr("Las dos cosas son opcionales y se cambian en Ajustes.")); Gap(16.dp)
                    Box2 { T(tr("Avisos"), 17.sp, bold = true); Gap(4.dp); Dim(tr("Para el fin del descanso y para tus recordatorios.")); Gap(12.dp)
                        Press(if (allowed) tr("Permitidos") else tr("Permitir avisos"), Modifier.fillMaxWidth(), Look.SOFT, if (allowed) I.check else I.bell, enabled = !allowed, small = true) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) } }
                    Gap(10.dp)
                    Box2 { T(tr("Copia automática"), 17.sp, bold = true); Gap(4.dp); Dim(tr("Tus datos solo están en este móvil. Elige una carpeta y, tras cada entreno, se guardará allí una copia por si lo pierdes o lo cambias.")); Gap(12.dp)
                        Press(if (s.backupFolder != null) tr("Carpeta elegida") else tr("Elegir carpeta"), Modifier.fillMaxWidth(), Look.SOFT, if (s.backupFolder != null) I.check else I.folder, small = true) { folder.launch(null) } }
                }
                else -> {
                    T(tr("¿Por dónde empiezas?"), 26.sp, bold = true); Gap(16.dp)
                    if (gym) {
                        Offer(I.wand, tr("Hazme un plan"), tr("Unas preguntas y te monto la rutina") + if (eat) tr(" y lo que comer") else "") { finish(true, Place.Coach, tab = 1) }
                        Offer(I.compass, tr("Elegir una rutina hecha"), tr("Las clásicas, listas para usar")) { finish(true, Place.Explore, tab = 1) }
                        Offer(I.into, tr("Vengo de otra app"), tr("Trae tus entrenos de Hevy, Strong o FitNotes: en Ajustes, «Importar de otra app»")) { finish(true, Place.Options) }
                    }
                    if (eat) Offer(I.label, tr("Guardar mis primeros ingredientes"), tr("Escaneando la etiqueta o a mano")) { finish(true, Place.Pantry(), tab = 3) }
                    Offer(I.bulb, tr("Ver cómo se usa"), tr("Lo básico en un par de minutos")) { finish(true, Place.Guide()) }
                }
            }
        }
    }
    locked?.let { (u, wrong) -> WriteSheet(if (wrong) tr("Contraseña incorrecta") else tr("Esta copia tiene contraseña"), "", tr("Contraseña"), button = tr("Abrir"), secret = true, onClose = { locked = null }) { p -> locked = null; restore(u, p) } }
}

// --- How it is used

private class Lesson(val title: String, val points: List<String>)
/** The pictures are in assets/guide, made by tools/guide.ps1 from the screenshots of the tests. */
private val LESSONS get() = listOf(
    Lesson(tr("Entrenar"), listOf(tr("En Entrenar, abre una rutina y empieza."), tr("Al acabar una serie, toca su ✓. El descanso empieza solo y te avisa al terminar."), tr("Con el móvil bloqueado tienes un minimenú para seguir."))),
    Lesson(tr("Guardar ingredientes"), listOf(tr("Escanea la etiqueta solo la primera vez, o escríbela."), tr("Compara los números con el envase. Lo que esté en amarillo, dos veces."), tr("Ponle un nombre que reconozcas, como «Atún Mercadona». Ya lo tienes para siempre."))),
    Lesson(tr("Hacer recetas"), listOf(tr("En Nutrición, abre Mi biblioteca y toca Recetas."), tr("Junta tus ingredientes y di cuánto lleva de cada uno."), tr("Di para cuántas raciones es. Calorías y nutrientes se suman solos."))),
    Lesson(tr("Apuntar lo que comes"), listOf(tr("En Nutrición, toca Añadir en la comida que sea."), tr("Elige un ingrediente o una receta y cuánto has comido."), tr("¿Comes lo mismo que ayer? En los tres puntos, «Repetir»."))),
    Lesson(tr("Ver cómo avanzas"), listOf(tr("En Progreso están tus récords, medidas, músculos y retos."), tr("Con varias semanas apuntadas, la app calcula lo que gastas de verdad."), tr("Inicio se ordena a tu gusto con el lápiz de arriba."))),
    Lesson(tr("No perder nada"), listOf(tr("Todo está solo en este móvil."), tr("En Ajustes, activa la copia automática en una carpeta tuya."), tr("Para cambiar de móvil: Ajustes, «Pasar a otro móvil»."))),
)

@Composable
fun GuideScreen(first: Int) {
    val pages = rememberPagerState(first) { LESSONS.size }
    val scope = rememberCoroutineScope()
    val end = pages.currentPage == LESSONS.lastIndex
    Page(tr("Cómo se usa"), Nav::back, actions = { if (!end) Press(tr("Saltar"), look = Look.PLAIN, small = true) { Nav.back() } }, bottom = {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.Center) { for (n in LESSONS.indices) Box(Modifier.padding(horizontal = 4.dp).size(7.dp).clip(CircleShape).background(if (n == pages.currentPage) C.accent else C.high)) }
        Press(if (end) tr("Listo") else tr("Siguiente"), Modifier.fillMaxWidth()) { if (end) Nav.back() else scope.launch { pages.animateScrollToPage(pages.currentPage + 1) } }
    }) {
        HorizontalPager(pages, Modifier.fillMaxSize()) { n ->
            val l = LESSONS[n]
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                val b = rememberPicture("guide/$n.jpg@0") { Files.asset(it, "guide/$n.jpg") }
                Box(Modifier.fillMaxWidth().aspectRatio(1.05f).clip(RoundedCornerShape(20.dp)).border(1.dp, C.line, RoundedCornerShape(20.dp)).background(C.bg)) { if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter) }
                Gap(20.dp); T(l.title, 24.sp, bold = true); Gap(10.dp)
                Steps(l.points)
            }
        }
    }
}