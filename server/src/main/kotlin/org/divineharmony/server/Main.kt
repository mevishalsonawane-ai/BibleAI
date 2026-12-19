package org.divineharmony.server

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import kotlin.time.Duration.Companion.seconds
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.*
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.*
import kotlinx.serialization.json.Json

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val store = Store(System.getenv("DATABASE") ?: "divine-harmony.db")
    // Optional: when set, creating a church group requires this code, so a public server is not open to anyone.
    val creationCode = System.getenv("GROUP_CREATION_CODE")?.takeIf { it.isNotBlank() }
    // Set TRUST_PROXY=true only when the server is reachable through a reverse proxy (Caddy, nginx) and nothing else.
    val trustProxy = System.getenv("TRUST_PROXY").equals("true", ignoreCase = true)
    embeddedServer(Netty, port = port, host = "0.0.0.0") { divineHarmony(store, creationCode, trustProxy = trustProxy) }.start(wait = true)
}

private fun clean(value: String, max: Int, what: String): String {
    val v = value.trim().replace(Regex("\\s+"), " ")
    if (v.isEmpty()) throw ApiException(400, "$what is required.")
    if (v.length > max) throw ApiException(400, "$what must be $max characters or fewer.")
    return v
}

fun Application.divineHarmony(store: Store, creationCode: String? = null, signUpsPerMinute: Int = 20,
                              groupsPerHour: Int = 10, trustProxy: Boolean = false) {
    install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; encodeDefaults = true }) }
    install(CallLogging)
    // Sign-ups and invite codes are rate-limited per address, which also makes guessing codes impractical.
    // Behind a reverse proxy every request comes from the proxy, so the client's address is read from the header it adds.
    fun ApplicationCall.client() = Policy.clientAddress(request.origin.remoteHost, request.headers["X-Forwarded-For"], trustProxy)
    install(RateLimit) {
        register(RateLimitName("auth")) {
            rateLimiter(limit = signUpsPerMinute, refillPeriod = 60.seconds)
            requestKey { call -> call.client() }
        }
        // Without a creation code anyone signed in may start a group; this keeps one address from filling the server.
        register(RateLimitName("groups")) {
            rateLimiter(limit = groupsPerHour, refillPeriod = 3600.seconds)
            requestKey { call -> call.client() }
        }
    }
    intercept(ApplicationCallPipeline.Plugins) {
        val refused = Policy.refuseBody(call.request.headers[HttpHeaders.ContentLength]?.toLongOrNull(), call.request.headers[HttpHeaders.TransferEncoding])
        if (refused != null) {
            call.respond(HttpStatusCode.fromValue(refused),
                ApiError(if (refused == 413) "This request is too large." else "The request was not understood."))
            finish()
        }
    }
    install(StatusPages) {
        exception<ApiException> { call, e -> call.respond(HttpStatusCode.fromValue(e.status), ApiError(e.message ?: "Request failed.")) }
        exception<io.ktor.server.plugins.BadRequestException> { call, _ -> call.respond(HttpStatusCode.BadRequest, ApiError("The request was not understood.")) }
        status(HttpStatusCode.TooManyRequests) { call, status ->
            call.respond(status, ApiError("Too many requests from this network. Try again later."))
        }
        exception<Throwable> { call, e ->
            call.application.environment.log.error("Unhandled error", e)
            call.respond(HttpStatusCode.InternalServerError, ApiError("The server could not complete this request."))
        }
    }

    fun ApplicationCall.account(): Account {
        val header = request.headers["Authorization"].orEmpty()
        val token = header.removePrefix("Bearer ").trim()
        if (token.isEmpty() || token == header) throw ApiException(401, "Sign in to your church first.")
        return store.account(token) ?: throw ApiException(401, "This device is no longer signed in. Join your church again.")
    }
    fun ApplicationCall.longParam(name: String) = parameters[name]?.toLongOrNull() ?: throw ApiException(404, "Not found.")
    fun ApplicationCall.member(groupId: Long, userId: Long) = store.membership(groupId, userId)
        ?: throw ApiException(404, "This church group does not exist, or you are not a member.")

    routing {
        get("/health") { call.respond(mapOf("status" to "ok")) }
        route("/v1") {
            rateLimit(RateLimitName("auth")) {
                post("/users") {
                    val body = call.receive<RegisterRequest>()
                    call.respond(HttpStatusCode.Created, store.register(clean(body.name, Policy.MAX_NAME, "Your name")))
                }
                post("/join") {
                    val me = call.account()
                    call.respond(store.join(call.receive<JoinRequest>().code, me.id))
                }
            }
            get("/me") { call.respond(call.account()) }
            put("/me") {
                val me = call.account()
                val name = clean(call.receive<RegisterRequest>().name, Policy.MAX_NAME, "Your name")
                store.rename(me.id, name); call.respond(me.copy(name = name))
            }
            get("/groups") { call.respond(store.groupsOf(call.account().id)) }
            rateLimit(RateLimitName("groups")) {
                post("/groups") {
                    val me = call.account()
                    val body = call.receive<CreateGroupRequest>()
                    if (creationCode != null && body.code?.trim() != creationCode)
                        throw ApiException(403, "This server needs a group creation code. Ask the person who runs it.")
                    call.respond(HttpStatusCode.Created, store.createGroup(me.id, clean(body.name, Policy.MAX_NAME, "Church name")))
                }
            }
            route("/groups/{group}") {
                get("/members") {
                    val me = call.account(); val g = call.longParam("group")
                    val (role, status) = call.member(g, me.id)
                    if (!Policy.canRead(status)) throw ApiException(403, "An admin has not approved you yet.")
                    call.respond(store.members(g, includePending = Policy.canManage(role, status)))
                }
                post("/invites") {
                    val me = call.account(); val g = call.longParam("group")
                    val (role, status) = call.member(g, me.id)
                    if (!Policy.canManage(role, status)) throw ApiException(403, "Only admins can invite people.")
                    call.respond(HttpStatusCode.Created, store.createInvite(g, me.id))
                }
                post("/members/{user}/approve") {
                    val me = call.account(); val g = call.longParam("group"); val target = call.longParam("user")
                    val (role, status) = call.member(g, me.id)
                    if (!Policy.canManage(role, status)) throw ApiException(403, "Only admins can approve members.")
                    call.member(g, target)
                    store.setMembership(g, target, null, Status.ACTIVE)
                    call.respond(store.members(g, true).first { it.userId == target })
                }
                put("/members/{user}/role") {
                    val me = call.account(); val g = call.longParam("group"); val target = call.longParam("user")
                    val (role, status) = call.member(g, me.id)
                    if (!Policy.canManage(role, status)) throw ApiException(403, "Only admins can change roles.")
                    val (targetRole, targetStatus) = call.member(g, target)
                    val newRole = call.receive<RoleChange>().role
                    if (!Policy.keepsAnAdmin(store.activeAdmins(g), targetRole == Role.ADMIN && targetStatus == Status.ACTIVE, newRole))
                        throw ApiException(409, "Make someone else an admin first.")
                    store.setMembership(g, target, newRole, null)
                    call.respond(store.members(g, true).first { it.userId == target })
                }
                delete("/members/{user}") {
                    val me = call.account(); val g = call.longParam("group"); val target = call.longParam("user")
                    val (role, status) = call.member(g, me.id)
                    if (target != me.id && !Policy.canManage(role, status)) throw ApiException(403, "Only admins can remove members.")
                    val (targetRole, targetStatus) = call.member(g, target)
                    if (!Policy.keepsAnAdmin(store.activeAdmins(g), targetRole == Role.ADMIN && targetStatus == Status.ACTIVE, null))
                        throw ApiException(409, "Make someone else an admin first.")
                    store.removeMember(g, target)
                    call.respond(HttpStatusCode.NoContent)
                }
                get("/posts") {
                    val me = call.account(); val g = call.longParam("group")
                    val (_, status) = call.member(g, me.id)
                    if (!Policy.canRead(status)) throw ApiException(403, "An admin has not approved you yet.")
                    call.respond(store.posts(g, viewer = me.id))
                }
                post("/posts") {
                    val me = call.account(); val g = call.longParam("group")
                    val (role, status) = call.member(g, me.id)
                    val body = call.receive<PostRequest>()
                    if (body.kind !in Policy.postKinds) throw ApiException(400, "Unknown kind of post.")
                    if (!Policy.canPost(body.kind, role, status)) throw ApiException(403,
                        if (Policy.canRead(status)) "Only admins and contributors can publish this." else "An admin has not approved you yet.")
                    if (body.body.length > Policy.MAX_BODY) throw ApiException(400, "This post is too long.")
                    call.respond(HttpStatusCode.Created, store.addPost(g, me.id,
                        body.copy(title = clean(body.title, Policy.MAX_TITLE, "Title"), body = body.body.trim())))
                }
                // "I'll come" to an event, "I'm praying" for a prayer request: PUT to say so, DELETE to take it back.
                route("/posts/{post}/response") {
                    suspend fun ApplicationCall.respondTo(on: Boolean) {
                        val me = account(); val g = longParam("group"); val postId = longParam("post")
                        val (_, status) = member(g, me.id)
                        if (!Policy.canRead(status)) throw ApiException(403, "An admin has not approved you yet.")
                        val post = store.post(g, postId) ?: throw ApiException(404, "Not found.")
                        if (post.kind !in Policy.respondKinds) throw ApiException(400, "This post does not take responses.")
                        store.respond(postId, me.id, on)
                        respond(store.post(g, postId, me.id)!!)
                    }
                    put { call.respondTo(true) }
                    delete { call.respondTo(false) }
                }
                delete("/posts/{post}") {
                    val me = call.account(); val g = call.longParam("group"); val postId = call.longParam("post")
                    val (role, status) = call.member(g, me.id)
                    val post = store.post(g, postId) ?: throw ApiException(404, "Not found.")
                    if (!(Policy.canManage(role, status) || (post.authorId == me.id && Policy.canRead(status))))
                        throw ApiException(403, "Only the author or an admin can delete this.")
                    store.deletePost(postId)
                    call.respond(HttpStatusCode.NoContent)
                }
            }
        }
    }
}
