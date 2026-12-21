package com.nutrigym.ui

import com.nutrigym.training.tr

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nutrigym.Files
import com.nutrigym.Store
import com.nutrigym.training.Exercise
import com.nutrigym.training.short

/** 1: one repetition in 3.25 s. The user chose 0.9 for every exercise; the setting multiplies it. */
const val FIGURE_SPEED = .9
val FIGURE_SPEEDS = listOf(1.0, 1.25, 1.5, 2.0)
/** The tests turn it off: their fake screen cannot draw video, and they see the still picture. */
var clipsOn = true
fun speedName(x: Double) = if (x == 1.0) "Normal" else "×${short(x, 2)}"

/**
 * Plays the clips of an exercise on one surface. The phone decodes them by hardware, so it spends little battery.
 * Going to another view keeps the moment of the repetition, and the last picture stays until the new one comes.
 */
private class Clip(private val c: Context) : TextureView.SurfaceTextureListener {
    val view = TextureView(c).apply { isOpaque = false; surfaceTextureListener = this@Clip }
    private var surface: Surface? = null
    private var player: MediaPlayer? = null
    private var ready = false
    private var path = ""
    private var speed = 1f
    private var going = true
    // Out of sight the player is let go, so the phone frees its video decoder; it comes back at the same moment.
    private var asleep = false
    private var kept = 0

    fun set(path: String, speed: Float, going: Boolean) {
        val other = path != this.path
        this.path = path; this.speed = speed; this.going = going
        if (asleep) return
        if (other || player == null) open() else if (ready) apply()
    }

    private fun apply() { val p = player ?: return; runCatching { if (going) { p.playbackParams = p.playbackParams.setSpeed(speed); p.start() } else if (p.isPlaying) p.pause() } }

    private fun open() {
        val s = surface ?: return
        val at = if (ready) runCatching { player?.currentPosition }.getOrNull() ?: 0 else kept
        kept = 0
        val p = player ?: MediaPlayer().also { player = it }
        ready = false
        runCatching {
            p.reset(); p.setSurface(s)
            c.assets.openFd(path).use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            p.isLooping = true
            p.setOnPreparedListener {
                ready = true
                runCatching { if (at > 0) p.seekTo(at.toLong(), MediaPlayer.SEEK_CLOSEST); p.playbackParams = p.playbackParams.setSpeed(speed); p.start() }
                // Started to show the picture; if it should be stopped and the phone does not say when the picture is there
                // (in the background, or some makes), it is stopped anyway a moment later.
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if (!going && player === p && ready) apply() }, 500)
            }
            // Stopped, it still has to show the picture of the new view.
            p.setOnInfoListener { _, what, _ -> if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && !going) apply(); false }
            p.setOnErrorListener { _, _, _ -> ready = false; true }
            p.prepareAsync()
        }
    }

    fun close() { ready = false; runCatching { player?.release() }; player = null }
    fun sleep() { if (asleep) return; kept = if (ready) runCatching { player?.currentPosition }.getOrNull() ?: 0 else 0; close(); asleep = true }
    fun wake() { asleep = false }

    override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { surface = Surface(t); if (path.isNotEmpty()) open() }
    override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { close(); surface?.release(); surface = null; return true }
    override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) {}
    override fun onSurfaceTextureUpdated(t: SurfaceTexture) {}
}

/** The exercise in movement, with the effort in red. It opens on the side where its muscle is best seen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Figure(e: Exercise, modifier: Modifier = Modifier) {
    val c = LocalContext.current
    val f = remember(e.id) { Files.figure(c, e.id) } ?: return
    var back by androidx.compose.runtime.saveable.rememberSaveable(e.id) { mutableStateOf(f.back) }
    var through by androidx.compose.runtime.saveable.rememberSaveable(e.id) { mutableStateOf(false) }
    var going by androidx.compose.runtime.saveable.rememberSaveable(e.id) { mutableStateOf(true) }
    var here by remember { mutableStateOf(true) }
    val speed = Store.settings.figureSpeed
    val side = if (back) "e" else "f"
    val path = "figures/${e.id}-${if (through && side in f.clear) "t" else ""}$side"
    val clip = remember(e.id) { Clip(c) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, clip) {
        val o = LifecycleEventObserver { _, x -> if (x == Lifecycle.Event.ON_START) { clip.wake(); here = true } else if (x == Lifecycle.Event.ON_STOP) { clip.sleep(); here = false } }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o); clip.close() }
    }
    LaunchedEffect(clip, path, speed, going, here) { clip.set("$path.mp4", (FIGURE_SPEED * speed).toFloat(), going && here) }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(Color(0xFF0E0E10)).tap(tr("Parar o seguir")) { going = !going }, Alignment.Center) {
            rememberPicture("$path.jpg@0") { Files.asset(it, "$path.jpg") }?.let { Image(it, tr("{0}, en movimiento", e.name), Modifier.fillMaxSize()) }
            if (clipsOn) AndroidView({ clip.view }, Modifier.fillMaxSize())
            if (!going) Icon(I.play, tr("Parado"), Modifier.size(44.dp), tint = C.text)
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) {
            Chip(if (back) tr("Ver de frente") else tr("Ver de espaldas"), false) { back = !back }
            if (side in f.clear) Chip(tr("Ver a través"), through) { through = !through }
            Chip(if (speed == FIGURE_SPEEDS[0]) tr("Velocidad") else speedName(speed), false, icon = I.timer) { Store.change { it.copy(figureSpeed = FIGURE_SPEEDS[(FIGURE_SPEEDS.indexOf(speed) + 1) % FIGURE_SPEEDS.size]) } }
        }
        if (f.peak.isNotEmpty()) T(f.peak, 14.sp, C.dim, modifier = Modifier.padding(top = 10.dp), align = TextAlign.Center)
    }
}