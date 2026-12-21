package com.nutrigym.ui

import com.nutrigym.training.tr

import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrigym.Rest
import com.nutrigym.Store
import com.nutrigym.training.Session
import com.nutrigym.training.SetType
import com.nutrigym.training.Workout

/** Where the workout is, as the lock screen tells it. */
class LockStep(val key: Int, val exercise: String, val place: String, val target: String, val done: Boolean, val ready: Boolean) {
    companion object {
        /** Null when everything is done. */
        fun of(w: Workout): LockStep? {
            val (i, j) = Session.cursor(w) ?: return null
            val item = w.items[i]; val s = item.sets[j]; val e = Store.exercise(item.exercise)
            val warm = s.type == SetType.WARMUP
            val same = item.sets.filter { (it.type == SetType.WARMUP) == warm }
            val full = if (s.done) s else Editor.live(w).planned(i, j)
            return LockStep(s.key, e.name, tr("{0} {1} de {2}", if (warm) tr("Calentamiento") else tr("Serie"), same.indexOf(s) + 1, same.size), full?.let { phrase(e.kind, it) }.orEmpty(), s.done, full != null)
        }

        /** The buttons, the same on the menu and on the notification. Nothing can be written from here: only what was planned. */
        fun act(c: Context, what: String?) {
            val w = Store.live ?: return
            fun go(to: Pair<Int, Int>?) { if (to != null) { Store.keepLive(w.copy(at = w.items[to.first].sets[to.second].key)); com.nutrigym.Rest.show(c) } }
            when (what) {
                "set-" -> go(Session.stepSet(w, -1)); "set+" -> go(Session.stepSet(w, 1)); "item-" -> go(Session.stepItem(w, -1)); "item+" -> go(Session.stepItem(w, 1))
                "done" -> of(w)?.let { s ->
                    if (s.done) go(Session.stepSet(w, 1))
                    else if (s.ready) { Editor.live(w).tick(c, s.key); Snack.now = null }
                }
            }
        }
    }
}

/**
 * With the app open in the middle of a workout, its window stays over the lock screen, but then it only shows this menu. No
 * permission is needed. Locked: nothing of the app can be reached from here.
 */
object Lock {
    var on by mutableStateOf(false)
    private var shown = false
    // What [shown] says is of one window: a new one, after Android closed the old, starts again.
    private var owner: java.lang.ref.WeakReference<Activity>? = null

    private fun wanted() = Store.ready && Store.live != null && Store.settings.lockMenu && Nav.pile.lastOrNull().let { it == null || it == Place.Live }
    private fun locked(a: Activity) = a.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** Called at every change of the workout or the screen, and when coming back. */
    @Suppress("DEPRECATION")
    fun refresh(a: Activity) {
        if (owner?.get() !== a) { owner = java.lang.ref.WeakReference(a); shown = false; on = false }
        val want = wanted()
        // Over the lock screen it stays as it is: what is there is the menu.
        if (want != shown && !(shown && on)) {
            shown = want
            if (Build.VERSION.SDK_INT >= 27) a.setShowWhenLocked(want) else if (want) a.window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED) else a.window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        on = shown && locked(a)
    }

    fun watch(a: Activity) = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_SCREEN_OFF) on = shown else { on = false; refresh(a) } }
    }.also { a.registerReceiver(it, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_USER_PRESENT) }) }

    fun unlock(a: Activity) {
        a.getSystemService(KeyguardManager::class.java).requestDismissKeyguard(a, object : KeyguardManager.KeyguardDismissCallback() { override fun onDismissSucceeded() { on = false; refresh(a) } })
    }
}

/** The menu of the lock screen: the clocks, the set that comes and how to go through them. */
@Composable
fun LockScreen(w: Workout, onUnlock: () -> Unit) {
    val c = LocalContext.current
    val s = remember(w, Store.settings) { LockStep.of(w) }
    val resting = Rest.end > 0
    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Dim(w.title.ifEmpty { tr("Entreno") }, lines = 1, size = 15.sp)
        Running(w, 30.sp, bold = true)
        Dim(tr("de entrenamiento"))
        Gap(26.dp)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(C.card).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (resting) {
                T(tr("Descanso"), 15.sp, C.accent, true); Left(64.sp, C.accent); Gap(8.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Press("−15 s", look = Look.SOFT) { Rest.add(c, -15) }; Press(tr("Saltar"), look = Look.SOFT) { Rest.skip(c) }; Press("+15 s", look = Look.SOFT) { Rest.add(c, 15) } }
                Gap(18.dp); Dim(tr("Después"))
            } else if (w.pausedAt > 0) { T(tr("Entreno en pausa"), 15.sp, C.warm, true); Gap(4.dp); T(tr("Marca una serie para seguir"), 15.sp, C.dim) } else if (s != null) { T(if (s.done) tr("Serie ya hecha") else tr("En esta serie"), 15.sp, C.dim, true); if (!s.done) Elapsed(Rest.since(w), 64.sp, bold = true); Gap(10.dp) }
            if (s == null) { T(tr("Todas las series hechas"), 22.sp, bold = true, align = TextAlign.Center); Gap(4.dp); Dim(tr("Desbloquea para terminar el entreno."), size = 15.sp) }
            else {
                T(s.exercise, 22.sp, bold = true, lines = 2, align = TextAlign.Center); Gap(2.dp); T(s.place, 16.sp, C.dim); if (s.target.isNotEmpty()) { Gap(4.dp); T(s.target, 22.sp, C.accent, true) }
                Gap(18.dp)
                if (!s.ready) Dim(tr("Falta el peso o las repeticiones. Desbloquea para escribirlo."), size = 14.5.sp)
                else Press(if (s.done) tr("Ir a la siguiente") else tr("Serie hecha"), Modifier.fillMaxWidth(), icon = if (s.done) I.next else I.check) { LockStep.act(c, "done"); Rest.show(c) }
            }
        }
        if (s != null) {
            Gap(12.dp)
            for ((name, less, more) in listOf(Triple(tr("Serie"), "set-", "set+"), Triple(tr("Ejercicio"), "item-", "item+"))) Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
                Jump(I.back, tr("{0} anterior", name), Modifier.weight(1f), false) { LockStep.act(c, less) }
                Jump(I.next, tr("{0} siguiente", name), Modifier.weight(1f), true) { LockStep.act(c, more) }
            }
        }
        Gap(14.dp)
        Press(tr("Desbloquear"), Modifier.fillMaxWidth(), Look.PLAIN, onClick = onUnlock)
    }
}

@Composable
private fun Jump(icon: ImageVector, text: String, modifier: Modifier, after: Boolean, onClick: () -> Unit) = Row(
    modifier.clip(RoundedCornerShape(16.dp)).background(C.high).clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 60.dp).padding(horizontal = 12.dp), Arrangement.Center, Alignment.CenterVertically,
) {
    if (!after) { Icon(icon, null, Modifier.size(20.dp), tint = C.dim); Spacer(Modifier.size(6.dp)) }
    T(text, 14.5.sp, bold = true, lines = 2, align = TextAlign.Center, modifier = Modifier.weight(1f, false))
    if (after) { Spacer(Modifier.size(6.dp)); Icon(icon, null, Modifier.size(20.dp), tint = C.dim) }
}