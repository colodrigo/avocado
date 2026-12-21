package com.nutrigym.ui

import com.nutrigym.training.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Files
import com.nutrigym.Languages
import com.nutrigym.Store
import com.nutrigym.label.Dictionary

/** Read and scored with real photos. The others only have their words. */
private val TESTED = setOf("es")

@Composable
fun LanguagesScreen() {
    val c = LocalContext.current
    val s = Store.settings
    val all = remember(s.labelsOff, s.ownLabels) { Languages.all(s) }
    var menu by remember { mutableStateOf<Languages.Language?>(null) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) runCatching {
            val name = c.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "propio.txt"
            // Never the whole of a huge file.
            val bytes = c.contentResolver.openInputStream(u)!!.use { i -> val b = ByteArray(Dictionary.MOST * 2); var n = 0; while (n < b.size) { val r = i.read(b, n, b.size - n); if (r < 0) break; n += r }; b.copyOf(n) }
            Languages.add(name, bytes.decodeToString())
        }.onSuccess { Snack.show(tr("Añadido: {0}", it.name)) }.onFailure { Snack.show((it as? IllegalArgumentException)?.message ?: tr("Ese archivo no se puede leer")) }
    }
    Page(tr("Idiomas de las etiquetas"), Nav::back) {
        Scroll(end = 40.dp) {
            item("top") {
                Dim(tr("Lo normal es dejarlos todos: muchos envases traen varios idiomas, y con uno solo se lee peor. Quita alguno solo si ves que confunde.")); Gap()
                Press(tr("Añadir desde un archivo"), Modifier.fillMaxWidth(), Look.SOFT, I.file) { open.launch(arrayOf("text/plain", "text/*", "application/octet-stream")) }
                Gap()
            }
            items(all.size, { all[it].dictionary.id }) { n ->
                val l = all[n]; val d = l.dictionary
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f)) { Toggle(d.name, l.on, if (l.own) tr("Añadido por ti") else if (d.id in TESTED) tr("Comprobado con fotos") else tr("En pruebas: revisa los números")) { on -> if (!on && all.count { it.on } == 1) Snack.show(tr("Deja al menos uno")) else Languages.turn(d.id, on) } }
                    Tool(I.more, tr("Opciones de {0}", d.name), tint = C.dim) { menu = l }
                }
            }
        }
    }
    menu?.let { l -> Menu(l.dictionary.name, listOfNotNull(
        Option(tr("Compartir sus palabras"), I.share, detail = tr("para corregirlas")) { Files.shareText(c, l.dictionary.text) },
        if (l.own) Option(tr("Quitar"), I.bin, true) { val id = l.dictionary.id; val text = l.dictionary.text; Languages.drop(id); Snack.show(tr("{0}: quitado", l.dictionary.name), tr("Deshacer")) { Languages.add("$id.txt", text) } } else null,
    )) { menu = null } }
}
