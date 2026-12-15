package org.bibleai

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.Executors

private const val channel = "daily_scripture"
const val DAILY_LINK = "org.bibleai.DAILY_READING"

fun dailyReference(epochDay: Long): String {
    val schedule = listOf("PSA 23:1", "PHP 4:13", "LUK 1:37", "PSA 23:4", "JHN 3:16", "MAT 5:9", "GEN 1:1")
    return schedule[Math.floorMod(epochDay, schedule.size.toLong()).toInt()]
}

fun nextReminder(now: ZonedDateTime, minutes: Int): ZonedDateTime {
    val time = LocalTime.ofSecondOfDay(minutes.coerceIn(0, 1439) * 60L)
    val today = now.toLocalDate().atTime(time).atZone(now.zone)
    return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
}

private fun scheduleReminder(context: Context) {
    val prefs = context.getSharedPreferences(PREFS, 0)
    val alarms = context.getSystemService(AlarmManager::class.java)
    val trigger = PendingIntent.getBroadcast(context, 12, Intent(context, DailyReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    if (prefs.getBoolean("reminders", false)) {
        val next = nextReminder(ZonedDateTime.now(), prefs.getInt("reminder-time", 480))
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), trigger)
    } else alarms.cancel(trigger)
}

class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        scheduleReminder(context)
        if (intent.action != null) return
        val prefs = context.getSharedPreferences(PREFS, 0)
        if (!prefs.getBoolean("reminders", false)) return
        val pending = goAsync()
        executor.execute {
            try {
                if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) return@execute
                val store = ScriptureStore(context)
                val edition = defaultEdition(store.editions, prefs.getString(CONTENT_LANGUAGE, null),
                    prefs.getString("edition", null)) ?: return@execute
                val ref = dailyReference(ZonedDateTime.now().toLocalDate().toEpochDay())
                val book = ref.substringBefore(" ")
                val chapter = ref.substringAfter(" ").substringBefore(":").toInt()
                val row = store.chapter(edition, book, chapter).find { it.verse == ref.substringAfter(":") } ?: return@execute
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel(channel, "Daily verse", NotificationManager.IMPORTANCE_DEFAULT))
                val open = Intent(context, MainActivity::class.java).setAction(DAILY_LINK)
                    .putExtra("reading", ref).putExtra("edition", edition.id)
                val content = PendingIntent.getActivity(context, 13, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val notification = Notification.Builder(context, channel)
                    .setSmallIcon(android.R.drawable.ic_menu_today)
                    .setContentTitle("${edition.books.getValue(book).first} $chapter:${row.verse}")
                    .setContentText(row.text).setStyle(Notification.BigTextStyle().bigText(row.text))
                    .setAutoCancel(true).setContentIntent(content).build()
                manager.notify(12, notification)
            } catch (e: Exception) {
                android.util.Log.w("DailyReading", "Daily reading unavailable", e)
            } finally { pending.finish() }
        }
    }
    companion object { private val executor = Executors.newSingleThreadExecutor() }
}

@Composable
fun ReminderSettings() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, 0) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("reminders", false)) }
    var minutes by remember { mutableIntStateOf(prefs.getInt("reminder-time", 480)) }
    var denied by remember { mutableStateOf(false) }
    fun enable(value: Boolean) {
        enabled = value
        prefs.edit().putBoolean("reminders", value).apply()
        scheduleReminder(context)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        enable(granted)
    }
    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
    Text("Send me a verse each day, in my Bible language", modifier = androidx.compose.ui.Modifier.weight(1f))
    Switch(checked = enabled, onCheckedChange = {
        if (it && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else { denied = false; enable(it) }
    })
    }
    if (denied) Text("Allow notifications in Android settings to receive reminders.")
    OutlinedButton(onClick = {
        TimePickerDialog(context, { _, h, m ->
            minutes = h * 60 + m
            prefs.edit().putInt("reminder-time", minutes).apply()
            scheduleReminder(context)
        }, minutes / 60, minutes % 60, android.text.format.DateFormat.is24HourFormat(context)).show()
    }) { Text(String.format(Locale.getDefault(), "At %02d:%02d", minutes / 60, minutes % 60)) }
}
