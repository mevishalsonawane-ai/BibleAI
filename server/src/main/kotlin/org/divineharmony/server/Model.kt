package org.divineharmony.server

import kotlinx.serialization.Serializable

enum class Role { ADMIN, CONTRIBUTOR, MEMBER }
enum class Status { PENDING, ACTIVE }

/** Every membership rule in one place. Routes ask the policy; the policy never trusts the client. */
object Policy {
    fun canRead(status: Status?) = status == Status.ACTIVE
    fun canPublish(role: Role?, status: Status?) = status == Status.ACTIVE && (role == Role.ADMIN || role == Role.CONTRIBUTOR)
    fun canManage(role: Role?, status: Status?) = status == Status.ACTIVE && role == Role.ADMIN

    /** Admins may not remove or demote the last active admin, so a group can never be left unmanaged. */
    fun keepsAnAdmin(activeAdmins: Int, targetIsActiveAdmin: Boolean, newRole: Role?) =
        !targetIsActiveAdmin || newRole == Role.ADMIN || activeAdmins > 1

    /** Prayer requests may come from any approved member; everything else needs a contributor or admin. */
    fun canPost(kind: String, role: Role?, status: Status?) = when (kind) {
        "prayer" -> canRead(status)
        in postKinds -> canPublish(role, status)
        else -> false
    }

    val postKinds = setOf("announcement", "service", "event", "prayer")
    /** Members may say "I'll come" to an event and "I'm praying" for a prayer request; only the count is shared. */
    val respondKinds = setOf("event", "prayer")
    const val MAX_NAME = 80
    const val MAX_TITLE = 140
    const val MAX_BODY = 20_000
    /** Requests larger than this are refused before they are read. */
    const val MAX_REQUEST_BYTES = 64 * 1024L
}

@Serializable data class RegisterRequest(val name: String)
@Serializable data class Account(val id: Long, val name: String, val token: String? = null)
@Serializable data class CreateGroupRequest(val name: String, val code: String? = null)
@Serializable data class GroupSummary(val id: Long, val name: String, val role: Role, val status: Status)
@Serializable data class Invite(val code: String, val expiresAt: Long, val usesLeft: Int)
@Serializable data class JoinRequest(val code: String)
@Serializable data class Member(val userId: Long, val name: String, val role: Role, val status: Status)
@Serializable data class RoleChange(val role: Role)
@Serializable data class PostRequest(val kind: String, val title: String, val body: String)
@Serializable data class Post(val id: Long, val kind: String, val title: String, val body: String, val authorId: Long, val author: String, val createdAt: Long,
                            /** Active members who said they will come (events) or are praying (prayer requests). */
                            val responses: Int = 0,
                            /** Whether the member asking is one of them. */
                            val mine: Boolean = false)
@Serializable data class ApiError(val error: String)

class ApiException(val status: Int, message: String) : Exception(message)
