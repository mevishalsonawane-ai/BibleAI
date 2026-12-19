package org.bibleai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Church groups are the app's only networked feature. Credentials live apart from backed-up reader data. */
const val CHURCH_PREFS = "church_account"

data class ChurchGroup(val id: Long, val name: String, val role: String, val status: String) {
    val active get() = status == "ACTIVE"
    val admin get() = active && role == "ADMIN"
    val canPublish get() = active && (role == "ADMIN" || role == "CONTRIBUTOR")
}
data class ChurchMember(val userId: Long, val name: String, val role: String, val status: String)
data class ChurchPost(val id: Long, val kind: String, val title: String, val body: String, val authorId: Long, val author: String, val createdAt: Long,
                      /** Members coming to an event or praying for a request; null when the server does not count them. */
                      val responses: Int? = null, val mine: Boolean = false)
data class ChurchInvite(val code: String, val expiresAt: Long)

/** Event posts carry their details as JSON in the post body. */
data class ChurchEvent(val startsAt: Long, val place: String, val details: String)

fun encodeEvent(e: ChurchEvent): String = JSONObject().put("when", e.startsAt).put("place", e.place).put("details", e.details).toString()
fun decodeEvent(body: String): ChurchEvent? = runCatching {
    JSONObject(body).let { ChurchEvent(it.getLong("when"), it.optString("place"), it.optString("details")) }
}.getOrNull()

fun encodePosts(posts: List<ChurchPost>): String = JSONArray().apply {
    posts.forEach { put(JSONObject().put("id", it.id).put("kind", it.kind).put("title", it.title).put("body", it.body)
        .put("authorId", it.authorId).put("author", it.author).put("createdAt", it.createdAt)
        .apply { it.responses?.let { n -> put("responses", n).put("mine", it.mine) } }) }
}.toString()

fun decodePosts(json: String?): List<ChurchPost> = if (json.isNullOrBlank()) emptyList() else JSONArray(json).let { a ->
    (0 until a.length()).map { a.getJSONObject(it) }.map {
        ChurchPost(it.getLong("id"), it.getString("kind"), it.getString("title"), it.getString("body"), it.getLong("authorId"), it.getString("author"), it.getLong("createdAt"),
            if (it.has("responses")) it.getInt("responses") else null, it.optBoolean("mine")) }
}

/** What Today shows from the church: the next upcoming event, else the newest announcement. */
fun churchHighlight(posts: List<ChurchPost>, now: Long): ChurchPost? =
    posts.filter { it.kind == "event" }.mapNotNull { p -> decodeEvent(p.body)?.let { p to it } }
        .filter { it.second.startsAt >= now - 3 * 3_600_000L }.minByOrNull { it.second.startsAt }?.first
        ?: posts.filter { it.kind == "announcement" }.maxByOrNull { it.createdAt }

/** A failure in the reader's language; [status] is the server's HTTP status when it answered (0 otherwise). */
class ChurchException(message: String, val status: Int = 0) : Exception(message)

/**
 * The cached news to drop when the reader leaves [group] or the server says they are no longer in it: only when it is
 * the group whose posts are cached, so Today, the Church tab count and background checks stop showing a church left behind.
 */
fun newsKeysToForget(cachedGroup: Long, group: Long): List<String> =
    if (cachedGroup == group && group >= 0) listOf("posts-cache", "posts-group", "posts-fetched", CHURCH_SEEN, CHURCH_NOTIFIED) else emptyList()

internal fun looksLikeJson(text: String) = text.trimStart().let { it.isEmpty() || it.startsWith("{") || it.startsWith("[") }

/** Accepts https anywhere; plain http only for a server on this phone's emulator host or the device itself. */
fun normalizeServerUrl(input: String): String? {
    val text = input.trim().trimEnd('/').let { if ("://" in it) it else "https://$it" }
    val uri = runCatching { URI(text) }.getOrNull() ?: return null
    val host = uri.host ?: return null
    return when (uri.scheme) {
        "https" -> text
        "http" -> text.takeIf { host == "10.0.2.2" || host == "localhost" || host == "127.0.0.1" }
        else -> null
    }
}

class ChurchClient(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(CHURCH_PREFS, 0)
    val server: String? get() = prefs.getString("server", null)
    val name: String? get() = prefs.getString("name", null)
    val userId: Long get() = prefs.getLong("user", -1)
    val signedIn get() = server != null && prefs.getString("token", null) != null

    private fun parseError(code: Int, body: String) = ChurchException(
        runCatching { serverMessage(JSONObject(body).getString("error")) }.getOrNull() ?: when (code) {
            401 -> t("This phone is no longer signed in to your church.")
            403 -> t("You don’t have permission to do that.")
            404 -> t("Not found on the church server.")
            else -> t("The church server returned an error ({0}).", code)
        }, code)

    private suspend fun call(method: String, path: String, body: JSONObject? = null, base: String? = server, token: String? = prefs.getString("token", null)): String =
        withContext(Dispatchers.IO) {
            val root = base ?: throw ChurchException(t("Connect to your church first."))
            val connection = (URL(root + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method; connectTimeout = 15_000; readTimeout = 20_000
                setRequestProperty("Accept", "application/json")
                if (token != null) setRequestProperty("Authorization", "Bearer $token")
                if (body != null) { doOutput = true; setRequestProperty("Content-Type", "application/json; charset=utf-8") }
            }
            try {
                if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = connection.responseCode
                val text = (if (code < 400) connection.inputStream else connection.errorStream)?.use { readCapped(it) }.orEmpty()
                if (code >= 400) throw parseError(code, text)
                // A wrong address or a Wi-Fi sign-in page answers with HTML, not our JSON.
                if (!looksLikeJson(text)) throw ChurchException(t("This address is not a Divine Harmony church server."))
                text
            } catch (e: IOException) {
                throw ChurchException(t("Could not reach the church server. Check the address and your internet connection."))
            } finally { connection.disconnect() }
        }

    suspend fun connect(serverInput: String, displayName: String) {
        val base = normalizeServerUrl(serverInput) ?: throw ChurchException(t("Enter the https:// address your church gave you."))
        val account = JSONObject(call("POST", "/v1/users", JSONObject().put("name", displayName.trim()), base = base, token = null))
        prefs.edit().putString("server", base).putString("token", account.getString("token"))
            .putLong("user", account.getLong("id")).putString("name", account.getString("name")).apply()
    }

    fun signOut() = prefs.edit().clear().apply()

    suspend fun groups(): List<ChurchGroup> = JSONArray(call("GET", "/v1/groups")).objects().map(::group)
    suspend fun createGroup(name: String, code: String = "") = group(JSONObject(call("POST", "/v1/groups",
        JSONObject().put("name", name.trim()).apply { if (code.isNotBlank()) put("code", code.trim()) })))
    suspend fun join(code: String) = group(JSONObject(call("POST", "/v1/join", JSONObject().put("code", code.trim()))))
    suspend fun invite(group: Long) = JSONObject(call("POST", "/v1/groups/$group/invites")).let { ChurchInvite(it.getString("code"), it.getLong("expiresAt")) }
    suspend fun members(group: Long) = JSONArray(call("GET", "/v1/groups/$group/members")).objects().map {
        ChurchMember(it.getLong("userId"), it.getString("name"), it.getString("role"), it.getString("status")) }
    suspend fun approve(group: Long, user: Long) { call("POST", "/v1/groups/$group/members/$user/approve") }
    suspend fun setRole(group: Long, user: Long, role: String) { call("PUT", "/v1/groups/$group/members/$user/role", JSONObject().put("role", role)) }
    suspend fun remove(group: Long, user: Long) { call("DELETE", "/v1/groups/$group/members/$user") }
    /** Leaves [group] and forgets its cached news. */
    suspend fun leave(group: Long) { remove(group, userId); forgetGroup(group) }
    fun forgetGroup(group: Long) {
        val keys = newsKeysToForget(cachedGroup, group)
        if (keys.isEmpty()) return
        val editor = prefs.edit()
        keys.forEach { editor.remove(it) }
        editor.apply()
    }
    suspend fun posts(group: Long): List<ChurchPost> {
        val text = try { call("GET", "/v1/groups/$group/posts") }
        // Removed by an admin (or the group deleted): stop showing and checking its news.
        catch (e: ChurchException) { if (e.status == 404) forgetGroup(group); throw e }
        val list = decodePosts(text)
        prefs.edit().putString("posts-cache", encodePosts(list)).putLong("posts-group", group)
            .putLong("posts-fetched", System.currentTimeMillis()).apply()
        return list
    }
    /** Last fetched posts, for showing church news offline. */
    fun cachedPosts(): List<ChurchPost> = runCatching { decodePosts(prefs.getString("posts-cache", null)) }.getOrDefault(emptyList())
    val cachedGroup: Long get() = prefs.getLong("posts-group", -1)
    /** Today refreshes church news at most this often, so switching tabs doesn't hit the network. */
    fun newsIsStale(now: Long) = now - prefs.getLong("posts-fetched", 0L) > 15 * 60_000L
    /** The last post the reader has seen on the church screen (-1 before the first look). */
    val seenPost: Long get() = prefs.getLong(CHURCH_SEEN, -1)
    /** Cached posts by others that the reader has not opened the church screen to see yet (for the dot on the Church tab). */
    fun unreadPosts(): List<ChurchPost> = if (!signedIn || cachedGroup < 0) emptyList() else newChurchPosts(cachedPosts(), seenPost, userId)
    /**
     * Fetches the cached group's posts and returns those to announce (see [postsToAnnounce]): every unread post, but only
     * when at least one arrived since the last notification. Posts stay unread until the church screen is opened.
     */
    suspend fun newPosts(): List<ChurchPost> {
        val group = cachedGroup
        if (!signedIn || group < 0) return emptyList()
        val list = posts(group)
        // The first check only notes where the reader is.
        if (seenPost < 0) { markSeen(list); return emptyList() }
        val announce = postsToAnnounce(list, seenPost, prefs.getLong(CHURCH_NOTIFIED, -1), userId)
        if (announce.isNotEmpty()) prefs.edit().putLong(CHURCH_NOTIFIED, announce.maxOf { it.id }).apply()
        return announce
    }
    /** Called when the reader sees the church's posts, so they are not announced again. */
    fun markSeen(posts: List<ChurchPost>) {
        val seen = seenPost
        val latest = latestPostId(posts, seen)
        if (latest != seen) prefs.edit().putLong(CHURCH_SEEN, latest).apply()
    }
    suspend fun publish(group: Long, kind: String, title: String, body: String) {
        call("POST", "/v1/groups/$group/posts", JSONObject().put("kind", kind).put("title", title).put("body", body))
    }
    /** Says "I'll come" / "I'm praying" ([on]) or takes it back; returns the post with the server's new count. */
    suspend fun respond(group: Long, post: Long, on: Boolean): ChurchPost =
        decodePosts("[" + call(if (on) "PUT" else "DELETE", "/v1/groups/$group/posts/$post/response") + "]").first()
    suspend fun deletePost(group: Long, post: Long) { call("DELETE", "/v1/groups/$group/posts/$post") }

    private fun group(o: JSONObject) = ChurchGroup(o.getLong("id"), o.getString("name"), o.getString("role"), o.getString("status"))
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
}
