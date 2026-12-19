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
import android.graphics.drawable.Icon
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.Executors

private const val channel = "daily_scripture"
const val DAILY_LINK = "org.bibleai.DAILY_READING"

fun dailyReference(epochDay: Long): String =
    dailyVerses[Math.floorMod(epochDay, dailyVerses.size.toLong()).toInt()]

const val REMINDER_PLAN = "reminder-plan"

/** The line added to the daily notification, e.g. "Walk through Mark · Day 3: Mark 3". */
fun planReminderLine(planTitle: String, dayNumber: Int, reading: String) = t("{0} · Day {1}: {2}", planTitle, dayNumber, reading)

fun nextReminder(now: ZonedDateTime, minutes: Int): ZonedDateTime {
    val time = LocalTime.ofSecondOfDay(minutes.coerceIn(0, 1439) * 60L)
    val today = now.toLocalDate().atTime(time).atZone(now.zone)
    return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
}

/** Sets (or cancels) the next daily verse alarm to match the setting. Setting it again replaces the same alarm. */
fun scheduleReminder(context: Context) {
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
                Ui.language = Ui.resolve(prefs)
                val store = ScriptureStore(context)
                val edition = defaultEdition(store.editions, prefs.getString(CONTENT_LANGUAGE, null),
                    prefs.getString("edition", null)) ?: return@execute
                val ref = dailyReference(ZonedDateTime.now().toLocalDate().toEpochDay())
                val book = ref.substringBefore(" ")
                val chapter = ref.substringAfter(" ").substringBefore(":").toInt()
                val row = store.chapter(edition, book, chapter).find { overlaps(it.verse, ref.substringAfter(":")) } ?: return@execute
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel(channel, t("Daily verse"), NotificationManager.IMPORTANCE_DEFAULT))
                val open = Intent(context, MainActivity::class.java).setAction(DAILY_LINK)
                    .putExtra("reading", ref).putExtra("edition", edition.id)
                val content = PendingIntent.getActivity(context, 13, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                // Optionally add the next day of the reader's plan, with a button that opens it.
                val planId = prefs.getString(ACTIVE_PLAN, "peace")
                val plan = if (!prefs.getBoolean(REMINDER_PLAN, false)) null
                    else nextPlanReading(planId, prefs.getStringSet(planProgressKey(planId.orEmpty()), emptySet()).orEmpty())
                val planLine = plan?.let { (p, day) -> planReminderLine(t(p.title), day + 1, dayLabel(p.days[day], edition)) }
                val builder = Notification.Builder(context, channel)
                    .setSmallIcon(android.R.drawable.ic_menu_today)
                    .setContentTitle("${edition.books.getValue(book).first} $chapter:${row.verse}")
                    .setContentText(row.text).setStyle(Notification.BigTextStyle().bigText(listOfNotNull(row.text, planLine).joinToString("\n\n")))
                    .setAutoCancel(true).setContentIntent(content)
                if (plan != null) {
                    val reading = Intent(context, MainActivity::class.java).setAction(DAILY_LINK)
                        .putExtra("reading", plan.first.days[plan.second].first() + ":1").putExtra("edition", edition.id)
                    val action = PendingIntent.getActivity(context, 14, reading, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    builder.addAction(Notification.Action.Builder(Icon.createWithResource(context, android.R.drawable.ic_menu_agenda),
                        t("Read today’s plan"), action).build())
                }
                manager.notify(12, builder.build())
            } catch (e: Exception) {
                android.util.Log.w("DailyReading", t("Daily reading unavailable"), e)
            } finally { pending.finish() }
        }
    }
    companion object { private val executor = Executors.newSingleThreadExecutor() }
}

@Composable
fun ReminderSettings(dataVersion: Int = 0) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, 0) }
    // Keyed on dataVersion, so a restored copy's choices show at once (Settings stays open after a restore).
    var enabled by remember(dataVersion) { mutableStateOf(prefs.getBoolean("reminders", false)) }
    var minutes by remember(dataVersion) { mutableIntStateOf(prefs.getInt("reminder-time", 480)) }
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
    fun toggleDaily(on: Boolean) {
        if (on && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else { denied = false; enable(on) }
    }
    // Each row toggles as a whole, so TalkBack reads the label with the switch and the target is the full row.
    SwitchRow(t("Send me a verse each day, in my Bible language"), null, enabled, onChange = { toggleDaily(it) })
    if (denied) Text(t("Allow notifications in Android settings to receive reminders."))
    var withPlan by remember(dataVersion) { mutableStateOf(prefs.getBoolean(REMINDER_PLAN, false)) }
    SwitchRow(t("Include my reading plan"), t("Adds the next day of your reading plan, with a button to open it."), withPlan && enabled, enabled) {
        withPlan = it; prefs.edit().putBoolean(REMINDER_PLAN, it).apply()
    }
    OutlinedButton(onClick = {
        TimePickerDialog(context, { _, h, m ->
            minutes = h * 60 + m
            prefs.edit().putInt("reminder-time", minutes).apply()
            scheduleReminder(context)
        }, minutes / 60, minutes % 60, android.text.format.DateFormat.is24HourFormat(context)).show()
    }) { Text(String.format(Locale.getDefault(), t("At %02d:%02d"), minutes / 60, minutes % 60)) }
}

@Composable
internal fun SwitchRow(title: String, detail: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
        .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
