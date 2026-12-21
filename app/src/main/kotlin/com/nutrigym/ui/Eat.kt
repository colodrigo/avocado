package com.nutrigym.ui

import com.nutrigym.training.tr

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.nutrigym.CameraActivity
import com.nutrigym.Engine
import com.nutrigym.LabelScanner
import com.nutrigym.Scan
import com.nutrigym.Store
import com.nutrigym.label.Nutrient
import com.nutrigym.training.Day
import com.nutrigym.training.Diet
import com.nutrigym.training.Energy
import com.nutrigym.training.Entry
import com.nutrigym.training.Food
import com.nutrigym.training.Foods
import com.nutrigym.training.Meal
import com.nutrigym.training.Measure
import com.nutrigym.training.Nutrients
import com.nutrigym.training.grouped
import com.nutrigym.training.round
import com.nutrigym.training.short
import com.nutrigym.training.sum
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

fun kcal(x: Double) = grouped(round(x, 1.0))
private fun grams(x: Double) = "${short(round(x, if (x < 10) .1 else 1.0), 1)} g"
fun mealNow(t: LocalTime = LocalTime.now()) = when (t.hour) { in 5..11 -> Meal.BREAKFAST; in 12..16 -> Meal.LUNCH; in 17..19 -> Meal.SNACK; else -> Meal.DINNER }
fun dayName(d: LocalDate, today: LocalDate = LocalDate.now()) = when (d) { today -> tr("Hoy"); today.minusDays(1) -> tr("Ayer"); today.plusDays(1) -> tr("Mañana"); else -> fullDate(at(d, LocalTime.NOON)) }

// --- The tab

@Composable
fun FoodTab() {
    var shown by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val date = LocalDate.parse(shown)
    val day = Store.day(date)
    var editing by remember { mutableStateOf<Entry?>(null) }
    var menu by remember { mutableStateOf<Meal?>(null) }
    var goals by remember { mutableStateOf(false) }
    var all by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }
    Page(tr("Nutrición"), actions = { Chip(tr("Biblioteca"), false, icon = I.label) { Nav.go(Place.Pantry()) }; Gap(4.dp); Tool(I.chart, tr("Estadísticas de nutrición")) { Nav.go(Place.Stats(1)) }; Tool(I.gear, tr("Objetivos del día")) { goals = true }; if (day.entries.isNotEmpty()) Tool(I.copy, tr("Copiar el día")) { copying = true } }) {
        Scroll {
            item("date") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Tool(I.back, tr("Día anterior")) { shown = date.minusDays(1).toString() }
                    Box(Modifier.weight(1f).tap(tr("Calendario")) { Nav.go(Place.Days) }.padding(vertical = 12.dp), Alignment.Center) { T(dayName(date), 17.sp, bold = true) }
                    Tool(I.next, tr("Día siguiente"), enabled = date < LocalDate.now().plusDays(1)) { shown = date.plusDays(1).toString() }
                }
            }
            item("sum") { DaySum(day.total, day = date, onGoals = { goals = true }) { all = true } }
            for (m in Meal.entries) {
                val l = day.of(m)
                item(m.name) {
                    Box2(Modifier.padding(top = 12.dp), pad = 0.dp) {
                        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            T(m.es, 17.sp, bold = true, modifier = Modifier.weight(1f))
                            if (l.isNotEmpty()) T("${kcal(l.map { it.total }.sum().kcal)} kcal", 14.sp, C.dim, tab = true)
                            Tool(I.more, tr("Opciones de {0}", m.es.lowercase()), size = 20.dp, tint = C.dim) { menu = m }
                        }
                        if (l.isNotEmpty()) l.map { it.total }.sum().let { s -> Dim(tr("Proteína {0} · Hidratos {1} · Grasas {2}", grams(s.protein), grams(s.carbs), grams(s.fat)), size = 13.sp, lines = 1, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 2.dp)) }
                        for (e in l) Row(Modifier.fillMaxWidth().clickable { editing = e }.padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { T(e.name, 15.5.sp, lines = 1); Dim(listOfNotNull(e.grams?.let { "${short(it, 1)} ${if (e.liquid) "ml" else "g"}" }, tr("{0} de proteína", grams(e.total.protein))).joinToString(" · "), lines = 1) }
                            T(kcal(e.total.kcal), 15.5.sp, modifier = Modifier.padding(start = 10.dp), tab = true)
                        }
                        Row(Modifier.fillMaxWidth().clickable { Nav.go(Place.AddFood(date, m)) }.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp).defaultMinSize(minHeight = 24.dp), verticalAlignment = Alignment.CenterVertically) { Icon(I.add, null, Modifier.size(18.dp), tint = C.accent); T(tr("Añadir"), 15.sp, C.accent, true, Modifier.padding(start = 8.dp)) }
                    }
                }
            }
            item("pantry") { Gap(10.dp); Line(tr("Mi biblioteca"), tr("{0} y {1}", count(Store.foods.size, "ingrediente"), count(Store.recipes.size, "receta")), icon = I.recipe, onClick = { Nav.go(Place.Pantry()) }) }
            item("pills") { if (date == LocalDate.now() && Store.supplements.any { it.on }) Doses(tr("Recordatorios"), date, Modifier.padding(top = 10.dp)) else if (Store.supplements.isEmpty()) Line(tr("Recordatorios"), tr("Recordatorios de creatina, omega 3…"), icon = I.pill, onClick = { Nav.go(Place.Supplements) }); if (Store.supplements.isNotEmpty()) Press(tr("Gestionar recordatorios"), Modifier.fillMaxWidth(), Look.PLAIN, small = true) { Nav.go(Place.Supplements) } }
        }
    }
    if (goals) DietSheet { goals = false }
    if (all) Sheet({ all = false }, tr("Todo lo del día")) { Detail(day.total, Store.settings.diet); Gap(10.dp); Dim(tr("Solo suma lo que viene en las etiquetas: si a un alimento le falta un dato, aquí sale de menos.")) }
    editing?.let { e -> EntrySheet(date, e) { editing = null } }
    // The whole day, to another: what is there stays, this is added.
    if (copying) { val today = LocalDate.now(); Menu(if (date in setOf(today, today.minusDays(1), today.plusDays(1))) tr("Copiar todo lo de {0}", dayName(date).lowercase()) else tr("Copiar todo el {0}", dayName(date).lowercase()), listOf(today, today.plusDays(1)).filter { it != date }.map { d ->
        Option(tr("A {0}", dayName(d).lowercase()), I.copy) { val before = Store.day(d); Store.saveDay(before.add(day.entries)); Snack.show(tr("Copiado a {0}", dayName(d).lowercase()), tr("Deshacer")) { Store.saveDay(before) } }
    }) { copying = false } }
    menu?.let { m ->
        val l = day.of(m); val before = (1L..14).firstNotNullOfOrNull { n -> date.minusDays(n).let { d -> Store.day(d).of(m).takeIf { it.isNotEmpty() }?.let { d to it } } }
        Menu(m.es, buildList {
            if (before != null) add(Option(tr("Repetir: {0}", before.second.joinToString { it.name }.let { if (it.length > 40) it.take(40) + "…" else it }), I.copy, detail = dayName(before.first).lowercase().takeIf { it == tr("ayer") }) { Store.saveDay(Store.day(date).add(before.second)) })
            if (l.size > 1 && l.all { it.grams != null }) add(Option(tr("Guardar como receta"), I.recipe) { Foods.recipe("", "", l, Store::food) { id -> Store.recipes.firstOrNull { it.id == id } }?.let { r -> Nav.go(Place.EditRecipe(Cook(r))) } })
            if (l.isNotEmpty()) add(Option(tr("Vaciar"), I.bin, true) { Store.saveDay(day.copy(entries = day.entries - l.toSet())); Snack.show(tr("{0}: vaciado", m.es), tr("Deshacer")) { Store.saveDay(Store.day(date).add(l)) } })
            if (before == null && l.isEmpty()) add(Option(tr("Añadir"), I.add) { Nav.go(Place.AddFood(date, m)) })
        }) { menu = null }
    }
}

/** What has been eaten against what was planned. */
@Composable
fun DaySum(n: Nutrients, modifier: Modifier = Modifier, day: LocalDate = LocalDate.now(), onGoals: () -> Unit, onClick: () -> Unit) {
    val g = Store.settings.diet
    if (g == null) Box2(modifier, C.soft) {
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("${kcal(n.kcal)} kcal", 26.sp, bold = true); Dim(tr("Proteína {0} · Hidratos {1} · Grasas {2}", grams(n.protein), grams(n.carbs), grams(n.fat))) } }
        Gap(12.dp); Dim(tr("¿Cuánto te conviene comer? Se calcula con tu edad, altura, peso y objetivo.")); Gap(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Press(tr("Calcularlo"), Modifier.weight(1f), small = true) { Nav.go(Place.Coach) }; Press(tr("Ponerlo a mano"), Modifier.weight(1f), Look.SOFT, small = true, onClick = onGoals) }
    } else Box2(modifier, onClick = onClick) {
        val left = g.kcal - n.kcal
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring((n.kcal / g.kcal).toFloat(), 112.dp, 10.dp, if (left < -g.kcal * .1) C.warm else C.accent) { Column(horizontalAlignment = Alignment.CenterHorizontally) { T(kcal(abs(left)), 23.sp, bold = true, tab = true); Dim(if (left >= 0) tr("quedan") else tr("de más"), size = 12.sp) } }
            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                T(tr("{0} de {1} kcal", kcal(n.kcal), kcal(g.kcal.toDouble())), 14.sp, C.dim, tab = true); Gap(6.dp)
                Macro(tr("Proteína"), n.protein, g.protein); Macro(tr("Hidratos"), n.carbs, g.carbs); Macro(tr("Grasas"), n.fat, g.fat)
            }
        }
        // The optional goals, only those set. Fibre is to be reached; sugars and salt, not to be passed.
        val extra = listOfNotNull(g.fiber.takeIf { it > 0 }?.let { tr("Fibra {0} de {1} g", (n.fiber ?: 0.0).roundToInt(), it) + if ((n.fiber ?: 0.0) >= it) " ✓" else "" },
            g.sugar.takeIf { it > 0 }?.let { tr("Azúcares {0} de {1} g", (n.sugar ?: 0.0).roundToInt(), it) + if ((n.sugar ?: 0.0) > it) " ⚠" else "" },
            g.salt.takeIf { it > 0 }?.let { tr("Sal {0} de {1} g", short(n.salt ?: 0.0, 1), short(it, 1)) + if ((n.salt ?: 0.0) > it) " ⚠" else "" })
        if (extra.isNotEmpty()) { Gap(10.dp); Dim(extra.joinToString(" · "), size = 13.sp) }
    }
}

@Composable
private fun Macro(name: String, v: Double, goal: Int) = Column(Modifier.padding(vertical = 4.dp)) {
    Row { T(name, 13.5.sp, modifier = Modifier.weight(1f)); T("${v.roundToInt()} / $goal g", 13.sp, C.dim, tab = true) }
    Gap(4.dp)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(C.high)) { Box(Modifier.fillMaxWidth((v / goal.coerceAtLeast(1)).toFloat().coerceIn(.002f, 1f)).clip(RoundedCornerShape(3.dp)).background(if (v >= goal * .9) C.done else C.accent).padding(vertical = 3.dp)) }
}

/** A day with a workout written down. */

@Composable
fun Detail(n: Nutrients, goal: Diet? = null) = Column {
    @Composable fun row(name: String, v: Double?, inside: Boolean = false, u: String = "g") = Row(Modifier.padding(vertical = 5.dp)) { T((if (inside) "    " else "") + name, 15.5.sp, if (inside) C.dim else C.text, modifier = Modifier.weight(1f)); T(if (v == null) "–" else if (u == "kcal") "${kcal(v)} kcal" else grams(v), 15.5.sp, if (inside) C.dim else C.text, !inside, tab = true) }
    // With a goal, it is said under the value: "de 30 g" for what is to be reached, "máx. 6 g" for what is not to be passed.
    @Composable fun aim(t: String?) { if (t != null) Dim(t, Modifier.padding(start = 4.dp, bottom = 4.dp), size = 12.5.sp) }
    row(tr("Energía"), n.kcal, u = "kcal"); row(tr("Grasas"), n.fat); row("saturadas", n.sat, true); row(tr("Hidratos"), n.carbs); row(tr("azúcares"), n.sugar, true)
    aim(goal?.sugar?.takeIf { it > 0 }?.let { tr("Azúcares: máximo {0} g", it) + if ((n.sugar ?: 0.0) > it) tr(" · te has pasado") else "" })
    row(tr("Fibra"), n.fiber); aim(goal?.fiber?.takeIf { it > 0 }?.let { tr("Fibra: al menos {0} g", it) + if ((n.fiber ?: 0.0) >= it) tr(" · conseguido") else "" })
    row(tr("Proteína"), n.protein); row(tr("Sal"), n.salt)
    aim(goal?.salt?.takeIf { it > 0 }?.let { tr("Sal: máximo {0} g", short(it, 1)) + if ((n.salt ?: 0.0) > it) tr(" · te has pasado") else "" })
}

/** The goals of the day, by hand or as calculated. */
@Composable
fun DietSheet(onClose: () -> Unit) = Sheet(onClose, tr("Objetivos del día")) {
    val d = Store.settings.diet
    var kcal by remember { mutableStateOf(d?.kcal?.toString().orEmpty()) }; var p by remember { mutableStateOf(d?.protein?.toString().orEmpty()) }; var c by remember { mutableStateOf(d?.carbs?.toString().orEmpty()) }; var f by remember { mutableStateOf(d?.fat?.toString().orEmpty()) }
    @Composable fun row(name: String, v: String, u: String, decimal: Boolean = false, set: (String) -> Unit) = Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { T(name, 16.sp, modifier = Modifier.weight(1f)); Field(v, "0", Modifier.width(110.dp), number = true, color = C.high) { set(if (decimal) digits(it).take(5) else it.filter(Char::isDigit).take(5)) }; T("  $u", 15.sp, C.dim, modifier = Modifier.width(44.dp)) }
    row(tr("Energía"), kcal, "kcal") { kcal = it }; row(tr("Proteína"), p, "g") { p = it }; row(tr("Hidratos"), c, "g") { c = it }; row(tr("Grasas"), f, "g") { f = it }
    var fib by remember { mutableStateOf(d?.fiber?.takeIf { it > 0 }?.toString().orEmpty()) }; var sug by remember { mutableStateOf(d?.sugar?.takeIf { it > 0 }?.toString().orEmpty()) }
    var salt by remember { mutableStateOf(d?.salt?.takeIf { it > 0 }?.let { short(it, 1) }.orEmpty()) }
    Gap(8.dp); Dim(tr("Opcional"))
    row(tr("Fibra, al menos"), fib, "g") { fib = it }; row(tr("Azúcares, como mucho"), sug, "g") { sug = it }; row(tr("Sal, como mucho"), salt, "g", decimal = true) { salt = it }
    fun extra(x: Diet) = x.copy(fiber = fib.toIntOrNull() ?: 0, sugar = sug.toIntOrNull() ?: 0, salt = number(salt) ?: 0.0)
    val sum = (p.toIntOrNull() ?: 0) * 4 + (c.toIntOrNull() ?: 0) * 4 + (f.toIntOrNull() ?: 0) * 9; val k = kcal.toIntOrNull() ?: 0
    if (k > 0 && sum > 0 && abs(sum - k) > k * .07) Tip(tr("Los gramos suman {0} kcal, no {1}.", kcal(sum.toDouble()), kcal(k.toDouble())))
    if (k in 1..1199) Tip(tr("Es muy poco para un adulto. No bajes de ahí sin que lo siga un profesional."))
    Gap(14.dp)
    Press(tr("Guardar"), Modifier.fillMaxWidth(), enabled = k >= 500) { Store.change { it.copy(diet = extra(Diet(k, p.toIntOrNull() ?: 0, c.toIntOrNull() ?: 0, f.toIntOrNull() ?: 0, own = true))) }; onClose() }
    Gap(8.dp)
    val auto = Store.settings.profile?.let { Energy.diet(it, Store.body.firstNotNullOfOrNull { b -> b.values[Measure.WEIGHT] }, LocalDate.now().year)?.diet }
    if (auto != null) Press(tr("Usar lo calculado: {0} kcal", kcal(auto.kcal.toDouble())), Modifier.fillMaxWidth(), Look.SOFT) { Store.change { it.copy(diet = extra(auto)) }; onClose() }
    else Press(tr("Calcularlo con mis datos"), Modifier.fillMaxWidth(), Look.SOFT) { onClose(); Nav.go(Place.Coach) }
}

// --- Adding

@Composable
internal fun QuickSheet(onClose: () -> Unit, onSave: (Entry) -> Unit) = Sheet(onClose, tr("Solo calorías")) {
    var name by remember { mutableStateOf("") }; val v = remember { mutableStateMapOf<String, String>() }
    Dim(tr("Para cuando comes fuera o no tienes la etiqueta.")); Gap(12.dp)
    Field(name, tr("Qué es (opcional)"), Modifier.fillMaxWidth(), color = C.high) { name = it }; Gap(8.dp)
    for ((k, u) in listOf(tr("Energía") to "kcal", tr("Proteína") to "g", tr("Hidratos") to "g", tr("Grasas") to "g")) Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { T(k, 16.sp, modifier = Modifier.weight(1f)); Field(v[k].orEmpty(), if (k == tr("Energía")) "0" else "–", Modifier.width(110.dp), number = true, color = C.high) { v[k] = digits(it) }; T("  $u", 15.sp, C.dim, modifier = Modifier.width(44.dp)) }
    Gap(14.dp)
    fun n(k: String) = number(v[k].orEmpty()) ?: 0.0
    val typed = Nutrients(n(tr("Energía")), n(tr("Proteína")), n(tr("Hidratos")), n(tr("Grasas")))
    val e = if (typed.kcal > 0) typed else typed.copy(kcal = typed.sum)
    Press(tr("Añadir"), Modifier.fillMaxWidth(), enabled = e.kcal > 0) { onSave(Entry(0, Meal.OTHER, name.trim().ifEmpty { tr("Calorías sueltas") }, e)); onClose() }
}

@Composable
internal fun AmountSheet(f: Food, first: Double, button: String, onClose: () -> Unit, extra: @Composable (Double) -> Unit = {}, onSave: (Double) -> Unit) = Sheet(onClose, f.name) {
    var text by remember { mutableStateOf(short(first, 1)) }
    val g = number(text) ?: 0.0
    Row(verticalAlignment = Alignment.CenterVertically) {
        Round(I.minus, tr("Menos")) { text = short((g - if (g > 50) 10 else 5).coerceAtLeast(0.0), 1) }
        Field(text, "0", Modifier.weight(1f).padding(horizontal = 10.dp), 24.sp, true, number = true, color = C.high) { text = digits(it) }
        T(f.unit, 18.sp, C.dim, modifier = Modifier.padding(end = 10.dp)); Round(I.add, tr("Más")) { text = short(g + if (g >= 50) 10 else 5, 1) }
    }
    Gap(10.dp)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        val s = f.serving; val name = f.servingName.ifEmpty { tr("ración") }
        if (s != null) for ((k, t) in listOf(.5 to "½ $name", 1.0 to "1 $name", 2.0 to "2 × $name")) Chip(t, abs(g - s * k) < .05) { text = short(s * k, 1) }
        for (x in listOf(50.0, 100.0, 150.0, 200.0, 250.0)) Chip("${short(x)} ${f.unit}", g == x) { text = short(x) }
    }
    Gap(14.dp)
    val n = f.per * (g / 100)
    Row { Fact(kcal(n.kcal), "kcal", Modifier.weight(1f)); Fact(grams(n.protein), tr("Proteína"), Modifier.weight(1f)); Fact(grams(n.carbs), tr("Hidratos"), Modifier.weight(1f)); Fact(grams(n.fat), tr("Grasas"), Modifier.weight(1f)) }
    Gap(16.dp)
    Press(button, Modifier.fillMaxWidth(), enabled = g > 0) { onSave(g); onClose() }
    extra(g)
}

@Composable
private fun EntrySheet(date: LocalDate, e: Entry, onClose: () -> Unit) {
    fun change(f: (Entry) -> Entry?) = Store.saveDay(Store.day(date).let { d -> d.copy(entries = d.entries.mapNotNull { if (it.key == e.key) f(it) else it }) })
    fun drop() { change { null }; onClose(); Snack.show(tr("{0}: quitado", e.name), tr("Deshacer")) { Store.saveDay(Store.day(date).add(listOf(e))) } }
    // [now]: the amount written in the sheet, kept also when it goes to another meal.
    @Composable fun rest(now: Double? = null) {
        Gap(12.dp); Dim(tr("Pasar a otra comida")); Gap(6.dp)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { for (m in Meal.entries) if (m != e.meal) Chip(m.es, false) {
            change { x -> val g0 = e.grams; if (now != null && now > 0 && g0 != null && g0 > 0) x.copy(meal = m, grams = now, total = e.total * (now / g0)) else x.copy(meal = m) }
            onClose(); Snack.show(tr("{0}: a {1}", e.name, m.es.lowercase()))
        } }
        Gap(10.dp); Press(tr("Quitar"), Modifier.fillMaxWidth(), Look.DANGER) { drop() }
    }
    val g = e.grams
    if (g == null || g <= 0) Sheet(onClose, e.name) { Detail(e.total); Gap(14.dp); rest() }
    // What was written, not the food as it is now.
    else AmountSheet(Food(e.food.orEmpty(), e.name, per = e.total * (100 / g), liquid = e.liquid, serving = Store.edible(e.food)?.serving, servingName = Store.edible(e.food)?.servingName.orEmpty()), g, tr("Guardar"), onClose, { now -> rest(now) }) { x -> change { it.copy(grams = x, total = e.total * (x / g)) } }
}

// --- A food

private val FIELDS get() = listOf(Nutrient.KCAL to tr("Energía"), Nutrient.FAT to tr("Grasas"), Nutrient.SAT to tr("    saturadas"), Nutrient.CARB to tr("Hidratos"), Nutrient.SUGAR to tr("    azúcares"), Nutrient.FIBER to tr("Fibra"), Nutrient.PROTEIN to tr("Proteína"), Nutrient.SALT to tr("Sal"))

@Composable
fun EditFoodScreen(p: Place.EditFood) {
    val c = LocalContext.current
    var name by rememberSaveable { mutableStateOf(p.food.name) }
    var brand by rememberSaveable { mutableStateOf(p.food.brand) }
    var liquid by rememberSaveable { mutableStateOf(p.food.liquid) }
    var serving by rememberSaveable { mutableStateOf(p.food.serving?.let { short(it, 1) }.orEmpty()) }
    var unitName by rememberSaveable { mutableStateOf(p.food.servingName) }
    val v = remember { mutableStateMapOf<Nutrient, String>().also { m -> if (p.food.id.isNotEmpty()) p.food.per.let { n -> for ((k, x) in listOf(Nutrient.KCAL to n.kcal, Nutrient.PROTEIN to n.protein, Nutrient.CARB to n.carbs, Nutrient.FAT to n.fat, Nutrient.SUGAR to n.sugar, Nutrient.SAT to n.sat, Nutrient.FIBER to n.fiber, Nutrient.SALT to n.salt)) if (x != null) m[k] = short(x, 2) } } }
    var scan by remember { mutableStateOf<Scan?>(null) }
    var doubt by remember { mutableStateOf<Set<Nutrient>>(emptySet()) }
    var busy by remember { mutableStateOf(false) }
    fun use(s: Scan) { scan = s; doubt = s.result.doubtful; v.clear(); for ((k, x) in s.result.values) v[k] = short(x, 2); Snack.show(if (s.result.values.isEmpty()) tr("No he podido leer la tabla. Prueba otra vez o escríbelo") else if (s.result.portion != null) tr("Solo da la ración de {0} g: pasado a 100 g. Compruébalo", short(s.result.portion!!, 1)) else if (s.result.joined > 0) tr("Unida al girar el envase: comprueba todos los valores") else if (doubt.isEmpty()) tr("Leída. Compárala con la etiqueta") else tr("Comprueba lo marcado en amarillo")) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> if (r.resultCode == Activity.RESULT_OK) Scan.last?.let(::use); Scan.last = null }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) { busy = true; val app = c.applicationContext; val main = android.os.Handler(app.mainLooper)
            Thread {
                val s = runCatching {
                    val f = File(File(app.cacheDir, "photos").apply { mkdirs() }, "label.jpg"); app.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
                    val start = System.currentTimeMillis(); val b = LabelScanner.load(f)!!; val e = Engine.get(app); val passes = e.passes(b)
                    Scan(e.best(passes), listOf(b))
                }.getOrNull()
                main.post { busy = false; if (s == null) Snack.show(tr("Esa foto no se puede leer")) else use(s) }
            }.start()
        }
    }
    var opened by rememberSaveable { mutableStateOf(false) }
    if (p.scan) androidx.compose.runtime.LaunchedEffect(Unit) { if (!opened) { opened = true; camera.launch(Intent(c, CameraActivity::class.java)) } }
    fun save() {
        fun n(k: Nutrient) = number(v[k].orEmpty())
        val n = Nutrients(0.0, n(Nutrient.PROTEIN) ?: 0.0, n(Nutrient.CARB) ?: 0.0, n(Nutrient.FAT) ?: 0.0, n(Nutrient.SUGAR), n(Nutrient.SAT), n(Nutrient.FIBER), n(Nutrient.SALT)).let { it.copy(kcal = n(Nutrient.KCAL) ?: it.sum) }
        if (name.isBlank()) { Snack.show(tr("Ponle un nombre")); return }
        if (n.kcal <= 0 && n(Nutrient.KCAL) == null) { Snack.show(tr("Faltan las calorías")); return }
        val f = p.food.copy(id = p.food.id.ifEmpty { Store.newId() }, name = name.trim(), brand = brand.trim(), per = n, liquid = liquid, serving = number(serving)?.takeIf { it > 0 }, servingName = unitName.trim())
        Store.saveFood(f)
        Nav.back(); p.onDone(f)
    }
    Page(if (p.food.id.isEmpty()) tr("Ingrediente nuevo") else tr("Editar ingrediente"), Nav::back, bottom = { Press(tr("Guardar"), Modifier.fillMaxWidth()) { save() } }) {
        Scroll(end = 20.dp) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Press(tr("Escanear"), Modifier.weight(1f), Look.SOFT, I.label, small = true) { camera.launch(Intent(c, CameraActivity::class.java)) }; Press(if (busy) tr("Leyendo…") else tr("Desde una foto"), Modifier.weight(1f), Look.SOFT, I.photo, enabled = !busy, small = true) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
                Gap(12.dp)
                Field(name, tr("Nombre, como «Atún Mercadona»"), Modifier.fillMaxWidth(), 18.sp, true) { name = it }; Gap(8.dp); Field(brand, tr("Marca (opcional)"), Modifier.fillMaxWidth()) { brand = it }
                Gap(14.dp); Pick(listOf(false to tr("Por 100 g"), true to tr("Por 100 ml")), liquid) { liquid = it }; Gap(6.dp)
                for ((k, t) in FIELDS) Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(t, 16.sp, if (t.startsWith(" ")) C.dim else C.text, modifier = Modifier.weight(1f))
                    if (k in doubt) Icon(I.info, tr("Comprobar"), Modifier.padding(end = 8.dp).size(18.dp), tint = C.warm)
                    Field(v[k].orEmpty(), "–", Modifier.width(110.dp), number = true, color = if (k in doubt) Color(0xFF3B2A08) else C.card) { x -> v[k] = digits(x); doubt = doubt - k }
                    T("  ${if (k == Nutrient.KCAL) "kcal" else "g"}", 15.sp, C.dim, modifier = Modifier.width(44.dp))
                }
                fun n(k: Nutrient) = number(v[k].orEmpty()) ?: 0.0
                val adds = Nutrients(0.0, n(Nutrient.PROTEIN), n(Nutrient.CARB), n(Nutrient.FAT), fiber = n(Nutrient.FIBER)).sum; val says = n(Nutrient.KCAL)
                if (says > 0 && adds > 0 && abs(adds - says) > maxOf(25.0, says * .2)) Tip(tr("Los nutrientes suman unas {0} kcal. Revisa los números, salvo que lleve alcohol o edulcorantes.", kcal(adds)))
                Title(tr("Una unidad (opcional)"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Field(unitName, tr("yogur, loncha, vaso…"), Modifier.weight(1f)) { unitName = it }; Field(serving, "0", Modifier.width(96.dp), number = true) { serving = digits(it) }; T(if (liquid) "ml" else "g", 15.sp, C.dim) }
            }
        }
    }
}

// --- Statistics of food

@Composable
fun FoodStats() {
    val today = LocalDate.now()
    var days by rememberSaveable { mutableIntStateOf(7) }
    val diary = Store.diary
    val g = Store.settings.diet
    val span = remember(diary, days, today) { (days - 1 downTo 0).map { n -> today.minusDays(n.toLong()).let { d -> d to diary[d.toString()]?.total } } }
    // Today is not over: it counts only if there is nothing else.
    val knownDays = span.dropLast(1).filter { it.second != null }.ifEmpty { span.takeLast(1).filter { it.second != null } }
    val known = knownDays.map { it.second!! }
    // Each day against its own goal: a day with a workout may have more calories.
    fun met(g: Diet) = knownDays.count { (d, n) -> abs(n!!.kcal - g.kcal) <= g.kcal * .1 }
    Scroll(end = 40.dp) {
        item {
            Pick(listOf(7 to tr("7 días"), 30 to tr("30 días"), 90 to tr("3 meses")), days) { days = it }; Gap(12.dp)
            if (known.isEmpty()) { Nothing(I.label, tr("Nada apuntado en este tiempo"), tr("Apunta lo que comes en Nutrición y aquí verás tus medias.")); return@item }
            fun mean(f: (Nutrients) -> Double) = known.map(f).average()
            Box2 {
                if (days == 90) { val w = span.chunked(7).map { c -> c.first().first to c.mapNotNull { it.second?.kcal }.let { if (it.isEmpty()) 0.0 else it.average() } }; Bars(w.map { it.second }, w.map { tr("Media de la semana del {0}", day(it.first)) }, w.mapIndexed { n, (d, _) -> if (n % 4 == 0) day(d) else null }, goal = g?.kcal?.toDouble(), value = { "${kcal(it)} kcal" }, axis = { kcal(it) }) }
                else Bars(span.map { it.second?.kcal ?: 0.0 }, span.map { dayName(it.first) }, span.mapIndexed { n, (d, _) -> if (days == 7) WEEK[d.dayOfWeek.value - 1].toString() else if (n % 7 == 0) day(d) else null }, goal = g?.kcal?.toDouble(), value = { "${kcal(it)} kcal" }, axis = { kcal(it) })
                if (g != null) { Gap(6.dp); Dim(tr("La línea es tu objetivo.")) }
            }
            Title(tr("Media de los días apuntados"))
            Box2 {
                Row { Fact("${kcal(mean { it.kcal })}", "kcal", Modifier.weight(1f)); Fact(grams(mean { it.protein }), tr("Proteína"), Modifier.weight(1f)); Fact(grams(mean { it.carbs }), tr("Hidratos"), Modifier.weight(1f)); Fact(grams(mean { it.fat }), tr("Grasas"), Modifier.weight(1f)) }
                Gap(12.dp); val before = span.dropLast(1).any { it.second != null }
                Dim((if (before) tr("{0} con comida apuntada, sin contar hoy.", count(known.size, "día")) else tr("Solo cuenta lo de hoy: aún no hay más días.")) + if (g == null || !before) "" else tr(" Cumpliste las calorías {0} de {1} días y la proteína {2} de {3}.", met(g), known.size, known.count { it.protein >= g.protein * .9 }, known.size))
            }
            Title(tr("De dónde salen las calorías"))
            Box2 { val p = mean { it.protein } * 4; val c = mean { it.carbs } * 4; val f = mean { it.fat } * 9; val all = (p + c + f).coerceAtLeast(1.0); for ((n, x) in listOf(tr("Proteína") to p, tr("Hidratos") to c, tr("Grasas") to f)) Meter(n, x / all, 1.0, "${Math.round(x / all * 100)} %") }
            Spending()
        }
    }
}

/** What the weight and the diary say together. */
@Composable
private fun Spending() {
    val today = LocalDate.now()
    // One list of weights for both, so that they cannot disagree on a weight at the edge of the 4 weeks.
    val w = remember(Store.body, today) { weights() }
    val trend = remember(w) { Energy.trend(w) }
    val real = remember(Store.diary, w, trend, today) { if (trend == null) null else Energy.real((1L..28).mapNotNull { Store.diary[today.minusDays(it).toString()]?.total?.kcal?.takeIf { k -> k > 500 } }, w) }
    Title(tr("Lo que gastas de verdad"))
    Box2 {
        if (real == null) { T(tr("Todavía no se puede saber"), 16.sp, bold = true); Gap(4.dp); Dim(tr("Hacen falta al menos 14 días apuntados y 4 pesadas repartidas en las últimas 4 semanas. Con eso, la app compara lo que comes con lo que cambia tu peso.")) }
        else {
            T(tr("Unas {0} kcal al día", kcal(real.toDouble())), 22.sp, bold = true); Gap(4.dp)
            Dim(tr("Calculado con lo que has apuntado y tu peso de las últimas 4 semanas ({0} por semana). Si no apuntas todo lo que comes, saldrá de menos.", (if ((trend ?: 0.0) >= 0) "+" else "−") + kilos(round(abs(trend ?: 0.0), .05))))
            val p = Store.settings.profile; val kg = Store.body.firstNotNullOfOrNull { it.values[Measure.WEIGHT] }
            if (p?.height != null && p.born != null && kg != null && today.year - p.born!! >= 18) {
                val d = Energy.plan(p.goal, kg, p.height!!, Energy.resting(p.sex, kg, p.height!!, today.year - p.born!!), real.toDouble()).diet
                if (abs(d.kcal - (Store.settings.diet?.kcal ?: 0)) >= 60) { Gap(12.dp); Press(tr("Ajustar mi objetivo a {0} kcal", kcal(d.kcal.toDouble())), Modifier.fillMaxWidth(), Look.SOFT, small = true) { Store.change { it.copy(diet = d.keeping(it.diet)) }; Snack.show(tr("Objetivo cambiado")) } }
            }
        }
    }
}

// --- A day with everything

@Composable
fun OnDayScreen(d: LocalDate) {
    var all by remember { mutableStateOf(false) }
    val h = Store.history; val food = Store.diary[d.toString()]; val body = Store.body.filter { date(it.at) == d }
    Page(dayName(d), Nav::back) {
        Scroll(end = 40.dp) {
            item {
                Title(tr("Entreno"), first = true)
                val l = h.on(d)
                for (w in l) WorkoutCard(w, h.summary(w.id), Modifier.padding(bottom = 12.dp))
                if (l.isEmpty()) Box2 { Dim(tr("Ese día no hay ningún entreno."), size = 15.sp); Gap(10.dp); Press(tr("Apuntar un entreno"), look = Look.SOFT, small = true, icon = I.add) { Nav.go(Place.Edit(Editor.past(com.nutrigym.training.Workout("", "", at(d, LocalTime.of(18, 0)), at(d, LocalTime.of(19, 0))), true))) } }
                Title(tr("Comidas"))
                if (food == null) Box2 { Dim(tr("No apuntaste nada."), size = 15.sp); Gap(10.dp); Press(tr("Añadir comida"), look = Look.SOFT, small = true, icon = I.add) { Nav.go(Place.AddFood(d, Meal.LUNCH)) } }
                else {
                    DaySum(food.total, day = d, onGoals = { Nav.home(3) }) { all = true }
                    Gap(10.dp)
                    Box2 { for (m in Meal.entries) { val x = food.of(m); if (x.isNotEmpty()) Row(Modifier.padding(vertical = 5.dp)) { Column(Modifier.weight(1f)) { T(m.es, 15.sp, bold = true); Dim(x.joinToString { it.name }, lines = 2) }; T("${kcal(x.map { it.total }.sum().kcal)} kcal", 14.sp, C.dim, modifier = Modifier.padding(start = 10.dp), align = TextAlign.End, tab = true) } }
                        Gap(8.dp); Press(tr("Añadir comida"), look = Look.SOFT, small = true, icon = I.add) { Nav.go(Place.AddFood(d, Meal.OTHER)) } }
                }
                if (body.isNotEmpty()) { Title(tr("Medidas")); Box2(onClick = { Nav.go(Place.Bodies) }) { for (b in body) for ((m, v) in b.values) Row(Modifier.padding(vertical = 4.dp)) { T(m.es, 15.sp, modifier = Modifier.weight(1f)); T(if (m == Measure.WEIGHT) kilos(round(v, .1)) else "${short(v, 1)} ${m.unit}", 15.sp, bold = true, tab = true) } } }
            }
        }
    }
    if (all && food != null) Sheet({ all = false }, tr("Todo lo del día")) { Detail(food.total, Store.settings.diet) }
}
