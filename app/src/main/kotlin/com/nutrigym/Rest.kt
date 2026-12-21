package com.nutrigym

import com.nutrigym.training.tr

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import android.widget.RemoteViews
import com.nutrigym.training.Workout
import com.nutrigym.ui.LockStep
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue

/**
 * The rest between sets. Nothing runs while it counts: one exact alarm wakes the phone at the end and the system itself
 * draws the numbers of the notification. No service, no wake lock.
 */
object Rest {
    private var channels = false
    /** Wall time of the end; 0: not resting. */
    var end by mutableLongStateOf(0L); private set
    var total by mutableLongStateOf(0L); private set
    private var label = ""
    /** The app is on screen: the end is felt and heard, but it does not need a notification on top. */
    var visible = false

    /** When the last rest ended: the set that comes is timed from here. */
    var over by mutableLongStateOf(0L); private set
    /** Since when the present set goes on. */
    fun since(w: Workout) = maxOf(w.clockFrom, w.touched, over)

    private const val ONGOING = 1
    private const val ALERT = 2

    fun start(c: Context, seconds: Int, next: String) {
        if (seconds <= 0) { skip(c); return }
        total = seconds * 1000L
        end = System.currentTimeMillis() + total
        label = next
        arm(c)
    }

    fun add(c: Context, seconds: Int) {
        if (end == 0L) return
        end += seconds * 1000L
        total = maxOf(total, end - System.currentTimeMillis())
        if (end <= System.currentTimeMillis()) skip(c) else arm(c)
    }

    /** Skips it, but it can be taken back: the button is close to the keys. */
    fun pass(c: Context) {
        val e = end; val t = total; val l = label
        skip(c)
        com.nutrigym.ui.Snack.show(tr("Descanso saltado"), tr("Deshacer")) { if (end == 0L && e > System.currentTimeMillis()) { end = e; total = t; label = l; arm(c) } }
    }

    fun skip(c: Context) {
        if (end != 0L) over = minOf(end, System.currentTimeMillis())
        end = 0
        prefs(c).edit().remove("end").putLong("over", over).apply()
        c.getSystemService(AlarmManager::class.java).cancel(intent(c, "end"))
        c.getSystemService(AlarmManager::class.java).cancel(intent(c, "soon"))
        show(c)
    }

    private fun prefs(c: Context) = c.getSharedPreferences("rest", Context.MODE_PRIVATE)

    /** After the process was killed: the alarm goes on by itself, the state comes from here. */
    fun recover(c: Context) {
        val p = prefs(c)
        val e = p.getLong("end", 0)
        if (over == 0L) over = p.getLong("over", 0)
        if (end == 0L && e > System.currentTimeMillis()) { end = e; total = p.getLong("total", 0); label = p.getString("label", "")!! }
    }

    private fun arm(c: Context) {
        prefs(c).edit().putLong("end", end).putLong("total", total).putString("label", label).apply()
        val alarm = c.getSystemService(AlarmManager::class.java)
        val at = SystemClock.elapsedRealtime() + end - System.currentTimeMillis()
        val pi = intent(c, "end")
        if (Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()) alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        else alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        // 10 s before: only in rests long enough for it to help.
        val soon = intent(c, "soon")
        if (Store.settings.warn && end - System.currentTimeMillis() > 15_000) { if (Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()) alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at - 10_000, soon) else alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at - 10_000, soon) }
        else alarm.cancel(soon)
        show(c)
    }

    private fun intent(c: Context, action: String) = PendingIntent.getBroadcast(c, action.hashCode(), Intent(c, RestReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** The quiet notification of the workout: how long it has been going, or the rest that is left. */
    fun show(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val w = Store.live
        if (w == null && Store.ready && end <= System.currentTimeMillis()) { nm.cancel(ONGOING); if (visible) nm.cancel(ALERT); return }
        if (!allowed(c)) return
        // Many phones hide the quiet channels on the lock screen: normal importance, but without sound. The old one could not be raised.
        // Once a run of the app is enough: this is called at every set.
        if (!channels) { channels = true; nm.deleteNotificationChannel(tr("entreno"))
        nm.createNotificationChannel(NotificationChannel("marcha", tr("Entreno en marcha"), NotificationManager.IMPORTANCE_DEFAULT).apply { setShowBadge(false); setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC }) }
        val resting = end > System.currentTimeMillis()
        val b = Notification.Builder(c, "marcha").setSmallIcon(R.drawable.ic_stat).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(true).setUsesChronometer(true)
            .setCategory(Notification.CATEGORY_WORKOUT).setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(open(c)).setColor(com.nutrigym.ui.tintArgb())
        if (w == null) {
            if (!resting) { nm.cancel(ONGOING); return }
            b.setWhen(end).setChronometerCountDown(true).setContentTitle(tr("Descanso")).setContentText(com.nutrigym.ui.Tr.t(label))
                .addAction(action(c, com.nutrigym.ui.Tr.t("−15 s"), "less")).addAction(action(c, com.nutrigym.ui.Tr.t("+15 s"), "more")).addAction(action(c, tr("Saltar"), "skip"))
        } else {
            val s = LockStep.of(w)
            b.setWhen(w.clockFrom).setUsesChronometer(w.pausedAt == 0L).setContentTitle(com.nutrigym.ui.Tr.t(if (resting) tr("Descanso") else w.title.ifEmpty { tr("Entreno") })).setContentText(com.nutrigym.ui.Tr.t(s?.let { "${it.exercise} · ${it.place}" } ?: tr("Todas las series hechas")))
                .setStyle(Notification.DecoratedCustomViewStyle()).setCustomContentView(panel(c, w, s, resting, false)).setCustomBigContentView(panel(c, w, s, resting, true))
        }
        nm.notify(ONGOING, b.build())
        if (resting || visible) nm.cancel(ALERT)
    }

    /** The menu inside the notification: the clock of the set or of the rest, and the buttons to go on without unlocking. */
    private fun panel(c: Context, w: Workout, s: LockStep?, resting: Boolean, big: Boolean) = RemoteViews(c.packageName, if (big) R.layout.lock_big else R.layout.lock_small).apply {
        setTextViewText(R.id.exercise, s?.exercise ?: tr("Todas las series hechas"))
        setTextViewText(R.id.place, s?.let { it.place + (if (it.target.isEmpty()) "" else " · ${it.target}") } ?: tr("Ábrelo para terminar"))
        // With every set done, the clock is the one of the whole workout.
        val paused = w.pausedAt > 0 && !resting
        val from = if (resting) end else if (s == null || paused) w.clockFrom else since(w)
        // Paused, the clock stays still at the time the workout had.
        val now = if (paused) w.pausedAt else System.currentTimeMillis()
        setChronometer(R.id.clock, SystemClock.elapsedRealtime() + from - now, null, !paused)
        setChronometerCountDown(R.id.clock, resting)
        setTextViewText(R.id.what, com.nutrigym.ui.Tr.t(if (resting) tr("descanso") else if (paused) tr("en pausa") else if (s == null) tr("de entreno") else tr("en esta serie")))
        fun on(id: Int, what: String) = setOnClickPendingIntent(id, intent(c, what))
        on(R.id.done, if (resting) "skip" else "done"); setTextViewText(R.id.done, com.nutrigym.ui.Tr.t(if (resting) tr("Saltar") else tr("Hecha")))
        setViewVisibility(R.id.done, if (s == null && !resting) View.GONE else View.VISIBLE)
        setContentDescription(R.id.done, tr("Serie hecha o saltar el descanso"))
        if (big) {
            setViewVisibility(R.id.less, if (resting) View.VISIBLE else View.GONE); setViewVisibility(R.id.more, if (resting) View.VISIBLE else View.GONE)
            on(R.id.less, "less"); on(R.id.more, "more")
            on(R.id.set_back, "set-"); on(R.id.set_next, "set+"); on(R.id.item_back, "item-"); on(R.id.item_next, "item+")
            // The words of the layout are in Spanish: here in the language of the app.
            for ((id, text, said) in listOf(Triple(R.id.item_back, tr("‹‹ Ejercicio"), tr("Ejercicio anterior")), Triple(R.id.set_back, tr("‹ Serie"), tr("Serie anterior")),
                Triple(R.id.set_next, tr("Serie ›"), tr("Serie siguiente")), Triple(R.id.item_next, tr("Ejercicio ››"), tr("Ejercicio siguiente")))) { setTextViewText(id, text); setContentDescription(id, said) }
            setContentDescription(R.id.less, tr("Quitar 15 segundos")); setContentDescription(R.id.more, tr("Añadir 15 segundos"))
        }
    }

    private fun action(c: Context, text: String, what: String) = Notification.Action.Builder(null, text, intent(c, what)).build()
    private fun open(c: Context) = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).putExtra(if (Store.live != null) "live" else "clock", true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** The screen saw the end and the alarm has not come: some phones delay it. */
    fun late(c: Context) { if (end == 0L || end > System.currentTimeMillis()) return; c.getSystemService(AlarmManager::class.java).cancel(intent(c, "end")); finished(c) }

    // While the music is lowered for the sound, the app must not be frozen: it would stay low.
    @Volatile var busyUntil = 0L
    fun hold() { val w = busyUntil - System.currentTimeMillis(); if (w in 1..5000) Thread.sleep(w) }

    fun finished(c: Context) {
        val text = label.ifEmpty { prefs(c).getString("label", "").orEmpty() }
        over = System.currentTimeMillis()
        end = 0
        prefs(c).edit().remove("end").putLong("over", over).apply()
        val s = Store.settings
        show(c)
        if (visible || !allowed(c)) { alert(c, s.sound, s.vibrate); return }
        // The sound of a channel cannot be changed once created, so there is one for each choice.
        val sound = s.sound && !s.asMusic
        if (s.sound && s.asMusic) alert(c, true, false)
        val id = "fin" + (if (sound) "s" else "") + (if (s.vibrate) "v" else "")
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(id, tr("Fin del descanso"), NotificationManager.IMPORTANCE_HIGH).apply {
            if (!sound) setSound(null, null)
            enableVibration(s.vibrate)
            if (s.vibrate) vibrationPattern = BUZZ
        })
        nm.notify(ALERT, Notification.Builder(c, id).setSmallIcon(R.drawable.ic_stat).setContentTitle(tr("Descanso terminado")).setContentText(com.nutrigym.ui.Tr.t(text)).setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(open(c)).setTimeoutAfter(120_000).setColor(com.nutrigym.ui.tintArgb()).build())
    }

    /** 10 s left: a short beep (or buzz), quieter than the end. Not if the rest was cut or moved meanwhile. */
    fun soon(c: Context) {
        val left = end - System.currentTimeMillis()
        if (end == 0L || left !in 5_000..12_000 || !Store.settings.warn) return
        val s = Store.settings
        if (s.vibrate) buzz(c, longArrayOf(0, 90))
        if (s.sound) runCatching {
            val g = android.media.ToneGenerator(if (s.asMusic) android.media.AudioManager.STREAM_MUSIC else android.media.AudioManager.STREAM_NOTIFICATION, 70)
            g.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 160)
            busyUntil = maxOf(busyUntil, System.currentTimeMillis() + 400)
            android.os.Handler(c.mainLooper).postDelayed({ g.release() }, 400)
        }
    }

    /** Only once for each rest, whoever notices first. */
    fun ring(c: Context) { if (end != 0L || prefs(c).contains("end")) finished(c) }

    /** Kept, or the memory cleaner may cut the sound. */
    private var tone: android.media.Ringtone? = null
    private val BUZZ = longArrayOf(0, 250, 120, 250, 120, 400)

    fun alert(c: Context, sound: Boolean, vibrate: Boolean) {
        if (vibrate) buzz(c, BUZZ)
        if (sound) runCatching {
            RingtoneManager.getRingtone(c.applicationContext, Settings.System.DEFAULT_NOTIFICATION_URI)?.apply {
                val a = AudioAttributes.Builder().setUsage(if (Store.settings.asMusic) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                audioAttributes = a
                if (Store.settings.asMusic) {
                    // The music goes down for a moment instead of stopping.
                    val am = c.getSystemService(android.media.AudioManager::class.java)
                    val f = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(a).build()
                    am.requestAudioFocus(f)
                    busyUntil = System.currentTimeMillis() + 2700; android.os.Handler(c.mainLooper).postDelayed({ am.abandonAudioFocusRequest(f) }, 2500)
                }
                tone = this
                play()
            }
        }
    }

    @Suppress("DEPRECATION")
    fun buzz(c: Context, pattern: LongArray) {
        val v = c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (v.hasVibrator()) v.vibrate(VibrationEffect.createWaveform(pattern, -1), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }
}

class RestReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        // If the system had closed the app, the data has to be read first; it does not take long.
        whenReady(c) { act(c, i.action) }
    }

    private fun act(c: Context, action: String?) {
        Rest.recover(c)
        when (action) {
            "end" -> Rest.ring(c)
            "soon" -> Rest.soon(c)
            "less" -> Rest.add(c, -15)
            "more" -> Rest.add(c, 15)
            "skip" -> Rest.skip(c)
            "done", "set-", "set+", "item-", "item+" -> { LockStep.act(c, action); Rest.show(c) }
        }
    }
}

/** Does [f] on the main thread once the data is read. */
fun BroadcastReceiver.whenReady(c: Context, f: () -> Unit) {
    val r: BroadcastReceiver.PendingResult? = goAsync()
    // What the tap changed is on disk before Android may stop the app.
    if (Store.opened) { f(); Thread { runCatching { Store.flush() }; Rest.hold(); r?.finish() }.start(); return }
    val main = android.os.Handler(c.mainLooper)
    Thread {
        var n = 0; while (!Store.opened && n++ < 400) Thread.sleep(20)
        val done = java.util.concurrent.CountDownLatch(1)
        main.post { try { if (Store.opened) f() } finally { done.countDown() } }
        done.await(5, java.util.concurrent.TimeUnit.SECONDS)
        runCatching { Store.flush() }
        Rest.hold(); r?.finish()
    }.start()
}