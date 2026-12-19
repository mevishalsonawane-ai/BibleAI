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

    @Test fun membersSayTheyWillComeOrArePraying() = testApplication {
        val client = api()
        val pastor = client.register("Pastor Thomas")
        val asha = client.register("Asha")
        val ravi = client.register("Ravi")
        val group: GroupSummary = client.send("POST", "/v1/groups", pastor.token, CreateGroupRequest("St. Mark’s")).body()
        val invite: Invite = client.send("POST", "/v1/groups/${group.id}/invites", pastor.token).body()
        client.send("POST", "/v1/join", asha.token, JoinRequest(invite.code))
        client.send("POST", "/v1/join", ravi.token, JoinRequest(invite.code))
        client.send("POST", "/v1/groups/${group.id}/members/${asha.id}/approve", pastor.token)
        val event: Post = client.send("POST", "/v1/groups/${group.id}/posts", pastor.token, PostRequest("event", "Carol service", "{}")).body()
        val notice: Post = client.send("POST", "/v1/groups/${group.id}/posts", pastor.token, PostRequest("announcement", "Choir", "")).body()
        assertEquals(0, event.responses)
        val path = "/v1/groups/${group.id}/posts/${event.id}/response"

        // Saying it twice counts once; each member sees whether they said it.
        val coming: Post = client.send("PUT", path, asha.token).body()
        assertEquals(1, coming.responses); assertTrue(coming.mine)
        client.send("PUT", path, asha.token)
        val pastorView: Post = client.send("PUT", path, pastor.token).body()
        assertEquals(2, pastorView.responses); assertTrue(pastorView.mine)
        val list: List<Post> = client.send("GET", "/v1/groups/${group.id}/posts", asha.token).body()
        assertEquals(2, list.first { it.id == event.id }.responses)
        assertTrue(list.first { it.id == event.id }.mine)
        assertFalse(list.first { it.id == notice.id }.mine)

        // Taking it back, members waiting for approval, other kinds of post, and members who leave.
        val withdrawn: Post = client.send("DELETE", path, asha.token).body()
        assertEquals(1, withdrawn.responses); assertFalse(withdrawn.mine)
        assertEquals(HttpStatusCode.Forbidden, client.send("PUT", path, ravi.token).status)
        assertEquals(HttpStatusCode.BadRequest, client.send("PUT", "/v1/groups/${group.id}/posts/${notice.id}/response", asha.token).status)
        assertEquals(HttpStatusCode.NotFound, client.send("PUT", "/v1/groups/${group.id}/posts/9999/response", asha.token).status)
        client.send("PUT", path, asha.token)
        client.send("DELETE", "/v1/groups/${group.id}/members/${asha.id}", asha.token)
        val afterLeaving: List<Post> = client.send("GET", "/v1/groups/${group.id}/posts", pastor.token).body()
        assertEquals(1, afterLeaving.first { it.id == event.id }.responses)

        // Deleting the post deletes its responses.
        assertEquals(HttpStatusCode.NoContent, client.send("DELETE", "/v1/groups/${group.id}/posts/${event.id}", pastor.token).status)
    }

    @Test fun groupCreationIsRateLimitedAndTooManyRequestsExplained() = testApplication {
        application { divineHarmony(Store("jdbc:sqlite::memory:"), groupsPerHour = 2) }
        val client = createClient { install(ContentNegotiation) { json() } }
        val pastor = client.register("Pastor")
        val codes = (1..3).map { client.send("POST", "/v1/groups", pastor.token, CreateGroupRequest("Group $it")).status }
        assertEquals(listOf(HttpStatusCode.Created, HttpStatusCode.Created, HttpStatusCode.TooManyRequests), codes)
        // The app shows the server's message, so a refusal says why instead of a bare error number.
        val refused = client.send("POST", "/v1/groups", pastor.token, CreateGroupRequest("Group 4"))
        assertEquals(HttpStatusCode.TooManyRequests, refused.status)
        assertEquals("Too many requests from this network. Try again later.", refused.body<ApiError>().error)
    }

    @Test fun bodiesWithoutALengthAreRefused() {
        assertEquals(null, Policy.refuseBody(120, null))
        assertEquals(null, Policy.refuseBody(null, null))
        assertEquals(413, Policy.refuseBody(Policy.MAX_REQUEST_BYTES + 1, null))
        assertEquals(411, Policy.refuseBody(null, "chunked"))
        assertEquals(null, Policy.refuseBody(200, "chunked"))
    }

    @Test fun behindAProxyTheClientAddressComesFromTheProxysHeader() {
        assertEquals("127.0.0.1", Policy.clientAddress("127.0.0.1", "203.0.113.9", trustProxy = false))
        assertEquals("203.0.113.9", Policy.clientAddress("127.0.0.1", "203.0.113.9", trustProxy = true))
        // A client cannot choose its own address: the proxy appends the real one last.
        assertEquals("198.51.100.4", Policy.clientAddress("127.0.0.1", "1.2.3.4, 198.51.100.4", trustProxy = true))
        assertEquals("127.0.0.1", Policy.clientAddress("127.0.0.1", null, trustProxy = true))
        assertEquals("127.0.0.1", Policy.clientAddress("127.0.0.1", " , ", trustProxy = true))
    }
}
