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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Store
import com.nutrigym.training.Body
import com.nutrigym.training.Energy
import com.nutrigym.training.Gear
import com.nutrigym.training.Life
import com.nutrigym.training.Measure
import com.nutrigym.training.Muscle
import com.nutrigym.training.Planner
import com.nutrigym.training.Profile
import com.nutrigym.training.Sex
import com.nutrigym.training.Units
import com.nutrigym.training.grouped
import com.nutrigym.training.round
import com.nutrigym.training.short
import java.time.LocalDate

private val HOME = setOf(Gear.DUMBBELL, Gear.NONE)
private val GYM = Gear.entries.toSet() - Gear.OTHER - Gear.SUSPENSION
private val STEPS get() = listOf(tr("Qué buscas"), tr("Sobre ti"), tr("Tus entrenos"), tr("Cómo repartirlo"), tr("Tus medidas"))

private fun Profile.ask(year: Int) = Planner.Ask(goal, level, days, minutes, gear, focus, split, cardio, born?.let { year - it }, abs, warm)

/** One card of several, one chosen. */
@Composable
internal fun Choice(title: String, text: String, on: Boolean, badge: String? = null, onClick: () -> Unit) = Box2(Modifier.padding(bottom = 8.dp), if (on) C.soft else C.card, 14.dp, onClick) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically) { T(title, 16.sp, bold = true, modifier = Modifier.weight(1f, false)); if (badge != null) Badge(badge, modifier = Modifier.padding(start = 8.dp)) }; Dim(text) }
        if (on) Icon(I.check, tr("Elegido"), Modifier.padding(start = 8.dp).size(20.dp), tint = C.accent)
    }
}

/** Age, height and weight while they are written. */
class Person(p: Profile) {
    private val year = LocalDate.now().year
    var age by mutableStateOf(p.born?.let { "${year - it}" }.orEmpty())
    var tall by mutableStateOf(p.height?.let { short(it, 1) }.orEmpty())
    var heavy by mutableStateOf(Store.body.firstNotNullOfOrNull { it.values[Measure.WEIGHT] }?.let { short(round(Units.shown(it, pounds), .1), 1) }.orEmpty())
    val kilos get() = number(heavy)?.let { Units.stored(it, pounds) }?.takeIf { it in 30.0..300.0 }
    val years get() = age.toIntOrNull()
    /** The profile with them. Null, and it says why, if something cannot be. */
    fun into(p: Profile): Profile? {
        val cm = number(tall)?.let { if (it < 3) it * 100 else it }
        Snack.show(when { years != null && years!! !in 12..100 -> tr("Revisa la edad"); cm != null && cm !in 120.0..230.0 -> tr("Revisa la altura, en centímetros"); heavy.isNotEmpty() && kilos == null -> tr("Revisa el peso"); else -> return p.copy(born = years?.let { year - it }, height = cm) })
        return null
    }
    fun saveWeight() {
        val last = Store.body.firstNotNullOfOrNull { it.values[Measure.WEIGHT] }; val now = kilos ?: return
        if (last == null || kotlin.math.abs(last - now) > .06) Store.saveBody(Body(Store.newId(), System.currentTimeMillis(), mapOf(Measure.WEIGHT to now)))
    }
}

@Composable
fun AboutYou(me: Person, p: Profile, set: (Profile) -> Unit) {
    Dim(tr("Sirve para calcular cuánto comer y adaptar el entreno. Puedes dejar en blanco lo que no quieras decir. No sale de este móvil.")); Gap(16.dp)
    Pick(Sex.entries.map { it to if (it == Sex.OTHER) tr("No decirlo") else it.es }, p.sex ?: Sex.OTHER) { set(p.copy(sex = it)) }
    Gap(5.dp); Dim(tr("Las fórmulas cambian según el sexo. Sin él, se usa un valor intermedio.")); Gap(16.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        @Composable fun box(name: String, v: String, hint: String, set: (String) -> Unit) = Column(Modifier.weight(1f)) { Dim(name); Gap(5.dp); Field(v, hint, Modifier.fillMaxWidth(), 20.sp, true, number = true, onChange = set) }
        box(tr("Edad"), me.age, "30") { me.age = it.filter(Char::isDigit).take(3) }; box(tr("Altura (cm)"), me.tall, "175") { me.tall = digits(it, 5) }; box(tr("Peso ({0})", unit), me.heavy, if (pounds) "165" else "75") { me.heavy = digits(it, 5) }
    }
    Title(tr("Tu día, sin contar el entreno"))
    for (l in Life.entries) Choice(l.es, l.text, l == p.life) { set(p.copy(life = l)) }
    Tip(tr("Si estás embarazada, tienes una enfermedad o has tenido problemas con la comida, habla con un profesional antes de seguir un plan."))
}

/** Questions, and a plan with its reasons: the days, what to eat and what to measure. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachScreen() {
    val year = LocalDate.now().year
    val saved = Store.settings.profile
    var p by remember { mutableStateOf(saved?.takeIf { it.gear.isNotEmpty() } ?: (saved ?: Profile()).copy(gear = GYM, track = saved?.track?.ifEmpty { BASIC } ?: BASIC, days = saved?.days?.coerceAtLeast(1) ?: 3)) }
    var step by remember { mutableIntStateOf(0) }
    val me = remember { Person(p) }
    var sources by remember { mutableStateOf(false) }
    val kilosNow = me.kilos
    val years = me.years
    val list = rememberLazyListState()
    LaunchedEffect(step) { list.scrollToItem(0) }
    fun back() { if (step > 0) step-- else Nav.back() }
    if (step > 0) androidx.activity.compose.BackHandler { back() }

    val made = remember(step, p) { if (step < STEPS.size) null else Planner.make(p.ask(year), Store.library) }
    val food = remember(step, p, kilosNow) { if (step < STEPS.size) null else Energy.diet(p, kilosNow, year) }
    fun next() {
        if (step == 1) p = me.into(p) ?: return
        step++
    }
    fun save() {
        Store.change { it.copy(profile = p, diet = if (food != null && it.diet?.own != true) food.diet.copy(fiber = it.diet?.fiber ?: 0, sugar = it.diet?.sugar ?: 0, salt = it.diet?.salt ?: 0.0) else it.diet, weeklyGoal = p.days) }
        me.saveWeight()
        Store.addFolder(tr("Mi plan: {0}", p.goal.es.lowercase()), made!!)
        Nav.home(1); Snack.show(tr("Plan guardado en Mis rutinas"), good = true)
    }

    Page(if (made == null) tr("Plan a tu medida") else tr("Tu plan"), ::back, bottom = {
        if (made == null) Press(if (step == STEPS.lastIndex) tr("Crear plan") else tr("Siguiente"), Modifier.fillMaxWidth(), icon = if (step == STEPS.lastIndex) I.wand else null) { next() }
        else { Press(tr("Guardar y usar"), Modifier.fillMaxWidth()) { save() }; Gap(8.dp); Press(tr("Cambiar respuestas"), Modifier.fillMaxWidth(), Look.SOFT) { step = 0 } }
    }) {
        Scroll(list, end = 20.dp) {
            if (made == null) item("step$step") {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(5.dp)) { for (n in STEPS.indices) Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (n <= step) C.accent else C.high)) }
                T(STEPS[step], 24.sp, bold = true, modifier = Modifier.padding(top = 12.dp, bottom = 12.dp))
                when (step) {
                    0 -> for (g in Planner.Goal.entries) Choice(g.es, g.text, g == p.goal) { p = p.copy(goal = g) }
                    1 -> {
                        AboutYou(me, p) { p = it }
                    }
                    2 -> {
                        Title(tr("Experiencia con pesas"), first = true)
                        for (l in Planner.Level.entries) Choice(l.es, l.text, l == p.level) { p = p.copy(level = l) }
                        Title(tr("Días por semana")); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for (n in 1..6) Chip("$n", n == p.days, Modifier.weight(1f)) { p = p.copy(days = n, split = if (p.split in Planner.possible(n)) p.split else Planner.Split.AUTO) } }
                        Title(tr("Tiempo por sesión")); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for (n in listOf(30, 45, 60, 75, 90)) Chip("$n′", n == p.minutes, Modifier.weight(1f)) { p = p.copy(minutes = n) } }
                        Title(tr("Equipo"))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(tr("Gimnasio"), p.gear == GYM) { p = p.copy(gear = GYM) }; Chip(tr("Mancuernas"), p.gear == HOME) { p = p.copy(gear = HOME) }; Chip(tr("Sin material"), p.gear == setOf(Gear.NONE)) { p = p.copy(gear = setOf(Gear.NONE)) } }
                        Gap(10.dp); Dim(tr("O elige lo que tienes:")); Gap(8.dp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (g in Gear.entries - Gear.NONE - Gear.OTHER) Chip(g.es, g in p.gear) { p = p.copy(gear = (if (g in p.gear) p.gear - g else p.gear + g) + Gear.NONE) } }
                    }
                    3 -> {
                        Dim(tr("Ninguna es mejor por sí misma: con las mismas series por semana, los resultados son casi iguales. Elige la que más te guste.")); Gap(14.dp)
                        for (x in Planner.possible(p.days)) Choice(x.es, if (x == Planner.Split.AUTO) tr("Con {0}: {1}", if (p.days == 1) tr("1 día") else tr("{0} días", p.days), Planner.best(p.days).es.lowercase()) else x.text, x == p.split) { p = p.copy(split = x) }
                        if (p.split == Planner.Split.PARTS || p.split == Planner.Split.PPL && p.days == 3 || p.split == Planner.Split.UPPER_LOWER && p.days == 2) Tip(tr("Con {0} días, cada músculo se entrena una vez por semana o poco más. Funciona, aunque se suele aconsejar dos.", p.days))
                        if (p.days < 3) Tip(tr("Con 3 días o más también podrás elegir empuje, tirón y pierna, o por partes."), C.dim)
                        Title(tr("Más trabajo para… (hasta 2)"))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (m in listOf(Muscle.CHEST, Muscle.SHOULDERS, Muscle.BICEPS, Muscle.TRICEPS, Muscle.LATS, Muscle.QUADS, Muscle.HAMS, Muscle.GLUTES, Muscle.CALVES)) Chip(m.es, m in p.focus) { p = p.copy(focus = if (m in p.focus) p.focus - m else if (p.focus.size < 2) p.focus + m else (p.focus.drop(1) + m).toSet()) } }
                        Gap(12.dp)
                        Toggle(tr("Cardio al final"), p.cardio, if (p.minutes < 45) tr("Hacen falta sesiones de 45 minutos o más") else tr("{0} minutos suaves, dentro del tiempo de la sesión", if (p.minutes >= 75) 20 else 10)) { p = p.copy(cardio = it) }
                        Toggle(tr("Abdominales"), p.abs, tr("Unas series al final de cada día. Apágalo si no quieres trabajarlos")) { p = p.copy(abs = it) }
                        Toggle(tr("Series de calentamiento"), p.warm, tr("En los primeros ejercicios grandes, calculadas solas con el peso de ese día")) { p = p.copy(warm = it) }
                    }
                    else -> {
                        Dim(tr("La báscula no distingue grasa de músculo; la cinta ayuda a verlo. Te avisaremos en Inicio cuando toque y te enseñaremos por dónde pasarla.")); Gap(14.dp)
                        TapeFigure(Measure.WAIST, Modifier.fillMaxWidth().height(210.dp)); Gap(16.dp)
                        Title(tr("Qué quieres seguir"), first = true)
                        TrackPicker(p.track, p.every, { p = p.copy(every = it) }) { p = p.copy(track = it) }
                    }
                }
            } else {
                item("head") { Dim(tr("{0} · {1} · {2} de {3} min", p.goal.es, p.level.es, if (p.days == 1) tr("1 día") else tr("{0} días", p.days), p.minutes)); Gap(12.dp) }
                item("food") {
                    if (food != null) Box2(Modifier.padding(bottom = 12.dp), C.soft) {
                        T(tr("Cada día"), 13.5.sp, C.accent, true); T("${grouped(food.diet.kcal.toDouble())} kcal", 28.sp, bold = true); Gap(10.dp)
                        Row { Fact("${food.diet.protein} g", tr("Proteína"), Modifier.weight(1f)); Fact("${food.diet.carbs} g", tr("Hidratos"), Modifier.weight(1f)); Fact("${food.diet.fat} g", tr("Grasas"), Modifier.weight(1f)) }
                        Gap(10.dp)
                        Dim(tr("Gastas unas {0} kcal al día contando el entreno. ", grouped(food.spent.toDouble())) + if (kotlin.math.abs(food.weekly) < .03) tr("La idea es mantener el peso.") else (kilos(round(kotlin.math.abs(food.weekly), .05)).let { k -> if (food.weekly > 0) tr("A este ritmo, subirías unos {0} por semana.", k) else tr("A este ritmo, bajarías unos {0} por semana.", k) }))
                        Gap(4.dp); Dim(tr("Es un cálculo de partida y puede fallar bastante. Si apuntas lo que comes y tu peso, en tres o cuatro semanas la app te dirá lo que gastas de verdad."))
                        for (x in food.notes) Tip(x)
                        if (Store.settings.diet?.own == true) Tip(tr("Ya tienes unos objetivos puestos a mano: no se cambiarán."))
                    } else Box2(Modifier.padding(bottom = 12.dp)) { T(if (years != null && years < 18) tr("Sin cálculo de calorías") else tr("Faltan datos para calcular qué comer"), 16.sp, bold = true); Gap(4.dp); Dim(if (years != null && years < 18) tr("Hasta los 18 años el cuerpo está creciendo: no conviene que una app te diga cuánto comer. Pregunta a tu médico si lo necesitas.") else tr("Con tu edad, altura y peso te diremos cuántas calorías y proteína tomar.")) }
                }
                item("why") {
                    Box2(Modifier.padding(bottom = 4.dp)) {
                        T(tr("Por qué es así"), 16.sp, bold = true); Gap(8.dp)
                        for (x in remember(made) { Planner.why(p.ask(year), made, Store.library.associateBy { it.id }) }) Row(Modifier.padding(vertical = 5.dp)) { Box(Modifier.padding(top = 8.dp)) { Spot(C.accent, 6) }; T(x, 14.sp, C.dim, modifier = Modifier.padding(start = 12.dp)) }
                        Gap(6.dp); Link(tr("En qué estudios se basa"), I.info) { sources = true }
                    }
                    Title(tr("Los días"))
                }
                days(made)
                item("sets") {
                    Title(tr("Series por semana"))
                    Box2 {
                        val week = remember(made) { Planner.count(made, Store.library.associateBy { it.id }) }
                        BodyMap(remember(week) { week.mapValues { it.value.first } }); Gap(8.dp)
                        val top = maxOf(20.0, week.values.maxOf { it.first })
                        for ((m, v) in week) Meter(if (m == Muscle.LATS) tr("Espalda") else m.es, v.first, top, "${short(v.first, 1)} · ${if (v.second == 1) tr("1 día") else tr("{0} días", v.second)}", wide = 78.dp)
                        Gap(6.dp); Dim(tr("Series por semana y en cuántos días se reparten. Cuando un músculo solo ayuda, la serie cuenta media."))
                    }
                }
            }
        }
    }
    if (sources) Sheet({ sources = false }, tr("En qué se basa")) {
        Dim(tr("El plan lo montan reglas fijas sacadas de estas revisiones y guías, no una inteligencia artificial. Los estudios dan medias de grupos: ajusta según cómo respondas tú."))
        for ((t, x) in Planner.SOURCES) { Gap(14.dp); T(t, 15.5.sp, bold = true); Dim(x) }
        Gap(14.dp); Dim(tr("Los números exactos de calorías, gramos y series por nivel son una elección nuestra dentro de esos márgenes."))
    }
}
