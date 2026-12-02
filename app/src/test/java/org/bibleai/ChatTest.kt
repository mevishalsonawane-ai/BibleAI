package org.bibleai

import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.security.KeyPairGenerator
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class ChatTest {
    private fun keys() = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private val owner = keys()
    private val guest = keys()
    private val invite = OfflineMembership(owner,emptyList()).create("Choir")
    private val request = OfflineMembership(guest,emptyList()).request(invite,"Mary")
    private val entries = listOf(invite,request)
    private val approval = OfflineMembership(owner,entries).decide(request,true)
    private val admin = ChatMember(invite.signer,"","")
    private val mary = ChatMember(request.signer,request.wire,approval.wire)
    private fun event(kind: ChatKind, body: String, target: String="", byAdmin: Boolean=false) =
        ChatEvent.create(invite,if(byAdmin) admin else mary,if(byAdmin) owner else guest,kind,target,body,byteArrayOf())

    @Test fun rejectUnapprovedMembersTamperedMessagesAndUnauthorizedAnnouncements() {
        assertNull(ChatMember.local(OfflineMembership(guest,entries),invite))
        val rejected = OfflineMembership(owner,entries).decide(request,false)
        assertThrows(IllegalArgumentException::class.java) { mary.copy(approval=rejected.wire).name(invite) }
        assertThrows(IllegalArgumentException::class.java) { event(ChatKind.ANNOUNCEMENT,"Hello") }
        val text = event(ChatKind.TEXT,"Meeting at four")
        assertThrows(IllegalArgumentException::class.java) { text.copy(text="Meeting at five").validate(invite) }
    }

    @Test fun applyAuthorizedActionsOnceAcrossExchanges() {
        val msg = event(ChatKind.TEXT,"Old")
        val edit = event(ChatKind.EDIT,"New",msg.id)
        val forgedEdit = event(ChatKind.EDIT,"Another person's edit",msg.id,true)
        val pin = event(ChatKind.PIN,"",msg.id,true)
        val reaction = event(ChatKind.REACTION,"🙏",msg.id,true)
        val poll = event(ChatKind.POLL,"When?\nToday\nTomorrow")
        val vote = event(ChatKind.VOTE,"1",poll.id)
        val posts = chatPosts(listOf(pin,msg,edit,forgedEdit,pin,reaction,poll,vote,vote),admin.key)
        val post = posts.single { it.event.id == msg.id }
        assertEquals("New",post.text); assertTrue(post.pinned); assertEquals("🙏",post.reactions[admin.key])
        assertEquals(mapOf(mary.key to 1),posts.single { it.event.id==poll.id }.votes)
    }

    private class Store: ExchangeHistory {
        val events = mutableMapOf<String,ChatEvent>()
        val shared = mutableSetOf<String>()
        override fun ids(group:String) = events.keys.toList()
        override fun wire(group:String,id:String) = events.getValue(id).wire()
        override fun save(event:ChatEvent,exchanged:Boolean) { events[event.id]=event; if(exchanged) shared.add(event.id) }
        override fun markShared(group:String,id:String) { shared.add(id) }
    }
    @Test fun authenticatedTwoWayExchangeConvergesAndResumesWithoutDuplicates() {
        val a = Store(); val b = Store()
        a.save(event(ChatKind.TEXT,"Hello",byAdmin=true),false)
        b.save(event(ChatKind.TEXT,"Welcome"),false)
        val pool = Executors.newFixedThreadPool(2)
        try {
            repeat(2) {
                val left = PipedInputStream(64000); val right = PipedInputStream(64000)
                val toLeft = PipedOutputStream(left); val toRight = PipedOutputStream(right)
                try {
                    val first = pool.submit<String> { exchangeMessages(left,toRight,true,invite,admin,owner,a) }
                    val second = pool.submit<String> { exchangeMessages(right,toLeft,false,invite,mary,guest,b) }
                    assertEquals("Mary",first.get(5,TimeUnit.SECONDS)); assertEquals("Group admin",second.get(5,TimeUnit.SECONDS))
                    assertEquals(a.events.keys,b.events.keys); assertEquals(2,a.events.size)
                    assertEquals(a.events.keys,a.shared); assertEquals(b.events.keys,b.shared)
                } finally { left.close(); right.close(); toLeft.close(); toRight.close() }
            }
        } finally { pool.shutdownNow() }
    }
}
