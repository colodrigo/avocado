package com.nutrigym.ui

import com.nutrigym.training.tr

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Reminders
import com.nutrigym.Store
import com.nutrigym.training.*
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
private fun full(s: Supplement) = s.name + if (s.amount.isEmpty()) "" else " · ${s.amount}"

/** What is to be taken, when, and what has been taken. */
@Composable
fun SupplementsScreen() {
    val c = LocalContext.current
    val today = LocalDate.now()
    var editing by remember { mutableStateOf<Supplement?>(null) }
    var allowed by remember { mutableStateOf(Reminders.allowed(c)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    fun new() = Supplement(Store.newId(), "")
    Page(tr("Recordatorios"), Nav::back, bottom = { Press(tr("Añadir recordatorio"), Modifier.fillMaxWidth(), icon = I.add) { editing = new() } }) {
        Scroll(end = 20.dp) {
            item {
                if (Store.supplements.isEmpty()) { Nothing(I.pill("SCOOP"), tr("Sin recordatorios"), tr("Creatina, omega 3, colágeno… Pon el nombre, los días y las horas, y el móvil te avisa.")); return@item }
                if (!allowed) { Box2(Modifier.padding(bottom = 12.dp), Color(0xFF2E1A0C)) { T(tr("Los avisos están apagados"), 16.sp, bold = true); Gap(4.dp); Dim(tr("El móvil no deja a Avocado mandar notificaciones, así que no te puede avisar.")); Gap(10.dp)
                    Press(tr("Permitirlos"), small = true) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) } } }
                val now = Store.supplements.flatMap { s -> s.due(today).map { it to s } }
                if (now.isNotEmpty()) Doses(tr("Hoy"), today)
                Title(tr("Tus recordatorios"))
                for (s in Store.supplements) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { editing = s }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(s.icon, if (s.on) C.accent else C.faint)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        T(full(s), 16.sp, if (s.on) C.text else C.faint, lines = 2); Dim("${daysText(s.days, WEEK, if (Tr.on) " and " else " y ")} · ${s.times.sorted().joinToString { hourOf(it) }}")
                        val (yes, all) = remember(s, today) { s.kept(today) }; if (all > 0) Dim(tr("{0} de {1} tomas en los últimos 30 días", yes, all))
                    }
                    androidx.compose.material3.Switch(s.on, { Store.saveSupplement(s.copy(on = it)); Reminders.arm(c) }, colors = androidx.compose.material3.SwitchDefaults.colors(checkedThumbColor = C.onAccent, checkedTrackColor = C.accent, uncheckedThumbColor = C.dim, uncheckedTrackColor = C.high, uncheckedBorderColor = C.line))
                }
                Gap(8.dp); Dim(tr("La app solo te lo recuerda: qué tomar y cuánto lo decides tú o tu médico."))
            }
        }
    }
    editing?.let { s -> SupplementSheet(s, { editing = null }) { x ->
        val first = Store.supplements.isEmpty()
        Store.saveSupplement(x); Reminders.arm(c)
        // With the first one, its card goes to Inicio if the user had arranged it.
        if (first) Store.settings.home?.let { h -> if ("SUPPLEMENTS" !in h) Store.change { it.copy(home = h + "SUPPLEMENTS") } }
        if (!Reminders.allowed(c) && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    } }
}

@Composable
private fun Pill(icon: String, tint: Color = C.accent, size: Int = 46) = Box(Modifier.size(size.dp).clip(CircleShape).background(if (tint == C.faint) C.high else C.soft), Alignment.Center) { Icon(androidx.compose.ui.res.painterResource(Reminder.res(icon)), null, Modifier.size((size * .56f).dp), tint = tint) }

/** The doses of a day, to tick. */
@Composable
fun Doses(title: String, d: LocalDate, modifier: Modifier = Modifier) = Box2(modifier) {
    val c = LocalContext.current
    val l = Store.supplements.flatMap { s -> s.due(d).map { it to s } }.sortedBy { it.first }
    val done = l.count { (m, s) -> s.has(d, m) }
    Row { T(title, 16.sp, bold = true, modifier = Modifier.weight(1f)); Dim(tr("{0} de {1}", done, l.size)) }; Gap(4.dp)
    if (l.isEmpty()) Dim(tr("Hoy no toca nada."))
    for ((m, s) in l) { val on = s.has(d, m)
        Row(Modifier.fillMaxWidth().tap(if (on) tr("Desmarcar") else tr("Marcar como tomado")) { Reminders.ticked(c, s, d, m, !on) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(s.icon, if (on) C.faint else C.accent, 38); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { T(full(s), 15.5.sp, if (on) C.dim else C.text, lines = 2); Dim(hourOf(m)) }
            Box(Modifier.size(28.dp).clip(CircleShape).background(if (on) C.done else Color.Transparent).border(1.5.dp, if (on) C.done else C.faint, CircleShape), Alignment.Center) { if (on) Icon(I.check, tr("Tomado"), Modifier.size(17.dp), tint = Color.Black) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupplementSheet(first: Supplement, onClose: () -> Unit, onSave: (Supplement) -> Unit) {
    val c = LocalContext.current
    val isNew = Store.supplements.none { it.id == first.id }
    var name by remember { mutableStateOf(first.name) }; var amount by remember { mutableStateOf(first.amount) }; var icon by remember { mutableStateOf(first.icon) }; var days by remember { mutableStateOf(first.days) }
    val times = remember { mutableStateListOf<Int>().also { it += first.times.sorted() } }
    var hour by remember { mutableStateOf<Int?>(null) }
    Sheet(onClose, if (isNew) tr("Nuevo recordatorio") else tr("Cambiar recordatorio")) {
        Field(name, tr("Nombre: creatina, omega 3…"), Modifier.fillMaxWidth(), color = C.high) { name = it }; Gap(8.dp)
        Field(amount, tr("Cantidad (opcional): 5 g, 2 cápsulas…"), Modifier.fillMaxWidth(), color = C.high) { amount = it }
        Gap(16.dp); T(tr("Icono"), 15.sp, bold = true); Gap(8.dp)
        for (row in Reminder.ALL.chunked(5)) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) { for ((id, _) in row) Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(if (id == icon) C.soft else C.high).border(1.5.dp, if (id == icon) C.accent else Color.Transparent, RoundedCornerShape(14.dp)).clickable { icon = id }, Alignment.Center) { Icon(androidx.compose.ui.res.painterResource(Reminder.res(id)), Reminder.NAMES[id], Modifier.size(28.dp), tint = if (id == icon) C.accent else C.dim) } }
        Gap(8.dp); T(tr("Días"), 15.sp, bold = true); Gap(8.dp)
        Firm { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { for (d in 1..7) { val on = d in days; Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) C.accent else C.high).clickable(onClickLabel = DAYS[d - 1]) { days = if (on) days - d else days + d }, Alignment.Center) { T(WEEK[d - 1].toString(), 15.sp, if (on) C.onAccent else C.dim, true) } } } }
        Gap(6.dp); Dim(daysText(days, WEEK, if (Tr.on) " and " else " y "))
        Gap(14.dp); T(tr("Horas"), 15.sp, bold = true); Gap(8.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in times) Row(Modifier.clip(RoundedCornerShape(50)).background(C.high), verticalAlignment = Alignment.CenterVertically) {
                T(hourOf(t), 16.sp, bold = true, modifier = Modifier.clickable(onClickLabel = tr("Cambiar hora")) { hour = t }.padding(start = 16.dp, end = 6.dp, top = 11.dp, bottom = 11.dp), tab = true)
                if (times.size > 1) Box(Modifier.size(40.dp).clickable(onClickLabel = tr("Quitar hora")) { times.remove(t) }, Alignment.Center) { Icon(I.close, tr("Quitar {0}", hourOf(t)), Modifier.size(16.dp), tint = C.dim) } else Box(Modifier.width(10.dp))
            }
            Press(tr("Otra hora"), look = Look.PLAIN, icon = I.add, small = true) { hour = -1 }
        }
        Gap(18.dp)
        Press(tr("Guardar"), Modifier.fillMaxWidth(), enabled = name.isNotBlank() && days.isNotEmpty() && times.isNotEmpty()) { onSave(first.copy(name = name.trim(), amount = amount.trim(), icon = icon, days = days, times = times.distinct().sorted(), on = true)); onClose() }
        if (!isNew) { Gap(8.dp); Press(tr("Borrar"), Modifier.fillMaxWidth(), Look.DANGER) { Store.deleteSupplement(first.id); Reminders.arm(c); onClose(); Snack.show(tr("{0}: borrado", first.name), tr("Deshacer")) { Store.saveSupplement(first); Reminders.arm(c) } } }
    }
    hour?.let { old -> HourDialog(at(LocalDate.now(), LocalTime.of(if (old < 0) 9 else old / 60, if (old < 0) 0 else old % 60)), { hour = null }) { t -> val n = t.hour * 60 + t.minute; if (old >= 0) times.remove(old); if (n !in times) times += n; times.sort() } }
}
private val DAYS get() = listOf(tr("lunes"), tr("martes"), tr("miércoles"), tr("jueves"), tr("viernes"), tr("sábado"), tr("domingo"))