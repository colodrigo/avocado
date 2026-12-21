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
import android.net.Uri
import android.os.Build
import com.nutrigym.training.Supplement
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The reminders of the supplements. Only one alarm waits at a time, the nearest; when it sounds, the next one is set. A
 * dose is named by its day and minute: "2026-12-20@540".
 */
object Reminders {
    private const val ID = 3
    private fun prefs(c: Context) = c.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun intent(c: Context, action: String, dose: String) = PendingIntent.getBroadcast(c, 0, Intent(c, ReminderReceiver::class.java).setAction(action).setData(Uri.parse("dose:$dose")), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun set(c: Context, at: Long, pi: PendingIntent) {
        val a = c.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || a.canScheduleExactAlarms()) a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** Leaves waiting the nearest reminder. Call it after any change. */
    fun arm(c: Context, now: LocalDateTime = LocalDateTime.now()) {
        val p = prefs(c)
        p.getString("dose", null)?.let { c.getSystemService(AlarmManager::class.java).cancel(intent(c, "due", it)) }
        val next = Store.supplements.mapNotNull { it.next(now) }.minOrNull()
        if (next == null) { p.edit().remove("dose").apply(); return }
        val dose = "${next.toLocalDate()}@${next.hour * 60 + next.minute}"
        p.edit().putString("dose", dose).apply()
        set(c, millis(next), intent(c, "due", dose))
    }

    private fun split(dose: String) = dose.split('@').let { LocalDate.parse(it[0]) to it[1].toInt() }
    private fun of(dose: String): List<Supplement> = split(dose).let { (d, m) -> Store.supplements.filter { m in it.due(d) && !it.has(d, m) } }

    fun show(c: Context, dose: String) {
        val l = of(dose); val nm = c.getSystemService(NotificationManager::class.java)
        if (l.isEmpty()) { nm.cancel(dose, ID); return }
        if (!allowed(c)) return
        nm.createNotificationChannel(NotificationChannel("suplementos", tr("Recordatorios"), NotificationManager.IMPORTANCE_HIGH))
        fun name(s: Supplement) = s.name + if (s.amount.isEmpty()) "" else " · ${s.amount}"
        val b = Notification.Builder(c, "suplementos").setSmallIcon(com.nutrigym.ui.Reminder.res(l[0].icon)).setColor(com.nutrigym.ui.tintArgb()).setCategory(Notification.CATEGORY_REMINDER).setAutoCancel(true)
            .setContentTitle(com.nutrigym.ui.Tr.t(if (l.size == 1) l[0].name else tr("Tienes {0} recordatorios", l.size))).setContentText(com.nutrigym.ui.Tr.t(if (l.size == 1) l[0].amount.ifEmpty { tr("Recordatorios") } else l.joinToString { it.name }))
            .setContentIntent(PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java).putExtra("supplements", true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .addAction(Notification.Action.Builder(null, tr("Tomado"), intent(c, "took", dose)).build()).addAction(Notification.Action.Builder(null, tr("En 30 min"), intent(c, "later", dose)).build())
        if (l.size > 1) b.setStyle(Notification.InboxStyle().also { s -> l.forEach { s.addLine(name(it)) } })
        nm.notify(dose, ID, b.build())
    }

    fun act(c: Context, action: String?, dose: String?) {
        when (action) {
            // An alarm can come a moment early: the next one is looked for after this dose, never this one again.
            "due" -> { if (dose != null) show(c, dose); arm(c, maxOf(LocalDateTime.now(), dose?.let { split(it).let { (d, m) -> d.atTime(m / 60, m % 60) } } ?: LocalDateTime.MIN)) }
            "again" -> if (dose != null) show(c, dose)
            "took" -> if (dose != null) { val (d, m) = split(dose); for (s in of(dose)) Store.saveSupplement(s.mark(d, m, true)); show(c, dose); arm(c) }
            "later" -> if (dose != null) { c.getSystemService(NotificationManager::class.java).cancel(dose, ID); set(c, System.currentTimeMillis() + 30 * 60_000, intent(c, "again", dose)) }
            else -> arm(c)
        }
    }

    /** Ticked in the app: its notification is not needed any more. */
    fun ticked(c: Context, s: Supplement, d: LocalDate, minute: Int, done: Boolean) {
        Store.saveSupplement(s.mark(d, minute, done))
        if (done && of("$d@$minute").isEmpty()) c.getSystemService(NotificationManager::class.java).cancel("$d@$minute", ID)
        arm(c)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val action = i.action; val dose = i.data?.schemeSpecificPart; whenReady(c) { Reminders.act(c, action, dose) } }
}