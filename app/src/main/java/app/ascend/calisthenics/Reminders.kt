package app.ascend.calisthenics

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.ascend.calisthenics.data.Engine
import app.ascend.calisthenics.data.GameState
import app.ascend.calisthenics.data.Repository
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object Reminders {
    const val ACTION = "app.ascend.calisthenics.REMIND"
    private const val CHANNEL = "daily_quest"

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 1,
        Intent(ctx, ReminderReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(ctx: Context, s: GameState) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx)
        am.cancel(pi)
        if (!s.onboarded || !s.remindersOn) return
        var t = LocalDate.now().atTime(s.reminderHour, s.reminderMinute)
        if (!t.isAfter(LocalDateTime.now())) t = t.plusDays(1)
        val millis = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, millis, AlarmManager.INTERVAL_DAY, pi)
    }

    fun notifyIfPending(ctx: Context, s: GameState) {
        if (!s.onboarded || !s.remindersOn) return
        val today = LocalDate.now()
        // Preview today's quest without saving; the app does the real catch-up on open.
        val rec = Engine.catchUp(s, today).state.days[today.toString()] ?: return
        if (rec.completed || rec.items.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Daily quest", NotificationManager.IMPORTANCE_DEFAULT))
        val done = rec.items.count { it.done }
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val penalty = rec.items.any { it.penalty && !it.done }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(if (penalty) "Penalty quest active" else "Daily quest: ${rec.focus}")
            .setContentText("$done / ${rec.items.size} done. Finish before midnight to keep your ${s.streak}-day streak.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(1, n)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val state = Repository(context).load()
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> Reminders.schedule(context, state)
            Reminders.ACTION -> Reminders.notifyIfPending(context, state)
        }
    }
}
