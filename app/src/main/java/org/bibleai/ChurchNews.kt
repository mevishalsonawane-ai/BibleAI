package org.bibleai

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
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/*
 * Church news notifications. Optional and off by default. When on, the phone asks the church's own
 * server for new posts every few hours (an inexact alarm, so Android batches it with other work and it
 * never wakes the phone by itself). Nothing is sent except the usual signed-in request for posts.
 * The setting and the last post seen live in the church account file, which is never backed up.
 */
const val CHURCH_LINK = "org.bibleai.CHURCH_NEWS"
const val CHURCH_NOTIFY = "notify-posts"
const val CHURCH_SEEN = "seen-post"
const val CHURCH_NOTIFIED = "notified-post"
const val CHURCH_CHECK_EVERY = 3 * 60 * 60_000L
private const val newsChannel = "church_news"
private const val newsRequest = 20

/** The kinds of post a member is told about. */
val notifiedKinds = setOf("announcement", "event", "prayer", "service")

/**
 * Posts to tell the reader about: newer than the last post they saw, not written by them, and of a kind people read.
 * With no post seen yet ([seen] < 0) nothing is new: the first check only notes where the reader is.
 */
fun newChurchPosts(posts: List<ChurchPost>, seen: Long, me: Long): List<ChurchPost> =
    if (seen < 0) emptyList() else posts.filter { it.id > seen && it.authorId != me && it.kind in notifiedKinds }.sortedBy { it.id }

/**
 * What a check should announce: all unread posts ([newChurchPosts]), so a new notification never hides older posts the
 * reader has not opened yet, but nothing at all unless one of them is newer than the last post announced ([notified]).
 */
fun postsToAnnounce(posts: List<ChurchPost>, seen: Long, notified: Long, me: Long): List<ChurchPost> {
    val unread = newChurchPosts(posts, seen, me)
    return if (unread.any { it.id > maxOf(seen, notified) }) unread else emptyList()
}

/** The badge on the Church tab: a count, capped so it stays a small dot. */
fun unreadBadge(count: Int): String = if (count > 9) "9+" else "$count"

/** Spoken with the Church tab by TalkBack. */
fun unreadDescription(count: Int): String = if (count == 1) t("1 new post from your church") else t("{0} new posts from your church", count)

/** Notifications can be shown: permission on Android 13+, and not blocked for the app in Android settings. */
fun notificationsAllowed(context: Context): Boolean =
    (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() != false

/** Removes the church news notification once the reader has seen the posts in the app. */
fun clearChurchNotification(context: Context) {
    runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(newsRequest) }
}

/** The newest post id among [posts], never going back below [seen]. */
fun latestPostId(posts: List<ChurchPost>, seen: Long): Long = maxOf(seen, posts.maxOfOrNull { it.id } ?: seen)

/** One line describing a post, e.g. "Prayer request from Asha". */
fun churchPostLine(post: ChurchPost): String = when (post.kind) {
    "service" -> t("Service order from {0}", post.author)
    "prayer" -> t("Prayer request from {0}", post.author)
    "event" -> t("Event from {0}", post.author)
    else -> t("Announcement from {0}", post.author)
}

/** The notification's title and lines for [fresh] posts (oldest first): one post is shown in full, several as a list. */
fun churchNewsText(fresh: List<ChurchPost>): Pair<String, List<String>> = when (fresh.size) {
    0 -> "" to emptyList()
    1 -> fresh[0].title to listOf(churchPostLine(fresh[0]))
    else -> t("{0} new posts from your church", fresh.size) to fresh.takeLast(5).reversed().map { it.title }
}

fun churchNewsWanted(context: Context): Boolean {
    val prefs = context.getSharedPreferences(CHURCH_PREFS, 0)
    return prefs.getBoolean(CHURCH_NOTIFY, false) && prefs.getString("token", null) != null && prefs.getLong("posts-group", -1) > 0
}

private fun checkIntent(context: Context, flags: Int) =
    PendingIntent.getBroadcast(context, newsRequest, Intent(context, ChurchNewsReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or flags)

/**
 * Starts or stops the periodic check to match the setting. With [restart] false an alarm that is already
 * set is left alone, so opening the app does not keep pushing the next check further away.
 */
fun scheduleChurchCheck(context: Context, restart: Boolean = true) {
    val alarms = context.getSystemService(AlarmManager::class.java) ?: return
    if (!churchNewsWanted(context)) {
        checkIntent(context, PendingIntent.FLAG_NO_CREATE)?.let { alarms.cancel(it); it.cancel() }
        return
    }
    if (!restart && checkIntent(context, PendingIntent.FLAG_NO_CREATE) != null) return
    alarms.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + CHURCH_CHECK_EVERY,
        CHURCH_CHECK_EVERY, checkIntent(context, PendingIntent.FLAG_UPDATE_CURRENT))
}

class ChurchNewsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Boot, app update: alarms were cleared, so set the check again.
        if (intent.action != null) { scheduleChurchCheck(context); return }
        if (!churchNewsWanted(context)) { scheduleChurchCheck(context); return }
        val pending = goAsync()
        executor.execute {
            try {
                // Nothing can be shown: don't use the network, and leave the posts unread for the church screen.
                if (!notificationsAllowed(context)) return@execute
                val prefs = context.getSharedPreferences(PREFS, 0)
                Ui.language = Ui.resolve(prefs)
                val fresh = runBlocking { ChurchClient(context).newPosts() }
                if (fresh.isEmpty()) return@execute
                val (title, lines) = churchNewsText(fresh)
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel(newsChannel, t("From your church"), NotificationManager.IMPORTANCE_DEFAULT))
                val open = PendingIntent.getActivity(context, newsRequest + 1,
                    Intent(context, MainActivity::class.java).setAction(CHURCH_LINK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val style = Notification.InboxStyle().also { s -> lines.forEach { s.addLine(it) } }
                manager.notify(newsRequest, Notification.Builder(context, newsChannel)
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle(title).setContentText(lines.first()).setStyle(style)
                    .setNumber(fresh.size).setAutoCancel(true).setContentIntent(open).build())
            } catch (e: Exception) {
                // Offline, signed out on the server, or the server is down: try again at the next check.
                android.util.Log.w("ChurchNews", "Church check failed", e)
            } finally { pending.finish() }
        }
    }
    companion object { private val executor = Executors.newSingleThreadExecutor() }
}

/** The switch on the church screen. Asks for notification permission on Android 13+. */
@Composable
fun ChurchNewsSwitch() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(CHURCH_PREFS, 0) }
    var on by remember { mutableStateOf(prefs.getBoolean(CHURCH_NOTIFY, false)) }
    var denied by remember { mutableStateOf(false) }
    var changed by remember { mutableIntStateOf(0) }
    fun set(value: Boolean) {
        on = value; prefs.edit().putBoolean(CHURCH_NOTIFY, value).apply(); changed++
    }
    // Setting or cancelling an alarm talks to the system; keep it off the main thread.
    LaunchedEffect(changed) { if (changed > 0) withContext(Dispatchers.IO) { scheduleChurchCheck(context) } }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted; set(granted)
    }
    SwitchRow(t("Tell me about new posts"), t("Checks your church’s server every few hours for announcements, events and prayer requests."), on) { value ->
        if (value && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else { denied = false; set(value) }
    }
    if (denied) Text(t("Allow notifications in Android settings to receive reminders."), style = MaterialTheme.typography.bodySmall)
}
