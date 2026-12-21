package com.nutrigym.ui

import com.nutrigym.training.tr

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.nutrigym.Files
import com.nutrigym.Store
import com.nutrigym.training.Best
import com.nutrigym.training.Record
import com.nutrigym.training.Summary
import com.nutrigym.training.Workout
import com.nutrigym.training.compare
import com.nutrigym.training.span
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

// --- The summary that opens when a workout ends

/** One record per exercise, the one worth showing: the heaviest lift, then the estimated max, then the rest. */
fun Summary.top(): List<Record> = records.sortedBy { listOf(Best.WEIGHT, Best.ONE_RM, Best.REPS, Best.TIME, Best.DISTANCE, Best.VOLUME).indexOf(it.best) }.distinctBy { it.exercise }

/** "+450 kg than last time", against the last time of the same routine. */
private fun lastTime(w: Workout, s: Summary): String? {
    val h = Store.history
    val r = w.routine?.takeIf { !w.deload } ?: return null
    val before = h.workouts.firstOrNull { it.routine == r && !it.deload && it.start < w.start }?.let { h.summary(it.id) } ?: return null
    if (s.volume <= 0 || before.volume <= 0) return null
    val d = s.volume - before.volume
    return when {
        abs(d) < 1 -> tr("El mismo volumen que la última vez")
        d > 0 -> tr("+{0} que la última vez", tons(d))
        else -> tr("{0} menos que la última vez", tons(abs(d)))
    }
}

@Composable
fun SummaryScreen(id: String) {
    val h = Store.history
    val w = h.workouts.firstOrNull { it.id == id }
    val s = h.summary(id)
    if (w == null || s == null) { if (id in Store.saving) Box(Modifier.fillMaxSize().background(C.bg)) else Page(tr("Entreno"), Nav::back) { Centre(tr("Este entreno ya no está.")) }; return }
    Page("", { Nav.home() }, bottom = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Press(tr("Ver detalle"), Modifier.weight(1f), Look.SOFT, I.note) { Nav.go(Place.Done(id)) }; Press(tr("Compartir"), Modifier.weight(1f), Look.SOFT, I.share) { Nav.go(Place.Share(id)) } }
        Gap(8.dp)
        Press(tr("Siguiente"), Modifier.fillMaxWidth()) { Nav.home() }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Dim(tr("Entreno número {0} · {1}", h.number(id), dayYear(w.start)))
            Gap(2.dp)
            T(w.title, 28.sp, bold = true, lines = 2)
            Gap(16.dp)
            Box2 { Facts(w, s); lastTime(w, s)?.let { Gap(10.dp); T(it, 14.5.sp, if (it.startsWith("+")) C.done else C.dim, bold = it.startsWith("+")) } }
            if (s.records.isNotEmpty()) {
                Gap(22.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(I.trophy, null, Modifier.size(22.dp), tint = C.warm)
                    T("  " + if (s.records.size == 1) tr("1 récord batido") else tr("{0} récords batidos", s.records.size), 20.sp, C.warm, true)
                }
                Gap(10.dp)
                Box2 {
                    for ((n, r) in s.top().withIndex()) {
                        if (n > 0) Gap(12.dp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { T(Store.exercise(r.exercise).name, 15.5.sp, lines = 2); val more = s.records.count { it.exercise == r.exercise } - 1
                                Dim(listOfNotNull(r.best.es, if (r.was > 0) tr("antes {0}", recordText(r.best, r.was)) else null, if (more > 0) (if (more == 1) tr("+1 marca más") else tr("+{0} marcas", more)) else null).joinToString(" · "), lines = 1) }
                            T(recordText(r.best, r.value), 18.sp, bold = true, tab = true)
                        }
                    }
                }
            }
            compare(s.volume)?.let { Gap(22.dp); Box2 { Dim(tr("Has movido en total")); T(tons(s.volume), 30.sp, C.accent, true, tab = true); T(it, 16.sp) } }
            Gap(22.dp)
            Title(tr("Ejercicios"))
            Box2 {
                for ((n, i) in w.items.withIndex()) {
                    val e = Store.exercise(i.exercise)
                    val done = i.sets.filter { it.done }
                    val best = com.nutrigym.training.bestSet(e.kind, done)
                    if (n > 0) Gap(10.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { T(e.name, 15.sp, lines = 1); Dim(if (done.size == 1) tr("1 serie") else tr("{0} series", done.size), lines = 1) }
                        if (best != null) T(phrase(e.kind, best), 14.5.sp, C.dim, tab = true)
                    }
                }
            }
            Gap(16.dp)
        }
    }
}


// --- Frames to share a workout, with a photo or without

private enum class Frame(private val es0: String, val photo: Boolean) { SUMMARY("Resumen", true), RECORD("Un récord", true), RECORDS("Récords", true), VOLUME("Volumen", true), SCREEN("Pantalla", false), MUSCLES("Músculos", false); val es get() = tr(es0) }

/** Reads a photo no larger than [most] pixels a side, the right way up. */
private fun readPhoto(c: Context, uri: Uri, most: Int = 1600): Bitmap? = runCatching {
    val r = c.contentResolver
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
    var sample = 1
    while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= most) sample *= 2
    val big = r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    // Halving is not always enough: a 3000 px photo would stay whole (36 MB in memory).
    val k = most.toFloat() / maxOf(big.width, big.height)
    val b = if (k >= 1f) big else Bitmap.createScaledBitmap(big, (big.width * k).toInt().coerceAtLeast(1), (big.height * k).toInt().coerceAtLeast(1), true).also { if (it !== big) big.recycle() }
    val turn = r.openInputStream(uri)?.use { when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90; 3 -> 180; 8 -> 270; else -> 0 } } ?: 0
    if (turn == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
}.getOrNull()

@Composable
fun ShareScreen(id: String) {
    val h = Store.history
    val w = h.workouts.firstOrNull { it.id == id }
    val s = h.summary(id)
    if (w == null || s == null) { if (id in Store.saving) Box(Modifier.fillMaxSize().background(C.bg)) else Page(tr("Entreno"), Nav::back) { Centre(tr("Este entreno ya no está.")) }; return }
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    var pick by remember { mutableIntStateOf(0) }
    val records = remember(s) { s.top() }
    val frames = remember(s) { Frame.entries.filter { (it != Frame.RECORD || records.isNotEmpty()) && (it != Frame.RECORDS || records.size > 1) && (it != Frame.VOLUME || s.volume > 0) } }
    val pager = rememberPagerState { frames.size }
    val layers = frames.map { rememberGraphicsLayer() }
    val week = remember(h) { h.daysInWeek(date(w.start)) }
    val streak = remember(h) { h.streak(java.time.LocalDate.now(), Store.settings.weeklyGoal) }

    fun use(uri: Uri) = scope.launch { photo = withContext(Dispatchers.IO) { readPhoto(c, uri) }?.asImageBitmap() ?: photo.also { Snack.show(tr("No se ha podido abrir la foto")) } }
    val shotFile = remember { File(File(c.cacheDir, "photos").apply { mkdirs() }, "foto.jpg") }
    val shot = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> if (r.resultCode == Activity.RESULT_OK && shotFile.length() > 0) use(Uri.fromFile(shotFile)) }
    var front by remember { mutableStateOf(true) }
    fun camera(selfie: Boolean) {
        val uri = FileProvider.getUriForFile(c, "com.nutrigym.files", shotFile.apply { delete() })
        val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Not every camera app listens, but most open with the front camera when asked like this.
        if (selfie) i.putExtra("android.intent.extras.CAMERA_FACING", 1).putExtra("android.intent.extras.LENS_FACING_FRONT", 1).putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
        runCatching { shot.launch(i) }.onFailure { Snack.show(tr("No hay ninguna app de cámara")) }
    }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) camera(front) else Snack.show(tr("Sin permiso de cámara: elige una foto de la galería")) }
    fun ask(selfie: Boolean) { front = selfie; if (ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) camera(selfie) else allow.launch(Manifest.permission.CAMERA) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) use(u) }

    val frame = frames[pager.currentPage]
    Page(tr("Compartir"), Nav::back, actions = { Tool(I.note, tr("Compartir como texto")) { Files.shareText(c, told(w, s)) } }, bottom = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Press("Selfie", Modifier.weight(1f), Look.SOFT, I.photo, small = true) { ask(true) }
            Press(tr("Cámara"), Modifier.weight(1f), Look.SOFT, I.photo, small = true) { ask(false) }
            Press(tr("Galería"), Modifier.weight(1f), Look.SOFT, small = true) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        }
        Gap(8.dp)
        Press(tr("Compartir"), Modifier.fillMaxWidth(), icon = I.share) {
            if (frame.photo && photo == null) { Snack.show(tr("Haz una foto o elige una para este marco")); return@Press }
            scope.launch { runCatching { val b = layers[pager.currentPage].toImageBitmap().asAndroidBitmap(); withContext(Dispatchers.IO) { Files.shareImage(c, b) } }.onFailure { Snack.show(tr("No se ha podido preparar la imagen")) } }
        }
    }) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 28.dp), pageSpacing = 12.dp) { n ->
                val layer = layers[n]
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    // As tall as a phone screen, so it fills a story. The picture is kept at 1080 wide whatever the size on screen.
                    Box(Modifier.fillMaxHeight().aspectRatio(9f / 16f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(22.dp)).border(1.dp, C.line, RoundedCornerShape(22.dp)).drawWithContent {
                        val k = 1080f / size.width
                        layer.record(IntSize(1080, (size.height * k).roundToInt())) { scale(k, k, Offset.Zero) { this@drawWithContent.drawContent() } }
                        scale(1 / k, 1 / k, Offset.Zero) { drawLayer(layer) }
                    }) {
                        val f = frames[n]
                        if (f.photo) PhotoFrame(photo, w) { Caption(f, w, s, records.getOrNull(pick)) }
                        else Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(C.soft, Color(0xFF131315)))).padding(22.dp)) {
                            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                                if (f == Frame.SCREEN) Column { Card(0, w, s, week, streak); if (s.records.isNotEmpty()) { Gap(12.dp); Row(verticalAlignment = Alignment.CenterVertically) { Icon(I.trophy, null, Modifier.size(18.dp), tint = C.warm); T("  " + if (s.records.size == 1) tr("1 récord batido") else tr("{0} récords batidos", s.records.size), 16.sp, C.warm, true) } } }
                                else Column { val m = remember(w) { Store.history.muscles(listOf(w)) }; T(tr("Lo que he trabajado"), 22.sp, bold = true); Gap(10.dp); BodyMap(m, Modifier.width(250.dp).align(Alignment.CenterHorizontally)); Gap(8.dp); MuscleList(m, 3, share = true) }
                            }
                            Brand(w)
                        }
                    }
                }
            }
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { for (n in frames.indices) Box(Modifier.size(7.dp).clip(CircleShape).background(if (n == pager.currentPage) C.accent else C.line)) }
            Gap(6.dp)
            T(frame.es + if (frame.photo) "" else tr(" · sin foto"), 14.sp, C.dim)
            if (frame == Frame.RECORD && records.size > 1) {
                Gap(8.dp)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((n, r) in records.withIndex()) Chip(Store.exercise(r.exercise).name, n == pick) { pick = n }
                }
            }
            Gap(8.dp)
        }
    }
}

@Composable
private fun Brand(w: Workout) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(I.gym, null, Modifier.size(16.dp), tint = C.accent); T("  Avocado", 13.sp, Color.White.copy(alpha = .8f), bold = true)
    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)); T(dayYear(w.start), 12.5.sp, Color.White.copy(alpha = .7f))
}

/** The photo filling the whole picture, as a story wants it, darkened above and below so that the words read on any picture. */
@Composable
private fun PhotoFrame(photo: ImageBitmap?, w: Workout, caption: @Composable () -> Unit) =
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0C))) {
        if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.35f))
        else Column(Modifier.fillMaxSize().background(C.card), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(I.photo, null, Modifier.size(40.dp), tint = C.dim); Gap(8.dp)
            T(tr("Tu foto aquí"), 15.sp, C.dim, align = TextAlign.Center); Gap(120.dp)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .5f), .12f to Color.Transparent, .55f to Color.Transparent, 1f to Color.Black.copy(alpha = .92f))))
        Box(Modifier.fillMaxWidth().padding(16.dp)) { Brand(w) }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 26.dp)) { caption() }
    }

@Composable
private fun Caption(f: Frame, w: Workout, s: Summary, record: Record?) = Column {
    val white = Color.White
    when (f) {
        Frame.RECORD -> if (record != null) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(I.trophy, null, Modifier.size(18.dp), tint = C.warm); T(tr("  Nuevo récord · {0}", record.best.es), 13.5.sp, C.warm, true) }
            T(Store.exercise(record.exercise).name, 19.sp, white, true, lines = 2)
            Row(verticalAlignment = Alignment.Bottom) {
                T(recordText(record.best, record.value), 40.sp, white, true, tab = true)
                if (record.was > 0) T(tr("   antes {0}", recordText(record.best, record.was)), 13.5.sp, white.copy(alpha = .7f), modifier = Modifier.padding(bottom = 8.dp))
            }
        } else Facts3(w, s)
        Frame.RECORDS -> {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(I.trophy, null, Modifier.size(20.dp), tint = C.warm); T(tr("  {0} récords batidos", s.records.size), 20.sp, C.warm, true) }
            Gap(6.dp)
            val all = s.top()
            for (r in all.take(4)) Row(Modifier.padding(vertical = 2.dp)) { T(Store.exercise(r.exercise).name, 14.sp, white, modifier = Modifier.weight(1f), lines = 1); T(recordText(r.best, r.value), 14.sp, white, true, tab = true) }
            if (all.size > 4) T(tr("y {0} ejercicios más", all.size - 4), 12.5.sp, white.copy(alpha = .7f))
        }
        Frame.VOLUME -> {
            T(tr("Hoy he movido"), 14.sp, white.copy(alpha = .8f))
            T(tons(s.volume), 40.sp, C.accent, true, tab = true)
            compare(s.volume)?.let { T(it, 15.sp, white, true) }
        }
        else -> {
            T(w.title, 22.sp, white, true, lines = 2); Gap(8.dp)
            Facts3(w, s)
            if (s.records.isNotEmpty()) { Gap(8.dp); Row(verticalAlignment = Alignment.CenterVertically) { Icon(I.trophy, null, Modifier.size(16.dp), tint = C.warm); T("  " + if (s.records.size == 1) tr("1 récord batido") else tr("{0} récords batidos", s.records.size), 14.sp, C.warm, true) } }
        }
    }
}

/** Time, volume and sets in white, for a photo. */
@Composable
private fun Facts3(w: Workout, s: Summary) = Row {
    @Composable fun one(v: String, n: String) = Column(Modifier.weight(1f)) { T(v, 18.sp, Color.White, true, lines = 1, tab = true); T(n, 12.sp, Color.White.copy(alpha = .7f), lines = 1) }
    one(span(w.seconds), tr("Duración"))
    if (s.volume > 0) one(tons(s.volume), tr("Volumen")) else one("${s.reps}", tr("Repeticiones"))
    one("${s.sets}", tr("Series"))
}
