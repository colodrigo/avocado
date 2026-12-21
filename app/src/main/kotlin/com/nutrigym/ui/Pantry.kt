package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.nutrigym.training.Food
import com.nutrigym.training.Foods
import com.nutrigym.training.Meal
import com.nutrigym.training.Part
import com.nutrigym.training.Recipe
import com.nutrigym.training.round
import com.nutrigym.training.short
import com.nutrigym.training.sum
import java.time.LocalDate

/** The food just made, for the screen under it: that one is composed again on the way back. */
var justMade: Food? = null

fun count(n: Int, one: String) = Tr.count(n, one)

/**
 * The two shelves of the user, ingredients and recipes. With [meal], to choose what was eaten; with [into], to fill a
 * recipe; with neither, to look after them.
 */
@Composable
fun PantryScreen(date: LocalDate = LocalDate.now(), meal: Meal? = null, into: Cook? = null, first: Int = 0) {
    var words by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(first) }
    var food by remember { mutableStateOf(if (meal == null) null else justMade.also { justMade = null }) }
    var menu by remember { mutableStateOf<Food?>(null) }
    var quick by remember { mutableStateOf(false) }
    val recipes = remember(Store.recipes, Store.foods) { Store.recipes.associateBy { it.id } }
    val dishes = remember(recipes) { Store.recipes.mapNotNull { it.food(Store::food) } }
    val list = remember(words, tab, Store.foods, dishes) {
        val l = if (into != null) Store.foods else if (words.isNotBlank()) Store.foods + dishes else if (tab == 0) Store.foods else dishes
        Foods.search(l, words).let { if (meal == null && words.isBlank()) it.sortedBy { f -> com.nutrigym.training.Library.plain(f.name) } else it }
    }
    // Writing a meal: the pinned and the most eaten first.
    val top = remember(list, Store.settings.pinned) { if (meal == null || into != null || words.isNotBlank()) emptySet() else (list.filter { it.id in Store.settings.pinned } + list.filter { it.times >= 3 }.sortedByDescending { it.times }.take(5)).map { it.id }.toSet() }
    val shown = remember(list, top) { if (top.isEmpty()) list else top.mapNotNull { id -> list.firstOrNull { it.id == id } } + list.filter { it.id !in top } }
    val here = if (meal == null) emptyList() else Store.day(date).of(meal)
    fun create(scan: Boolean) = Nav.go(Place.EditFood(Food("", words.trim()), scan) { if (into != null) into.add(it) else if (meal != null) justMade = it })
    fun cook(r: Recipe) = Nav.go(Place.EditRecipe(Cook(r)) { if (meal != null) justMade = it.food(Store::food) })
    fun edit(f: Food) { val r = recipes[f.id]; if (r != null) Nav.go(Place.EditRecipe(Cook(r))) else Nav.go(Place.EditFood(f)) }
    fun eat(f: Food, g: Double, m: Meal) { Store.eat(date, f, g, m); Snack.show("${f.name}: ${short(g, 1)} ${f.unit}", tr("Deshacer")) { Store.day(date).entries.lastOrNull { it.food == f.id }?.let { e -> Store.dropEntry(date, e.key) } } }

    Page(
        if (into != null) tr("Elegir ingredientes") else if (meal == null) tr("Mi biblioteca") else "${meal.es} · ${dayName(date).lowercase()}", Nav::back,
        bottom = if (into != null) ({ Press(if (into.rows.isEmpty()) tr("Volver a la receta") else tr("Listo · {0}", count(into.rows.size, "ingrediente")), Modifier.fillMaxWidth()) { Nav.back() } })
        else if (here.isEmpty()) null else ({ Press(tr("Listo · {0} kcal", kcal(here.map { it.total }.sum().kcal)), Modifier.fillMaxWidth()) { Nav.back() } }),
    ) {
        Scroll(end = 30.dp) {
            item("top") {
                Field(words, if (into != null) tr("Buscar un ingrediente") else tr("Buscar ingredientes y recetas"), Modifier.fillMaxWidth(), icon = I.search) { words = it }
                Gap(10.dp)
                if (into == null && words.isBlank()) { Pick(listOf(0 to tr("Ingredientes"), 1 to tr("Recetas")), tab) { tab = it }; Gap(10.dp) }
                if (into != null || tab == 0 || words.isNotBlank()) {
                    Press(tr("Escanear etiqueta"), Modifier.fillMaxWidth(), icon = I.label) { create(true) }; Gap(8.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Press(tr("Escribirlo"), Modifier.weight(1f), Look.SOFT, I.pen, small = true) { create(false) }; if (meal != null) Press(tr("Solo calorías"), Modifier.weight(1f), Look.SOFT, I.flame, small = true) { quick = true } }
                } else Press(tr("Nueva receta"), Modifier.fillMaxWidth(), icon = I.add) { cook(Recipe("", "")) }
                Gap(10.dp)
                if (list.isEmpty()) {
                    if (words.isNotBlank()) Centre(tr("No lo tienes guardado. Escanéalo o escríbelo."))
                    else if (tab == 1 && into == null) Nothing(I.recipe, tr("Aún no tienes recetas"), tr("Junta tus ingredientes, di cuánto lleva de cada uno y la app suma lo demás. Luego la apuntas de un toque."))
                    else Nothing(I.label, tr("Aún no tienes ingredientes"), tr("Escanea la etiqueta de lo que comes una sola vez, ponle nombre y ya lo tendrás siempre aquí."))
                }
            }
            items(shown.size, { shown[it].id }, { 1 }) { n -> Column {
                val f = shown[n];
                if (top.isNotEmpty() && n == 0) Dim(tr("Frecuentes"), Modifier.padding(top = 4.dp))
                if (top.isNotEmpty() && n == top.size && n < shown.size) Dim(tr("Todos"), Modifier.padding(top = 14.dp))
                val r = recipes[f.id]; val g = if (meal == null) (if (r != null) f.serving!! else 100.0) else f.last ?: f.serving ?: 100.0
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { if (into != null) into.toggle(f) else if (meal != null) food = f else edit(f) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { if (f.id in top && f.id in Store.settings.pinned) androidx.compose.material3.Icon(I.pin, tr("Fijado"), Modifier.padding(end = 6.dp).then(Modifier.size(15.dp)), tint = C.warm); T(f.name, 16.sp, lines = 2) }
                        val amount = if (f.serving != null && kotlin.math.abs(g - f.serving!!) < .05) "1 ${f.servingName.ifEmpty { tr("ración") }} (${short(g, 0)} ${f.unit})" else "${short(g, 1)} ${f.unit}"
                        Dim((if (f.brand.isEmpty()) "" else f.brand + " · ") + "$amount: ${kcal(f.per.kcal * g / 100)} kcal", lines = 1)
                        if (r != null) Dim(r.parts.joinToString { (Store.food(it.food) ?: it.last).name }, lines = 1, size = 12.5.sp)
                    }
                    if (into != null) { val on = into.has(f); Tool(if (on) I.check else I.add, if (on) tr("Quitar {0}", f.name) else tr("Añadir {0}", f.name), tint = if (on) C.done else C.accent) { into.toggle(f) } }
                    else {
                        Tool(I.more, tr("Opciones de {0}", f.name), size = 20.dp, tint = C.dim) { menu = f }
                        if (meal != null) Tool(I.add, tr("Añadir {0}", f.name), tint = C.accent) { eat(f, g, meal) }
                    }
                }
            } }
        }
    }
    food?.let { f -> AmountSheet(f, f.last ?: f.serving ?: 100.0, tr("Añadir"), { food = null }) { g -> if (meal != null) eat(f, g, meal) else eat(f, g, mealNow()) } }
    menu?.let { f ->
        val r = recipes[f.id]
        Menu(f.name, listOfNotNull(
            if (meal == null) Option(tr("Apuntarlo ahora"), I.add, detail = mealNow().es.lowercase()) { food = f } else null,
            Option(tr("Editar"), I.pen) { edit(f) },
            (f.id in Store.settings.pinned).let { on -> Option(if (on) tr("Quitar de frecuentes") else tr("Fijar en frecuentes"), I.pin, detail = if (on) null else tr("sale arriba al apuntar una comida")) { Store.change { it.copy(pinned = if (on) it.pinned - f.id else it.pinned + f.id) } } },
            if (r != null) Option(tr("Hacer otra parecida"), I.copy) { cook(r.copy(id = "", name = r.name + tr(" (otra)"), last = null, used = 0, times = 0)) } else null,
            Option(if (r != null) tr("Borrar receta") else tr("Borrar ingrediente"), I.bin, true) {
                if (r != null) Store.deleteRecipe(r.id) else Store.deleteFood(f.id)
                Snack.show(tr("Borrado. Lo que ya apuntaste sigue igual"), tr("Deshacer")) { if (r != null) Store.saveRecipe(r) else Store.saveFood(f) }
            },
        )) { menu = null }
    }
    if (quick) QuickSheet({ quick = false }) { e -> if (meal != null) Store.saveDay(Store.day(date).add(listOf(e.copy(meal = meal)))) }
}

// --- A recipe

/** A recipe while it is written. It lives in its place, so that going to look for ingredients does not lose it. */
class Cook(val from: Recipe) {
    class Row(val food: Food, grams: Double) { var text by mutableStateOf(short(grams, 1)); val grams get() = number(text) ?: 0.0 }
    var name by mutableStateOf(from.name)
    var portions by mutableIntStateOf(from.portions)
    var cooked by mutableStateOf(from.cooked?.let { short(it, 1) }.orEmpty())
    val rows = mutableStateListOf<Row>().apply { from.parts.forEach { add(Row(Store.food(it.food) ?: it.last, it.grams)) } }
    fun has(f: Food) = rows.any { it.food.id == f.id }
    fun add(f: Food) { if (!has(f)) rows += Row(f, f.last ?: f.serving ?: 100.0) }
    fun toggle(f: Food) { if (has(f)) rows.removeAll { it.food.id == f.id } else add(f) }
    val recipe get() = from.copy(name = name.trim(), parts = rows.filter { it.grams > 0 }.map { Part(it.food.id, it.grams, it.food) }, portions = portions, cooked = number(cooked)?.takeIf { it > 0 })
    private val start = recipe
    val changed get() = recipe != start || from.id.isEmpty() && rows.isNotEmpty()
}

@Composable
fun RecipeScreen(p: Place.EditRecipe) {
    val k = p.cook
    var ask by remember { mutableStateOf<Question?>(null) }
    var all by remember { mutableStateOf(false) }
    val r = k.recipe; val f = r.food(Store::food)
    fun leave() { if (k.changed) ask = Question(tr("¿Salir sin guardar?"), tr("Se perderán los cambios."), tr("Salir sin guardar"), true) { Nav.back() } else Nav.back() }
    BackHandler { leave() }
    fun save() {
        if (r.name.isEmpty()) { Snack.show(tr("Ponle un nombre")); return }
        if (f == null) { Snack.show(tr("Añade algún ingrediente y su cantidad")); return }
        val x = r.copy(id = r.id.ifEmpty { Store.newId() }); Store.saveRecipe(x); Nav.back(); p.onDone(x); Snack.show(tr("Receta guardada"))
    }
    Page(if (k.from.id.isEmpty()) tr("Receta nueva") else tr("Editar receta"), ::leave, bottom = { Press(tr("Guardar"), Modifier.fillMaxWidth()) { save() } }) {
        Scroll(end = 20.dp) {
            item("name") { Field(k.name, tr("Nombre de la receta"), Modifier.fillMaxWidth(), 18.sp, true) { k.name = it }; Title(tr("Ingredientes")) }
            items(k.rows.size, { n -> k.rows[n].food.id.ifEmpty { "$n" } + n }) { n ->
                val x = k.rows[n]; val now = Store.food(x.food.id) ?: x.food
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) { T(now.name, 15.5.sp, lines = 2); Dim("${kcal(now.per.kcal * x.grams / 100)} kcal", lines = 1) }
                    Field(x.text, "0", Modifier.width(88.dp), 16.sp, true, number = true) { x.text = digits(it) }
                    T(" ${now.unit}", 14.sp, C.dim, modifier = Modifier.width(26.dp))
                    Tool(I.close, tr("Quitar {0}", now.name), size = 19.dp, tint = C.dim) { k.rows.remove(x) }
                }
            }
            item("more") {
                Gap(4.dp); Press(tr("Añadir ingredientes"), Modifier.fillMaxWidth(), if (k.rows.isEmpty()) Look.MAIN else Look.SOFT, I.add) { Nav.go(Place.PickFood(k)) }
                Gap(8.dp); Dim(tr("Pesa cada cosa como dice su etiqueta: el arroz, la pasta o la carne, en crudo."))
                Title(tr("Raciones"))
                Line(tr("¿Para cuántas da?"), end = { Stepper("${k.portions}", { k.portions = (k.portions - 1).coerceAtLeast(1) }, { k.portions = (k.portions + 1).coerceAtMost(50) }) })
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) { T(tr("Peso ya hecha"), 16.sp); Dim(tr("Opcional. Solo si te vas a servir por gramos: al cocinar cambia el agua, no las calorías.")) }
                    Field(k.cooked, short(round(r.raw, 1.0), 0), Modifier.width(88.dp), 16.sp, true, number = true) { k.cooked = digits(it) }; T(" g", 14.sp, C.dim, modifier = Modifier.width(26.dp))
                }
                if (f != null) {
                    Title(if (r.portions == 1) tr("La receta") else tr("Cada ración"))
                    Box2(onClick = { all = true }) {
                        val one = f.per * (f.serving!! / 100)
                        T("${kcal(one.kcal)} kcal", 24.sp, bold = true); Gap(8.dp)
                        Row { Fact("${short(round(one.protein, 1.0))} g", tr("Proteína"), Modifier.weight(1f)); Fact("${short(round(one.carbs, 1.0))} g", tr("Hidratos"), Modifier.weight(1f)); Fact("${short(round(one.fat, 1.0))} g", tr("Grasas"), Modifier.weight(1f)); Fact("${short(round(f.serving!!, 1.0))} g", tr("Peso"), Modifier.weight(1f)) }
                        if (r.portions > 1) { Gap(8.dp); Dim(tr("Entera: {0} kcal", kcal(r.total(Store::food).kcal))) }
                    }
                }
            }
        }
    }
    if (all && f != null) Sheet({ all = false }, if (r.portions == 1) tr("La receta") else tr("Cada ración")) { Detail(f.per * (f.serving!! / 100)); Gap(10.dp); Dim(tr("Si a un ingrediente le falta un dato en su etiqueta, aquí sale de menos.")) }
    ask?.let { Ask(it) { ask = null } }
}