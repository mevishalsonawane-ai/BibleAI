package org.bibleai

import java.io.ByteArrayOutputStream
import java.io.InputStream

/*
 * "I'll come" to a church event and "I'm praying" for a church prayer request. The church server keeps who
 * responded; members see only the count and whether they are among them. A server older than this feature
 * sends no count (responses == null): prayers then fall back to the mark kept on this phone, and events offer nothing.
 */

/** Whether a post takes responses on this server. */
fun takesResponses(post: ChurchPost) = post.responses != null && (post.kind == "event" || post.kind == "prayer")

/** "You and 2 others are coming", "3 people are praying"…, or null when no one has responded yet. */
fun responseSummary(kind: String, count: Int, mine: Boolean): String? {
    val others = if (mine) count - 1 else count
    return when (kind) {
        "event" -> when {
            mine && others <= 0 -> t("You’re coming")
            mine && others == 1 -> t("You and 1 other are coming")
            mine -> t("You and {0} others are coming", others)
            others == 1 -> t("1 person is coming")
            others > 1 -> t("{0} people are coming", others)
            else -> null
        }
        "prayer" -> when {
            mine && others <= 0 -> t("You are praying for this")
            mine && others == 1 -> t("You and 1 other are praying")
            mine -> t("You and {0} others are praying", others)
            others == 1 -> t("1 person is praying")
            others > 1 -> t("{0} people are praying", others)
            else -> null
        }
        else -> null
    }
}

/** The button that says it, or takes it back. */
fun responseAction(kind: String, mine: Boolean): String = when {
    kind == "event" && !mine -> t("I’ll come")
    kind == "event" -> t("I can’t come after all")
    !mine -> t("I will pray")
    else -> t("Take my name off")
}

/** The post as it will look once the server has the response, shown at once while the request is on its way. */
fun withResponse(post: ChurchPost, on: Boolean): ChurchPost {
    val count = post.responses ?: return post
    if (post.mine == on) return post
    return post.copy(mine = on, responses = (count + if (on) 1 else -1).coerceAtLeast(0))
}

/** Replaces one post in a list (after a response), keeping the order. */
fun replacePost(posts: List<ChurchPost>, updated: ChurchPost): List<ChurchPost> = posts.map { if (it.id == updated.id) updated else it }

/**
 * Prayer requests this phone marked "I will pray" before the server counted responses. Once the server counts them,
 * these are sent to it once so the reader's earlier promise is counted, and the phone's own mark is dropped.
 */
fun prayersToCarryOver(posts: List<ChurchPost>, markedOnPhone: Set<String>): List<ChurchPost> =
    posts.filter { it.kind == "prayer" && it.responses != null && !it.mine && "${it.id}" in markedOnPhone }

/** A member's role in the reader's language. */
fun roleLabel(role: String): String = when (role) {
    "ADMIN" -> t("Admin")
    "CONTRIBUTOR" -> t("Can publish")
    else -> t("Member")
}

/** The most the app reads from the church server in one answer (50 posts of 20,000 characters fit with room to spare). */
const val MAX_CHURCH_RESPONSE = 4 * 1024 * 1024

/** Reads a server answer as UTF-8, refusing one larger than [max] bytes instead of filling the phone's memory. */
fun readCapped(input: InputStream, max: Int = MAX_CHURCH_RESPONSE): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        if (out.size() + n > max) throw ChurchException(t("This address is not a Divine Harmony church server."))
        out.write(buffer, 0, n)
    }
    return out.toString(Charsets.UTF_8.name())
}

/** The church server's own message (in English) in the reader's language when it is a known one. */
fun serverMessage(message: String): String = t(message)
