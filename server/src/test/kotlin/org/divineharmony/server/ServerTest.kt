package org.divineharmony.server

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerTest {
    private fun ApplicationTestBuilder.api(): HttpClient {
        application { divineHarmony(Store("jdbc:sqlite::memory:")) }
        return createClient { install(ContentNegotiation) { json() } }
    }

    private suspend fun HttpClient.send(method: String, path: String, token: String?, body: Any? = null): HttpResponse = request(path) {
        this.method = io.ktor.http.HttpMethod.parse(method)
        if (token != null) header("Authorization", "Bearer $token")
        if (body != null) { contentType(ContentType.Application.Json); setBody(body) }
    }

    private suspend fun HttpClient.register(name: String): Account =
        send("POST", "/v1/users", null, RegisterRequest(name)).body()

    @Test fun membershipIsEnforcedByTheServer() = testApplication {
        val client = api()
        val pastor = client.register("Pastor Thomas")
        val visitor = client.register("Asha")
        val outsider = client.register("Ravi")

        val group: GroupSummary = client.send("POST", "/v1/groups", pastor.token, CreateGroupRequest("St. Mark’s, Pune")).body()
        assertEquals(Role.ADMIN, group.role)

        // Outsiders cannot read anything, even with a valid account.
        assertEquals(HttpStatusCode.NotFound, client.send("GET", "/v1/groups/${group.id}/posts", outsider.token).status)
        assertEquals(HttpStatusCode.Unauthorized, client.send("GET", "/v1/groups/${group.id}/posts", null).status)
        assertEquals(HttpStatusCode.Unauthorized, client.send("GET", "/v1/groups/${group.id}/posts", "forged").status)

        // An invite only gets you into the waiting list.
        val invite: Invite = client.send("POST", "/v1/groups/${group.id}/invites", pastor.token).body()
        val joined: GroupSummary = client.send("POST", "/v1/join", visitor.token, JoinRequest(invite.code.lowercase())).body()
        assertEquals(Status.PENDING, joined.status)
        assertEquals(HttpStatusCode.Forbidden, client.send("GET", "/v1/groups/${group.id}/posts", visitor.token).status)

        // Members cannot approve themselves or invite others.
        assertEquals(HttpStatusCode.Forbidden, client.send("POST", "/v1/groups/${group.id}/members/${visitor.id}/approve", visitor.token).status)
        assertEquals(HttpStatusCode.Forbidden, client.send("POST", "/v1/groups/${group.id}/invites", visitor.token).status)

        assertEquals(HttpStatusCode.OK, client.send("POST", "/v1/groups/${group.id}/members/${visitor.id}/approve", pastor.token).status)
        assertEquals(HttpStatusCode.OK, client.send("GET", "/v1/groups/${group.id}/posts", visitor.token).status)

        // Members read; only contributors and admins publish.
        val notice = PostRequest("announcement", "Choir practice", "Saturday at 6 pm")
        assertEquals(HttpStatusCode.Forbidden, client.send("POST", "/v1/groups/${group.id}/posts", visitor.token, notice).status)
        client.send("PUT", "/v1/groups/${group.id}/members/${visitor.id}/role", pastor.token, RoleChange(Role.CONTRIBUTOR))
        assertEquals(HttpStatusCode.Created, client.send("POST", "/v1/groups/${group.id}/posts", visitor.token, notice).status)
        val posts: List<Post> = client.send("GET", "/v1/groups/${group.id}/posts", pastor.token).body()
        assertEquals(listOf("Choir practice"), posts.map { it.title })
    }

    @Test fun membersMayAskForPrayerButNotPublishEvents() = testApplication {
        val client = api()
        val pastor = client.register("Pastor"); val member = client.register("Meera"); val waiting = client.register("Sam")
        val group: GroupSummary = client.send("POST", "/v1/groups", pastor.token, CreateGroupRequest("Grace")).body()
        val code = client.send("POST", "/v1/groups/${group.id}/invites", pastor.token).body<Invite>().code
        client.send("POST", "/v1/join", member.token, JoinRequest(code)); client.send("POST", "/v1/join", waiting.token, JoinRequest(code))
        client.send("POST", "/v1/groups/${group.id}/members/${member.id}/approve", pastor.token)
        val prayer = PostRequest("prayer", "My mother's surgery", "Thursday morning")
        assertEquals(HttpStatusCode.Created, client.send("POST", "/v1/groups/${group.id}/posts", member.token, prayer).status)
        assertEquals(HttpStatusCode.Forbidden, client.send("POST", "/v1/groups/${group.id}/posts", waiting.token, prayer).status)
        assertEquals(HttpStatusCode.Forbidden, client.send("POST", "/v1/groups/${group.id}/posts", member.token, PostRequest("event", "Picnic", "{}")).status)
        assertEquals(HttpStatusCode.Created, client.send("POST", "/v1/groups/${group.id}/posts", pastor.token, PostRequest("event", "Picnic", "{}")).status)
        assertEquals(HttpStatusCode.BadRequest, client.send("POST", "/v1/groups/${group.id}/posts", pastor.token, PostRequest("chat", "Hi", "")).status)
        // Members can withdraw their own prayer request.
        val mine = client.send("GET", "/v1/groups/${group.id}/posts", member.token).body<List<Post>>().first { it.kind == "prayer" }
        assertEquals(HttpStatusCode.NoContent, client.send("DELETE", "/v1/groups/${group.id}/posts/${mine.id}", member.token).status)
    }

    @Test fun groupCreationCanRequireACode() = testApplication {
        application { divineHarmony(Store("jdbc:sqlite::memory:"), creationCode = "grace-2026") }
        val client = createClient { install(ContentNegotiation) { json() } }
        val pastor = client.register("Pastor")
        assertEquals(HttpStatusCode.Forbidden, client.send("POST", "/v1/groups", pastor.token, CreateGroupRequest("Grace")).status)
        assertEquals(HttpStatusCode.Forbidden, client.send("POST", "/v1/groups", pastor.token, CreateGroupRequest("Grace", "wrong")).status)
        assertEquals(HttpStatusCode.Created, client.send("POST", "/v1/groups", pastor.token, CreateGroupRequest("Grace", "grace-2026")).status)
    }

    @Test fun signUpsAreRateLimitedAndLargeRequestsRefused() = testApplication {
        application { divineHarmony(Store("jdbc:sqlite::memory:"), signUpsPerMinute = 3) }
        val client = createClient { install(ContentNegotiation) { json() } }
        val codes = (1..4).map { client.send("POST", "/v1/users", null, RegisterRequest("Person $it")).status }
        assertEquals(listOf(HttpStatusCode.Created, HttpStatusCode.Created, HttpStatusCode.Created, HttpStatusCode.TooManyRequests), codes)
        val big = client.request("/v1/me") { method = io.ktor.http.HttpMethod.Put; contentType(ContentType.Application.Json)
            setBody("{\"name\":\"" + "a".repeat(70_000) + "\"}") }
        assertEquals(HttpStatusCode.PayloadTooLarge, big.status)
    }

    @Test fun theLastAdminCannotLeaveOrBeDemoted() = testApplication {
        val client = api()
        val pastor = client.register("Pastor")
        val group: GroupSummary = client.send("POST", "/v1/groups", pastor.token, CreateGroupRequest("Grace Church")).body()
        assertEquals(HttpStatusCode.Conflict, client.send("PUT", "/v1/groups/${group.id}/members/${pastor.id}/role", pastor.token, RoleChange(Role.MEMBER)).status)
        assertEquals(HttpStatusCode.Conflict, client.send("DELETE", "/v1/groups/${group.id}/members/${pastor.id}", pastor.token).status)
    }

    @Test fun membersOnlySeeActiveMembersAdminsSeeRequests() = testApplication {
        val client = api()
        val pastor = client.register("Pastor"); val a = client.register("A"); val b = client.register("B")
        val group: GroupSummary = client.send("POST", "/v1/groups", pastor.token, CreateGroupRequest("Grace")).body()
        val code = client.send("POST", "/v1/groups/${group.id}/invites", pastor.token).body<Invite>().code
        client.send("POST", "/v1/join", a.token, JoinRequest(code)); client.send("POST", "/v1/join", b.token, JoinRequest(code))
        client.send("POST", "/v1/groups/${group.id}/members/${a.id}/approve", pastor.token)
        val seenByA: List<Member> = client.send("GET", "/v1/groups/${group.id}/members", a.token).body()
        val seenByAdmin: List<Member> = client.send("GET", "/v1/groups/${group.id}/members", pastor.token).body()
        assertFalse(seenByA.any { it.userId == b.id })
        assertTrue(seenByAdmin.any { it.userId == b.id && it.status == Status.PENDING })
    }

    @Test fun expiredInvitesAreRefused() {
        var now = 0L
        val store = Store("jdbc:sqlite::memory:") { now }
        val admin = store.register("Admin"); val late = store.register("Late")
        val group = store.createGroup(admin.id, "Grace")
        val invite = store.createInvite(group.id, admin.id, days = 1)
        now += 2 * 86_400_000L
        val error = runCatching { store.join(invite.code, late.id) }.exceptionOrNull() as ApiException
        assertEquals(410, error.status)
    }

    @Test fun policyKeepsAnAdmin() {
        assertFalse(Policy.keepsAnAdmin(1, true, Role.MEMBER))
        assertTrue(Policy.keepsAnAdmin(2, true, null))
        assertTrue(Policy.keepsAnAdmin(1, false, null))
        assertFalse(Policy.canPublish(Role.CONTRIBUTOR, Status.PENDING))
    }
}
