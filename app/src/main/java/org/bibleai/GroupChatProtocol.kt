package org.bibleai

import java.io.*
import java.security.*
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID

internal fun signed(keys: KeyPair, bytes: ByteArray): ByteArray =
    Signature.getInstance("SHA256withECDSA").run { initSign(keys.private); update(bytes); sign() }
internal fun verifySignature(key: String, bytes: ByteArray, signature: ByteArray) {
    val publicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getUrlDecoder().decode(key)))
    require(Signature.getInstance("SHA256withECDSA").run { initVerify(publicKey); update(bytes); verify(signature) })
}

data class ChatMember(val key: String, val request: String, val approval: String) {
    fun name(group: MembershipCode): String {
        if (key == group.signer) {
            require(request.isEmpty() && approval.isEmpty())
            return "Group admin"
        }
        val r = MembershipCode.parse(request)
        val a = MembershipCode.parse(approval)
        require(r.kind == MembershipKind.REQUEST && a.kind == MembershipKind.APPROVE && r.group == group.group &&
            a.group == group.group && a.signer == group.signer && a.value == r.id && r.signer == key)
        return r.value
    }
    fun write(out: DataOutputStream) { out.writeUTF(key); out.writeUTF(request); out.writeUTF(approval) }
    companion object {
        fun read(input: DataInputStream) = ChatMember(input.readUTF(), input.readUTF(), input.readUTF())
        fun local(ledger: OfflineMembership, group: MembershipCode): ChatMember? {
            if (group.signer == ledger.self) return ChatMember(ledger.self, "", "")
            val r = ledger.requests(group.group).find { it.signer == ledger.self } ?: return null
            val a = ledger.decision(r)?.takeIf { it.kind == MembershipKind.APPROVE } ?: return null
            return ChatMember(ledger.self, r.wire, a.wire)
        }
    }
}

enum class ChatKind { TEXT, PHOTO, VOICE, POLL, VOTE, REACTION, EDIT, REMOVE, PIN, ANNOUNCEMENT }
data class ChatEvent(val id: String, val group: String, val member: ChatMember, val time: Long,
                     val kind: ChatKind, val target: String, val text: String, val media: ByteArray,
                     val signature: ByteArray = byteArrayOf()) {
    fun body(): ByteArray = ByteArrayOutputStream().also { buffer ->
        DataOutputStream(buffer).use { out ->
            out.writeUTF("DH-CHAT-1"); out.writeUTF(id); out.writeUTF(group); member.write(out)
            out.writeLong(time); out.writeUTF(kind.name); out.writeUTF(target); out.writeUTF(text)
            out.writeInt(media.size); out.write(media)
        }
    }.toByteArray()
    fun wire(): ByteArray = ByteArrayOutputStream().also { buffer ->
        DataOutputStream(buffer).use { out -> out.write(body()); out.writeInt(signature.size); out.write(signature) }
    }.toByteArray()
    fun validate(invite: MembershipCode) {
        require(group == invite.group && UUID.fromString(id).toString() == id && time > 0)
        member.name(invite)
        require(target.isEmpty() || UUID.fromString(target).toString() == target)
        require(text.length <= 3500 && media.size <= 320_000)
        when (kind) {
            ChatKind.TEXT, ChatKind.ANNOUNCEMENT, ChatKind.EDIT -> require(text.isNotBlank())
            ChatKind.PHOTO, ChatKind.VOICE -> require(media.isNotEmpty())
            ChatKind.POLL -> require(text.lines().size in 3..6 && text.lines().all { it.isNotBlank() })
            ChatKind.VOTE -> require(text.toIntOrNull() in 0..4)
            ChatKind.REACTION -> require(text in listOf("❤️","🙏","👍",""))
            ChatKind.REMOVE, ChatKind.PIN -> require(text.isEmpty())
        }
        if (kind in listOf(ChatKind.PIN, ChatKind.ANNOUNCEMENT)) require(member.key == invite.signer)
        if (kind !in listOf(ChatKind.PHOTO, ChatKind.VOICE)) require(media.isEmpty())
        if (kind in listOf(ChatKind.EDIT,ChatKind.REMOVE,ChatKind.PIN,ChatKind.VOTE,ChatKind.REACTION)) require(target.isNotEmpty())
        verifySignature(member.key, body(), signature)
    }
    companion object {
        fun create(invite: MembershipCode, who: ChatMember, keys: KeyPair, kind: ChatKind, target: String,
                   text: String, media: ByteArray): ChatEvent {
            val event = ChatEvent(UUID.randomUUID().toString(), invite.group, who, System.currentTimeMillis(),
                kind, target, text, media)
            return event.copy(signature = signed(keys,event.body())).also { it.validate(invite) }
        }
        fun parse(bytes: ByteArray): ChatEvent {
            require(bytes.size <= 350_000)
            return DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                require(input.readUTF() == "DH-CHAT-1")
                val id = input.readUTF(); val group = input.readUTF(); val member = ChatMember.read(input)
                val time = input.readLong(); val kind = ChatKind.valueOf(input.readUTF())
                val target = input.readUTF(); val text = input.readUTF()
                val media = ByteArray(input.readInt().also { require(it in 0..320_000 && it <= input.available()) })
                input.readFully(media)
                val signature = ByteArray(input.readInt().also { require(it in 1..128 && it == input.available()) })
                input.readFully(signature)
                ChatEvent(id,group,member,time,kind,target,text,media,signature)
            }
        }
    }
}

data class ChatPost(val event: ChatEvent, val text: String, val removed: Boolean, val pinned: Boolean,
                    val reactions: Map<String,String>, val votes: Map<String,Int>)

fun chatPosts(events: List<ChatEvent>, admin: String): List<ChatPost> {
    val ordered = events.distinctBy { it.id }.sortedWith(compareBy({ it.time }, { it.id }))
    val actions = ordered.groupBy { it.target }
    return ordered.filter { it.kind in listOf(ChatKind.TEXT,ChatKind.PHOTO,ChatKind.VOICE,ChatKind.POLL,ChatKind.ANNOUNCEMENT) }.map { post ->
        val edits = actions[post.id].orEmpty()
        val own = edits.filter { it.member.key == post.member.key }
        val removed = edits.any { it.kind == ChatKind.REMOVE && it.member.key in listOf(admin, post.member.key) }
        ChatPost(post, if (post.kind == ChatKind.TEXT) own.lastOrNull { it.kind == ChatKind.EDIT }?.text ?: post.text else post.text,
            removed, edits.count { it.kind == ChatKind.PIN && it.member.key == admin } % 2 == 1,
            edits.filter { it.kind == ChatKind.REACTION }.associate { it.member.key to it.text }.filterValues { it.isNotEmpty() },
            edits.filter { it.kind == ChatKind.VOTE }.associate { it.member.key to it.text.toInt() }.filterValues { it in 0 until post.text.lines().size-1 })
    }
}
