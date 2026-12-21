package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Files
import com.nutrigym.Store
import com.nutrigym.training.Body
import com.nutrigym.training.Energy
import com.nutrigym.training.History
import com.nutrigym.training.Measure
import com.nutrigym.training.Units
import com.nutrigym.training.round
import com.nutrigym.training.short
import kotlin.math.cos
import kotlin.math.sin

// --- Where the tape goes

/** An ellipse around the body, in the pixels of the drawing (1024 x 1024). */
private class Tape(val x: Float, val y: Float, val w: Float, val h: Float, val tilt: Float = 0f)
private class Guide(val tape: Tape?, val steps: List<String>)

private fun guide(m: Measure): Guide = when (m) {
    Measure.WEIGHT -> Guide(null, listOf(tr("Por la mañana, después de ir al baño y antes de desayunar."), tr("Sin ropa o siempre con la misma."), tr("Fíjate en la media de la semana: de un día a otro puede variar uno o dos kilos por el agua.")))
    Measure.FAT -> Guide(null, listOf(tr("Si tienes una báscula que la mide, apunta lo que diga."), tr("Úsala siempre igual y mira la tendencia: el número exacto falla bastante.")))
    Measure.NECK -> Guide(Tape(287f, 196f, 78f, 16f), listOf(tr("Mira al frente, con los hombros sueltos."), tr("Pasa la cinta justo por debajo de la nuez."), tr("Que baje un poco hacia delante, sin apretar.")))
    Measure.SHOULDERS -> Guide(Tape(287f, 268f, 276f, 32f), listOf(tr("Brazos caídos a los lados."), tr("Rodea los hombros por su parte más ancha, por encima del pecho."), tr("Es más fácil con ayuda: la cinta tiene que ir recta también por detrás.")))
    Measure.CHEST -> Guide(Tape(287f, 316f, 196f, 24f), listOf(tr("Levanta los brazos, pasa la cinta y vuelve a bajarlos."), tr("A la altura de los pezones, recta por la espalda."), tr("Lee al final de soltar el aire con normalidad.")))
    Measure.WAIST -> Guide(Tape(287f, 396f, 168f, 20f), listOf(tr("Busca con los dedos la última costilla y el hueso de la cadera."), tr("La cinta va justo en medio de los dos, recta todo alrededor."), tr("Lee al final de soltar el aire, sin meter tripa.")))
    Measure.ABDOMEN -> Guide(Tape(287f, 428f, 168f, 20f), listOf(tr("La cinta pasa por encima del ombligo."), tr("Recta todo alrededor, también por detrás."), tr("Barriga suelta: lee al soltar el aire.")))
    Measure.HIPS -> Guide(Tape(740f, 530f, 206f, 26f), listOf(tr("De pie, con los pies juntos."), tr("Rodea los glúteos por donde más sobresalen: mírate de lado en un espejo."), tr("Con ropa interior o un pantalón fino.")))
    Measure.RIGHT_ARM -> Guide(Tape(165f, 325f, 62f, 14f, 17f), ARM)
    Measure.LEFT_ARM -> Guide(Tape(409f, 325f, 62f, 14f, -17f), ARM)
    Measure.RIGHT_FOREARM -> Guide(Tape(137f, 425f, 58f, 13f, 16f), FOREARM)
    Measure.LEFT_FOREARM -> Guide(Tape(437f, 425f, 58f, 13f, -16f), FOREARM)
    Measure.RIGHT_THIGH -> Guide(Tape(228f, 652f, 88f, 16f), THIGH)
    Measure.LEFT_THIGH -> Guide(Tape(346f, 652f, 88f, 16f), THIGH)
    Measure.RIGHT_CALF -> Guide(Tape(217f, 790f, 68f, 14f), CALF)
    Measure.LEFT_CALF -> Guide(Tape(355f, 790f, 68f, 14f), CALF)
}
private val ARM get() = listOf(tr("Brazo suelto y relajado, colgando."), tr("A medio camino entre la punta del hombro y el codo."), tr("Si prefieres medirlo apretando, hazlo siempre así: lo que cuenta es comparar."))
private val FOREARM get() = listOf(tr("Brazo suelto, con la palma hacia delante."), tr("Por la parte más gruesa, un poco por debajo del codo."))
private val THIGH get() = listOf(tr("De pie, con el peso repartido en las dos piernas."), tr("A medio camino entre la ingle y la rodilla."), tr("Cinta recta y músculo relajado."))
private val CALF get() = listOf(tr("De pie, con el peso repartido."), tr("Por la parte más gruesa: sube y baja la cinta hasta encontrarla."))

/** The background of the photo is nearly black: this makes it black, as the page. */
private val DEEP = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(1.06f, 0f, 0f, 0f, -15f, 0f, 1.06f, 0f, 0f, -15f, 0f, 0f, 1.06f, 0f, -15f, 0f, 0f, 0f, 1f, 0f)))

/** The part of the body where [m] is taken, with the tape around it. */
@Composable
fun TapeFigure(m: Measure, modifier: Modifier = Modifier) {
    val tape = guide(m).tape ?: return
    val b = rememberPicture("body/cuerpo.jpg@0") { Files.asset(it, "body/cuerpo.jpg") }
    Canvas(modifier.clipToBounds().background(C.bg).semantics { contentDescription = tr("Por dónde pasa la cinta para medir: {0}", m.es.lowercase()) }) {
        // Close enough to see the place, far enough to know which part of the body it is.
        val h = maxOf(tape.w * 1.9f, 300f); val w = h * size.width / size.height
        // The drawing has two figures, the front and the back: never out of the half of this one.
        val side = if (tape.x > 512) 512f else 0f
        val left = if (w >= 512) side + 256 - w / 2 else (tape.x - w / 2).coerceIn(side, side + 512 - w); val above = (tape.y - h / 2).coerceIn(0f, 1024 - h)
        val k = size.height / h
        b?.let { img ->
            val x0 = left.coerceAtLeast(if (tape.x > 512) 512f else 0f); val x1 = (left + w).coerceAtMost(if (tape.x > 512) 1024f else 512f)
            drawImage(img, IntOffset(x0.toInt(), above.toInt()), IntSize((x1 - x0).toInt(), h.toInt()), IntOffset(((x0 - left) * k).toInt(), 0), IntSize(((x1 - x0) * k).toInt(), size.height.toInt()), colorFilter = DEEP)
            // Neither the edge of the photo nor half a hand: it melts into the page.
            val from = (x0 - left) * k; val to = (x1 - left) * k; val soft = size.width * .07f
            drawRect(Brush.horizontalGradient(listOf(C.bg, Color.Transparent), from, from + soft), Offset(from - 1, 0f), Size(soft + 1, size.height))
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, C.bg), to - soft, to), Offset(to - soft, 0f), Size(soft + 1, size.height))
        }
        val o = Offset((tape.x - left) * k, (tape.y - above) * k); val a = tape.w / 2 * k; val v = tape.h / 2 * k
        val thick = 13.dp.toPx()
        rotate(tape.tilt, o) {
            // Only the half in front: the rest is hidden by the body.
            fun arc(c: Color, t: Float) = drawArc(c, 0f, 180f, false, Offset(o.x - a, o.y - v), Size(2 * a, 2 * v), style = Stroke(t, cap = StrokeCap.Butt))
            arc(Color(0xB0000000), thick + 4.dp.toPx()); arc(C.warm, thick)
            for (n in 1..23) { val r = Math.PI * n / 24; val p = Offset(o.x + a * cos(r).toFloat(), o.y + v * sin(r).toFloat()); drawLine(Color(0xFF3A2A06), Offset(p.x, p.y - thick / 2), Offset(p.x, p.y - thick / 2 + thick * if (n % 4 == 0) .62f else .34f), 1.5.dp.toPx()) }
        }
    }
}

/** The measures that are followed, or null if it is not time yet. */
fun dueMeasures(now: Long = System.currentTimeMillis()): List<Measure>? {
    val p = Store.settings.profile ?: return null
    if (p.track.isEmpty()) return null
    // Stepping on the scale is not having measured oneself.
    val tape = (p.track - Measure.WEIGHT).ifEmpty { p.track }
    val last = Store.body.firstOrNull { b -> tape.any { it in b.values } }?.at
    if (last != null && date(now).toEpochDay() - date(last).toEpochDay() < p.every) return null
    // What was written down today (the weight of the first steps, say) is not asked again.
    val today = Store.body.filter { date(it.at) == date(now) }.flatMap { it.values.keys }.toSet()
    return (p.track - today).ifEmpty { null }
}

/** What can be followed with a scale and a tape. */
val TRACKABLE = listOf(Measure.WEIGHT, Measure.WAIST, Measure.ABDOMEN, Measure.HIPS, Measure.CHEST, Measure.SHOULDERS, Measure.NECK, Measure.RIGHT_ARM, Measure.LEFT_ARM, Measure.RIGHT_FOREARM, Measure.LEFT_FOREARM, Measure.RIGHT_THIGH, Measure.LEFT_THIGH, Measure.RIGHT_CALF, Measure.LEFT_CALF)

fun number(s: String) = s.trim().replace(',', '.').toDoubleOrNull()
fun digits(s: String, most: Int = 6) = s.filter { it.isDigit() || it in ",." }.take(most)

/** One measure at a time, with the drawing of where the tape goes. */
@Composable
fun MeasuringScreen(list: List<Measure>) {
    var n by remember { mutableIntStateOf(0) }
    val typed = remember { mutableStateMapOf<Measure, String>() }
    val m = list[n.coerceIn(list.indices)]
    val g = guide(m)
    val before = Store.body.firstNotNullOfOrNull { b -> b.values[m]?.let { b.at to it } }
    fun shown(v: Double) = if (m == Measure.WEIGHT) kilos(round(v, .1)) else "${short(v, 1)} ${m.unit}"
    fun save() {
        val v = typed.mapNotNull { (k, t) -> number(t)?.takeIf { it > 0 }?.let { k to if (k == Measure.WEIGHT) Units.stored(it, pounds) else it } }.toMap()
        if (v.isEmpty()) { Nav.back(); return }
        // With the neck and the belly, the tape also gives an idea of the fat.
        val p = Store.settings.profile
        val fat = if (Measure.FAT in v || p?.height == null) null else v[Measure.NECK]?.let { neck -> (if (p.sex == com.nutrigym.training.Sex.WOMAN) v[Measure.WAIST] ?: v[Measure.ABDOMEN] else v[Measure.ABDOMEN] ?: v[Measure.WAIST])?.let { Energy.fat(p.sex, p.height!!, neck, it, v[Measure.HIPS]) } }
        Store.saveBody(Body(Store.newId(), System.currentTimeMillis(), if (fat != null) v + (Measure.FAT to fat) else v))
        Nav.back()
        Snack.show(if (fat != null) tr("Guardado. Grasa estimada con la cinta: {0} %, con 3 o 4 puntos de error", short(fat, 1)) else tr("Medidas guardadas"), good = true)
    }
    if (n > 0) androidx.activity.compose.BackHandler { n-- }
    Page(if (list.size == 1) m.es else tr("Medirse · {0} de {1}", n + 1, list.size), { if (n > 0) n-- else Nav.back() }, bottom = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (n < list.lastIndex && typed[m].isNullOrEmpty()) Press(tr("Saltar"), Modifier.weight(1f), Look.SOFT) { n++ }
            Press(if (n < list.lastIndex) tr("Siguiente") else tr("Guardar"), Modifier.weight(1f), enabled = n == list.lastIndex || !typed[m].isNullOrEmpty()) { if (n < list.lastIndex) n++ else save() }
        }
    }) {
        Scroll(end = 20.dp) {
            item(m.name) {
                if (g.tape != null) { TapeFigure(m, Modifier.fillMaxWidth().height(260.dp)); Gap(16.dp) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { T(m.es, 24.sp, bold = true); if (before != null) Dim("${shown(before.second)} ${ago(before.first)}") }
                    Field(typed[m].orEmpty(), "0", Modifier.width(116.dp), 22.sp, true, number = true) { typed[m] = digits(it) }
                    T("  ${if (m == Measure.WEIGHT) unit else m.unit}", 17.sp, C.dim, modifier = Modifier.width(40.dp))
                }
                Gap(16.dp)
                Steps(g.steps); Gap(12.dp)
                if (g.tape != null && n <= 1) { Gap(6.dp); Box2 { T(tr("Para que se pueda comparar"), 15.sp, bold = true); Gap(4.dp); Dim(tr("Mide siempre a la misma hora y en reposo, no después de entrenar. La cinta pegada a la piel, sin hundirla. Hazlo dos veces y, si no coinciden, quédate con la media.")) } }
            }
        }
    }
}

/** A choice of what to follow and how often. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TrackPicker(track: List<Measure>, every: Int, onEvery: (Int) -> Unit, onChange: (List<Measure>) -> Unit) = Column {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(tr("Lo básico"), track.toSet() == BASIC.toSet()) { onChange(BASIC) }
        Chip(tr("Completo"), track.toSet() == WHOLE.toSet()) { onChange(WHOLE) }
        Chip(tr("Nada"), track.isEmpty()) { onChange(emptyList()) }
    }
    Gap(12.dp)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (m in TRACKABLE) Chip(m.es, m in track) { onChange(TRACKABLE.filter { if (it == m) it !in track else it in track }) } }
    if (track.isNotEmpty()) { Gap(16.dp); T(tr("Cada cuánto"), 15.sp, bold = true); Gap(8.dp); Pick(listOf(7 to tr("1 semana"), 14 to tr("2 semanas"), 30 to tr("1 mes")), every, onPick = onEvery) }
}
val BASIC = listOf(Measure.WEIGHT, Measure.WAIST)
private val WHOLE = listOf(Measure.WEIGHT, Measure.WAIST, Measure.ABDOMEN, Measure.HIPS, Measure.CHEST, Measure.NECK, Measure.RIGHT_ARM, Measure.RIGHT_THIGH, Measure.RIGHT_CALF)

/** What the weight does, for the trend: the last four weeks. */
fun weights(now: Long = System.currentTimeMillis()) = Store.body.filter { it.at >= now - 28 * History.DAY }.mapNotNull { b -> b.values[Measure.WEIGHT]?.let { b.at to it } }

@Composable fun Spot(color: Color, size: Int = 8) = Box(Modifier.size(size.dp).clip(CircleShape).background(color))
@Composable fun Tip(text: String, color: Color = C.warm) = Row(Modifier.padding(top = 8.dp)) { Icon(I.info, null, Modifier.padding(top = 2.dp).size(17.dp), tint = color); T(text, 14.sp, C.dim, modifier = Modifier.padding(start = 10.dp)) }
