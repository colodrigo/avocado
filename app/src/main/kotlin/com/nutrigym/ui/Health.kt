package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Reminders
import com.nutrigym.Store
import com.nutrigym.training.*
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
/** The last value of each measure, and when. */
private fun latest(): Map<Measure, Pair<Long, Double>> { val out = HashMap<Measure, Pair<Long, Double>>(); for (b in Store.body) for ((m, v) in b.values) if (m !in out) out[m] = b.at to v; return out }

/** Body fat, energy and the rest of the estimates, from the scale and the tape. */
@Composable
fun HealthScreen() {
    val p = Store.settings.profile
    val m = remember(Store.body) { latest() }
    val year = LocalDate.now().year
    val s = remember(p, m) { Health.of(p, m.mapValues { it.value.second }, year) }
    var asking by remember { mutableStateOf(false) }
    var why by remember { mutableStateOf(false) }
    val missing = Health.missing(p, m.mapValues { it.value.second })
    Page(tr("Tu estado"), Nav::back, actions = { Tool(I.info, tr("De dónde salen")) { why = true } }) {
        Scroll(end = 40.dp) {
            item {
                val age = p?.born?.let { year - it }
                if (p?.sex == null || age == null || p.height == null) {
                    Box2(color = C.soft) { T(tr("Faltan tus datos"), 17.sp, bold = true); Gap(4.dp); Dim(tr("Sexo, edad y altura, para poder calcularlo. Se quedan en este móvil.")); Gap(12.dp); Press(tr("Ponerlos"), Modifier.fillMaxWidth(), small = true) { asking = true } }
                    Gap(12.dp)
                } else if (age < 18) { Box2 { T(tr("Solo para mayores de 18"), 17.sp, bold = true); Gap(4.dp); Dim(tr("Estas fórmulas están hechas con adultos. Con un cuerpo que aún crece no valen.")) }; return@item }
                else if (age > 100 || p.height!! !in 120.0..230.0) { Box2 { T(tr("Fuera de las tablas"), 17.sp, bold = true); Gap(4.dp); Dim(tr("Estas fórmulas valen de 18 a 100 años y de 1,20 a 2,30 m de altura. Revisa tus datos.")); Gap(12.dp); Press(tr("Cambiarlos"), Modifier.fillMaxWidth(), small = true) { asking = true } }; return@item }
                if (missing.isNotEmpty()) {
                    Box2(onClick = { Nav.go(Place.Measuring(missing)) }) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(I.ruler, null, Modifier.size(26.dp), tint = C.warm); Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { T(tr("Mídete para completarlo"), 16.sp, bold = true); Dim(tr("Falta: {0}", missing.joinToString { it.es.lowercase() })) }; Icon(I.next, null, Modifier.size(20.dp), tint = C.dim) } }
                    Gap(12.dp)
                }
                if (s == null) return@item
                val woman = p?.sex == Sex.WOMAN

                // Body fat
                Box2 {
                    T(tr("Grasa corporal"), 16.sp, bold = true)
                    if (s.fat.isEmpty()) { Gap(4.dp); Dim(if (p?.sex == Sex.OTHER) tr("Las fórmulas solo existen para hombre o mujer: sin ese dato no se puede estimar.") else tr("Con la cintura ya se puede estimar; con el cuello, mejor.")) }
                    else {
                        val f = s.fat[0].fat; val bands = Health.fatBands(woman); val b = Health.band(bands, f)
                        Row(verticalAlignment = Alignment.Bottom) { T("${short(f, 1)} %", 34.sp, bold = true, tab = true, modifier = Modifier.weight(1f)); T(b.name, 15.sp, if (b.good) C.done else C.dim, true, Modifier.padding(bottom = 5.dp)) }
                        Dim(tr("Lo normal es que falle 3 o 4 puntos: entre {0} y {1} %.", short((f - 4).coerceAtLeast(2.0), 0), short(f + 4, 0))); Gap(12.dp)
                        Scale(f, bands, if (woman) 8.0 else 2.0, if (woman) 42.0 else 36.0) { short(it, 0) }
                        Gap(10.dp); for (w in s.fat) Row(Modifier.padding(vertical = 4.dp)) { Column(Modifier.weight(1f)) { T(w.name, 14.5.sp); Dim(tr("Usa {0} y altura", w.uses)) }; T("${short(w.fat, 1)} %", 15.5.sp, bold = true, tab = true) }
                        if (s.fat.size > 1 && abs(s.fat[0].fat - s.fat[1].fat) > 6) Tip(tr("Las dos cuentas no coinciden: repite las medidas, por si acaso."))
                    }
                }
                Gap(12.dp)

                // Energy
                Box2 {
                    T(tr("Energía"), 16.sp, bold = true); Gap(8.dp)
                    Row { Fact("${grouped(s.resting.toDouble())} kcal", tr("En reposo (basal)"), Modifier.weight(1f)); Fact("${grouped(s.spent.toDouble())} kcal", tr("En total al día"), Modifier.weight(1f)) }
                    Gap(8.dp); Dim(tr("Basal: lo que gastas sin moverte. El total le suma tu día a día y tus entrenos. En 7 u 8 de cada 10 personas la cuenta del basal falla menos de un 10 %."))
                    Gap(10.dp); Press(if (Store.settings.diet == null) tr("Calcular qué comer") else tr("Ver tu gasto real"), Modifier.fillMaxWidth(), Look.SOFT, small = true) { Nav.go(if (Store.settings.diet == null) Place.Coach else Place.Stats(1)) }
                }
                Gap(12.dp)

                // Weight and waist
                s.waistHeight?.let { w ->
                    Box2 {
                        val b = Health.band(Health.WAIST, w)
                        T(tr("Cintura y altura"), 16.sp, bold = true)
                        Row(verticalAlignment = Alignment.Bottom) { T(short(w), 28.sp, bold = true, tab = true, modifier = Modifier.weight(1f)); T(b.name, 15.sp, if (b.good) C.done else C.warm, true, Modifier.padding(bottom = 4.dp)) }
                        Scale(w, Health.WAIST, .35, .7) { short(it, 1) }
                        Gap(8.dp); Dim(tr("Tu cintura debería medir menos de la mitad que tu altura: menos de {0} cm. Dice más de la salud que el peso, también si tienes mucho músculo.", short(s.height / 2, 0)))
                    }
                    Gap(12.dp)
                }
                Box2 {
                    val b = Health.band(Health.BMI, s.bmi)
                    T(tr("Índice de masa corporal"), 16.sp, bold = true)
                    Row(verticalAlignment = Alignment.Bottom) { T(short(s.bmi, 1), 28.sp, bold = true, tab = true, modifier = Modifier.weight(1f)); T(b.name, 15.sp, if (b.good) C.done else C.warm, true, Modifier.padding(bottom = 4.dp)) }
                    Scale(s.bmi, Health.BMI, 15.0, 36.0) { short(it, 1) }
                    Gap(8.dp); Dim(tr("Para tu altura, de {0} a {1}. No distingue músculo de grasa: si entrenas fuerza, fíate más de la cintura y de la grasa.", kilos(round(s.healthy.start, 1.0)), kilos(round(s.healthy.endInclusive, 1.0))))
                }
                if (s.lean != null && s.ffmi != null) {
                    Gap(12.dp)
                    Box2 {
                        T(tr("Músculo y pulso"), 16.sp, bold = true); Gap(8.dp)
                        Row { Fact(kilos(s.lean!!), tr("Sin grasa"), Modifier.weight(1f)); Fact(short(s.ffmi!!, 1), "FFMI", Modifier.weight(1f)); Fact("${s.pulse}", tr("Pulso máximo"), Modifier.weight(1f)) }
                        Gap(8.dp); Dim(tr("El FFMI es tu masa sin grasa según la altura: si sube con el tiempo, ganas músculo.") + if (p?.sex == Sex.MAN) tr(" En hombres que entrenan sin fármacos rara vez pasa de 25.") else "")
                    }
                }
                Gap(12.dp)
                val old = m.filterKeys { it in listOf(Measure.WEIGHT, Measure.WAIST, Measure.NECK, Measure.ABDOMEN, Measure.HIPS) }.filter { System.currentTimeMillis() - it.value.first > 60 * History.DAY }.keys
                if (old.isNotEmpty()) Tip(tr("Son medidas de hace más de dos meses: {0}.", old.joinToString { it.es.lowercase() }))
                Tip(tr("Son estimaciones para orientarte, no un diagnóstico. Lo que cuenta es cómo cambian con el tiempo."), C.dim)
                Gap(10.dp)
                Line(tr("Medirme ahora"), icon = I.ruler, onClick = { Nav.go(Place.Measuring((listOf(Measure.WEIGHT, Measure.WAIST, Measure.NECK) + if (woman) Measure.HIPS else Measure.ABDOMEN))) })
                Line(tr("Mis medidas y fotos"), icon = I.chart, onClick = { Nav.go(Place.Bodies) })
                Line(tr("Mis datos"), tr("Sexo, edad, altura y actividad"), icon = I.body, onClick = { asking = true })
            }
        }
    }
    if (asking) ProfileSheet { asking = false }
    if (why) Sheet({ why = false }, tr("De dónde salen")) {
        for ((a, b) in listOf(
            tr("Grasa con cinta") to tr("Ecuación de la Marina de EE. UU. (Hodgdon y Beckett, 1984). Error típico de 3 a 4 puntos frente al pesaje bajo el agua. Tiende a quedarse corta con mucha grasa y a pasarse con muy poca."),
            tr("Grasa con cintura y altura") to tr("RFM (Woolcott y Bergman, 2018), comparada con densitometría en miles de adultos. Acierta más que el índice de masa corporal."),
            tr("Franjas de grasa") to tr("Tabla del American Council on Exercise."),
            tr("Gasto basal") to tr("Mifflin-St Jeor (1990), la que más acierta en la revisión de Frankenfield (2005)."),
            tr("Cintura y altura") to tr("Guía NG246 del NICE británico: sano por debajo de 0,5; riesgo alto desde 0,6."),
            "FFMI" to tr("Kouri y otros (1995), con hombres que entrenaban fuerza."),
            tr("Pulso máximo") to tr("208 − 0,7 × edad (Tanaka, 2001). Puede variar unos 10 latidos."),
        )) { T(a, 15.5.sp, bold = true); Dim(b, Modifier.padding(top = 2.dp, bottom = 12.dp)) }
    }
}

/** A ruler with its bands and where one is. */
@Composable
private fun Scale(v: Double, bands: List<Health.Band>, lo: Double, hi: Double, text: (Double) -> String) = Column {
    fun x(a: Double) = ((a - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
    Canvas(Modifier.fillMaxWidth().height(22.dp)) {
        val h = 8.dp.toPx(); val y = (size.height - h) / 2; val gap = 1.5.dp.toPx()
        bands.forEachIndexed { n, b -> val a = x(b.from) * size.width; val z = x(bands.getOrNull(n + 1)?.from ?: hi) * size.width; if (z > a) drawRoundRect(if (b.good) C.done.copy(alpha = .55f) else C.line, Offset(a + gap, y), Size((z - a - 2 * gap).coerceAtLeast(1f), h), CornerRadius(3.dp.toPx())) }
        val at = (x(v) * size.width).coerceIn(5.dp.toPx(), size.width - 5.dp.toPx())
        drawRoundRect(C.card, Offset(at - 4.dp.toPx(), 0f), Size(8.dp.toPx(), size.height), CornerRadius(4.dp.toPx())); drawRoundRect(C.text, Offset(at - 2.dp.toPx(), 1.dp.toPx()), Size(4.dp.toPx(), size.height - 2.dp.toPx()), CornerRadius(2.dp.toPx()))
    }
    val m = rememberTextMeasurer(); val style = TextStyle(color = C.faint, fontSize = 11.5.sp, fontFeatureSettings = "tnum")
    Canvas(Modifier.fillMaxWidth().height(18.dp)) { for (b in bands.drop(1)) m.measure(text(b.from), style).let { t -> drawText(t, topLeft = Offset((x(b.from) * size.width - t.size.width / 2f).coerceIn(0f, size.width - t.size.width), 1.dp.toPx())) } }
}
/** What the formulas need to know of the user. */
@Composable
fun ProfileSheet(onClose: () -> Unit) = Sheet(onClose, tr("Mis datos")) {
    val p = Store.settings.profile ?: Profile(); val year = LocalDate.now().year
    var sex by remember { mutableStateOf(p.sex) }; var age by remember { mutableStateOf(p.born?.let { "${year - it}" }.orEmpty()) }; var height by remember { mutableStateOf(p.height?.let { short(it, 1) }.orEmpty()) }; var life by remember { mutableStateOf(p.life) }
    Pick(listOf(Sex.MAN to tr("Hombre"), Sex.WOMAN to tr("Mujer"), Sex.OTHER to tr("No decirlo")), sex) { sex = it }; Gap(10.dp)
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { T(tr("Edad"), 16.sp, modifier = Modifier.weight(1f)); Field(age, "0", Modifier.width(110.dp), number = true, color = C.high) { age = it.filter(Char::isDigit).take(3) }; T(tr("  años"), 15.sp, C.dim, modifier = Modifier.width(48.dp)) }
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { T(tr("Altura"), 16.sp, modifier = Modifier.weight(1f)); Field(height, "0", Modifier.width(110.dp), number = true, color = C.high) { height = digits(it, 5) }; T("  cm", 15.sp, C.dim, modifier = Modifier.width(48.dp)) }
    Gap(10.dp); T(tr("Fuera del gimnasio"), 15.sp, bold = true); Gap(6.dp)
    for (x in Life.entries) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { life = x }.padding(vertical = 9.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(x.es, 15.5.sp); Dim(x.text) }; if (life == x) Icon(I.check, tr("Elegido"), Modifier.size(22.dp), tint = C.accent) }
    Gap(14.dp)
    val a = age.toIntOrNull(); val h = number(height)?.let { if (it < 3) it * 100 else it }
    Press(tr("Guardar"), Modifier.fillMaxWidth(), enabled = sex != null && a in 12..100 && h != null && h in 120.0..230.0) { Store.change { it.copy(profile = (it.profile ?: Profile()).copy(sex = sex, born = year - a!!, height = h, life = life)) }; onClose() }
}

/** For Inicio. */
@Composable
fun HealthCard() = Box2(onClick = { Nav.go(Place.Health) }) {
    val p = Store.settings.profile
    val s = remember(p, Store.body) { Health.of(p, latest().mapValues { it.value.second }, LocalDate.now().year) }
    T(tr("Tu estado"), 16.sp, bold = true); Gap(6.dp)
    if (s == null) Dim(tr("Pon tus datos y tus medidas para ver tu grasa corporal, tu gasto basal y más."))
    else Row { Fact(s.fat.firstOrNull()?.let { "${short(it.fat, 1)} %" } ?: "–", tr("Grasa"), Modifier.weight(1f)); Fact(grouped(s.resting.toDouble()), tr("kcal basales"), Modifier.weight(1f)); Fact(short(s.bmi, 1), tr("IMC"), Modifier.weight(.8f)) }
}