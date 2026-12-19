package org.divineharmony.server

import java.security.MessageDigest
import java.security.SecureRandom
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.util.Base64

/**
 * SQLite storage. A single connection, guarded by this object's monitor, is ample for a
 * congregation-sized server and keeps ":memory:" databases usable in tests.
 */
class Store(url: String, private val clock: () -> Long = System::currentTimeMillis) : AutoCloseable {
    private val db: Connection = DriverManager.getConnection(if (url.startsWith("jdbc:")) url else "jdbc:sqlite:$url")
    private val random = SecureRandom()

    init {
        db.createStatement().use { s ->
            s.execute("PRAGMA foreign_keys=ON")
            s.execute("CREATE TABLE IF NOT EXISTS users(id INTEGER PRIMARY KEY, name TEXT NOT NULL, token_hash TEXT NOT NULL UNIQUE, created INTEGER NOT NULL)")
            s.execute("CREATE TABLE IF NOT EXISTS groups(id INTEGER PRIMARY KEY, name TEXT NOT NULL, created_by INTEGER NOT NULL REFERENCES users(id), created INTEGER NOT NULL)")
            s.execute("CREATE TABLE IF NOT EXISTS memberships(group_id INTEGER NOT NULL REFERENCES groups(id) ON DELETE CASCADE, user_id INTEGER NOT NULL REFERENCES users(id), role TEXT NOT NULL, status TEXT NOT NULL, created INTEGER NOT NULL, PRIMARY KEY(group_id, user_id))")
            s.execute("CREATE TABLE IF NOT EXISTS invites(code TEXT PRIMARY KEY, group_id INTEGER NOT NULL REFERENCES groups(id) ON DELETE CASCADE, created_by INTEGER NOT NULL, expires INTEGER NOT NULL, uses_left INTEGER NOT NULL)")
            s.execute("CREATE TABLE IF NOT EXISTS posts(id INTEGER PRIMARY KEY, group_id INTEGER NOT NULL REFERENCES groups(id) ON DELETE CASCADE, author INTEGER NOT NULL REFERENCES users(id), kind TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, created INTEGER NOT NULL)")
            s.execute("CREATE TABLE IF NOT EXISTS responses(post_id INTEGER NOT NULL REFERENCES posts(id) ON DELETE CASCADE, user_id INTEGER NOT NULL REFERENCES users(id), created INTEGER NOT NULL, PRIMARY KEY(post_id, user_id))")
        }
    }

    override fun close() = synchronized(this) { db.close() }

    private fun <T> query(sql: String, vararg args: Any?, row: (ResultSet) -> T): List<T> = db.prepareStatement(sql).use { st ->
        args.forEachIndexed { i, a -> st.setObject(i + 1, a) }
        st.executeQuery().use { rs -> buildList { while (rs.next()) add(row(rs)) } }
    }
    private fun update(sql: String, vararg args: Any?): Long = db.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS).use { st ->
        args.forEachIndexed { i, a -> st.setObject(i + 1, a) }
        st.executeUpdate()
        st.generatedKeys.use { if (it.next()) it.getLong(1) else 0L }
    }

    private fun hash(token: String) = MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }

    @Synchronized fun register(name: String): Account {
        val bytes = ByteArray(32).also(random::nextBytes)
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        val id = update("INSERT INTO users(name, token_hash, created) VALUES (?,?,?)", name, hash(token), clock())
        return Account(id, name, token)
    }

    @Synchronized fun account(token: String): Account? =
        query("SELECT id, name FROM users WHERE token_hash=?", hash(token)) { Account(it.getLong(1), it.getString(2)) }.firstOrNull()

    @Synchronized fun rename(userId: Long, name: String) { update("UPDATE users SET name=? WHERE id=?", name, userId) }

    @Synchronized fun createGroup(owner: Long, name: String): GroupSummary {
        val id = update("INSERT INTO groups(name, created_by, created) VALUES (?,?,?)", name, owner, clock())
        update("INSERT INTO memberships VALUES (?,?,?,?,?)", id, owner, Role.ADMIN.name, Status.ACTIVE.name, clock())
        return GroupSummary(id, name, Role.ADMIN, Status.ACTIVE)
    }

    @Synchronized fun groupsOf(userId: Long): List<GroupSummary> = query(
        "SELECT g.id, g.name, m.role, m.status FROM groups g JOIN memberships m ON m.group_id=g.id WHERE m.user_id=? ORDER BY g.name", userId
    ) { GroupSummary(it.getLong(1), it.getString(2), Role.valueOf(it.getString(3)), Status.valueOf(it.getString(4))) }

    @Synchronized fun membership(groupId: Long, userId: Long): Pair<Role, Status>? = query(
        "SELECT role, status FROM memberships WHERE group_id=? AND user_id=?", groupId, userId
    ) { Role.valueOf(it.getString(1)) to Status.valueOf(it.getString(2)) }.firstOrNull()

    @Synchronized fun members(groupId: Long, includePending: Boolean): List<Member> = query(
        "SELECT u.id, u.name, m.role, m.status FROM memberships m JOIN users u ON u.id=m.user_id WHERE m.group_id=? " +
            (if (includePending) "" else "AND m.status='ACTIVE' ") + "ORDER BY m.status DESC, u.name", groupId
    ) { Member(it.getLong(1), it.getString(2), Role.valueOf(it.getString(3)), Status.valueOf(it.getString(4))) }

    @Synchronized fun activeAdmins(groupId: Long): Int =
        query("SELECT COUNT(*) FROM memberships WHERE group_id=? AND role='ADMIN' AND status='ACTIVE'", groupId) { it.getInt(1) }.first()

    private val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    @Synchronized fun createInvite(groupId: Long, by: Long, days: Int = 14, uses: Int = 50): Invite {
        val code = (1..8).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
        val expires = clock() + days * 86_400_000L
        update("INSERT INTO invites VALUES (?,?,?,?,?)", code, groupId, by, expires, uses)
        return Invite(code, expires, uses)
    }

    /** Uses an invite. New members wait as PENDING until an admin approves them. */
    @Synchronized fun join(code: String, userId: Long): GroupSummary {
        val normalized = code.uppercase().filter { it in alphabet }
        val (groupId, expires, uses) = query("SELECT group_id, expires, uses_left FROM invites WHERE code=?", normalized) {
            Triple(it.getLong(1), it.getLong(2), it.getInt(3)) }.firstOrNull() ?: throw ApiException(404, "This invite code does not exist.")
        val name = query("SELECT name FROM groups WHERE id=?", groupId) { it.getString(1) }.first()
        membership(groupId, userId)?.let { (role, status) -> return GroupSummary(groupId, name, role, status) }
        if (expires < clock() || uses <= 0) throw ApiException(410, "This invite code has expired. Ask an admin for a new one.")
        update("UPDATE invites SET uses_left=uses_left-1 WHERE code=?", normalized)
        update("INSERT INTO memberships VALUES (?,?,?,?,?)", groupId, userId, Role.MEMBER.name, Status.PENDING.name, clock())
        return GroupSummary(groupId, name, Role.MEMBER, Status.PENDING)
    }

    @Synchronized fun setMembership(groupId: Long, userId: Long, role: Role?, status: Status?) {
        if (role != null) update("UPDATE memberships SET role=? WHERE group_id=? AND user_id=?", role.name, groupId, userId)
        if (status != null) update("UPDATE memberships SET status=? WHERE group_id=? AND user_id=?", status.name, groupId, userId)
    }

    @Synchronized fun removeMember(groupId: Long, userId: Long) { update("DELETE FROM memberships WHERE group_id=? AND user_id=?", groupId, userId) }

    @Synchronized fun addPost(groupId: Long, author: Long, request: PostRequest): Post {
        val now = clock()
        val id = update("INSERT INTO posts(group_id, author, kind, title, body, created) VALUES (?,?,?,?,?,?)",
            groupId, author, request.kind, request.title, request.body, now)
        return post(groupId, id, author)!!
    }

    /** Posts newest first, with the number of active members who responded and whether [viewer] did. */
    @Synchronized fun posts(groupId: Long, limit: Int = 50, viewer: Long = 0, postId: Long? = null): List<Post> = query(
        "SELECT p.id, p.kind, p.title, p.body, p.author, u.name, p.created, " +
            "(SELECT COUNT(*) FROM responses r JOIN memberships m ON m.user_id=r.user_id AND m.group_id=p.group_id AND m.status='ACTIVE' WHERE r.post_id=p.id), " +
            "EXISTS(SELECT 1 FROM responses r WHERE r.post_id=p.id AND r.user_id=?) " +
            "FROM posts p JOIN users u ON u.id=p.author WHERE p.group_id=? AND (? IS NULL OR p.id=?) ORDER BY p.created DESC, p.id DESC LIMIT ?",
        viewer, groupId, postId, postId, limit
    ) { Post(it.getLong(1), it.getString(2), it.getString(3), it.getString(4), it.getLong(5), it.getString(6), it.getLong(7), it.getInt(8), it.getInt(9) != 0) }

    @Synchronized fun post(groupId: Long, postId: Long, viewer: Long = 0): Post? = posts(groupId, 1, viewer, postId).firstOrNull()

    /** Records or withdraws [userId]'s response to a post; doing either twice changes nothing. */
    @Synchronized fun respond(postId: Long, userId: Long, on: Boolean) {
        if (on) update("INSERT OR IGNORE INTO responses(post_id, user_id, created) VALUES (?,?,?)", postId, userId, clock())
        else update("DELETE FROM responses WHERE post_id=? AND user_id=?", postId, userId)
    }
    @Synchronized fun deletePost(postId: Long) { update("DELETE FROM posts WHERE id=?", postId) }
}
