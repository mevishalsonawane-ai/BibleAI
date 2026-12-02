package org.bibleai

import java.security.KeyFactory
import java.security.KeyPair
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID

enum class MembershipKind { INVITE, REQUEST, APPROVE, REJECT }

class MembershipCode private constructor(val kind: MembershipKind, val group: String, val value: String,
                                         val signer: String, val wire: String) {
    val id: String get() = encode(MessageDigest.getInstance("SHA-256").digest(wire.substringBeforeLast('.').toByteArray(Charsets.UTF_8)))
    companion object {
        fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        private fun decode(value: String) = Base64.getUrlDecoder().decode(value)
        fun issue(kind: MembershipKind, group: String, value: String, keys: KeyPair): MembershipCode {
            val body = listOf("DH1", kind.name, group, UUID.randomUUID().toString(),
                encode(value.toByteArray(Charsets.UTF_8)), encode(keys.public.encoded)).joinToString(".")
            val signature = Signature.getInstance("SHA256withECDSA").apply {
                initSign(keys.private); update(body.toByteArray(Charsets.UTF_8))
            }.sign()
            return parse("$body.${encode(signature)}")
        }

        fun parse(wire: String): MembershipCode {
            require(wire.length in 1..1500) { "Invalid QR size" }
            val parts = wire.split('.')
            require(parts.size == 7 && parts[0] == "DH1") { "Scan a Divine Harmony group QR" }
            val kind = MembershipKind.valueOf(parts[1])
            require(UUID.fromString(parts[2]).toString() == parts[2] && UUID.fromString(parts[3]).toString() == parts[3])
            val value = String(decode(parts[4]), Charsets.UTF_8)
            when (kind) {
                MembershipKind.INVITE, MembershipKind.REQUEST ->
                    require(value.isNotBlank() && value.length <= 64 && value.none(Char::isISOControl))
                else -> require(value.matches(Regex("[A-Za-z0-9_-]{43}")))
            }
            val public = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decode(parts[5])))
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(public)
            verifier.update(wire.substringBeforeLast('.').toByteArray(Charsets.UTF_8))
            require(verifier.verify(decode(parts[6]))) { "Invalid QR signature" }
            return MembershipCode(kind, parts[2], value, parts[5], wire)
        }
    }
}

class OfflineMembership(private val keys: KeyPair, val records: List<MembershipCode>) {
    val self = MembershipCode.encode(keys.public.encoded)
    val groups = records.filter { it.kind == MembershipKind.INVITE }
    fun requests(group: String) = records.filter { it.group == group && it.kind == MembershipKind.REQUEST }
    fun decision(request: MembershipCode) = records.find { it.group == request.group && it.value == request.id &&
        (it.kind == MembershipKind.APPROVE || it.kind == MembershipKind.REJECT) }
    private fun invite(group: String) = groups.singleOrNull { it.group == group } ?: error("Unknown group")
    fun create(name: String) = MembershipCode.issue(MembershipKind.INVITE, UUID.randomUUID().toString(), name.trim(), keys)
    fun request(invite: MembershipCode, name: String): MembershipCode {
        require(invite.kind == MembershipKind.INVITE && invite.signer != self)
        require(groups.none { it.group == invite.group }) { "You already have a request or membership for this group" }
        return MembershipCode.issue(MembershipKind.REQUEST, invite.group, name.trim(), keys)
    }
    fun review(request: MembershipCode) {
        require(request.kind == MembershipKind.REQUEST && invite(request.group).signer == self) { "Only the group creator can review this request" }
        require(request.signer != self)
        require(requests(request.group).none { it.signer == request.signer && it.id != request.id }) { "This device already requested membership" }
    }
    fun decide(request: MembershipCode, approve: Boolean): MembershipCode {
        review(request)
        require(requests(request.group).any { it.id == request.id } && decision(request) == null) { "Request already decided or missing" }
        return MembershipCode.issue(if (approve) MembershipKind.APPROVE else MembershipKind.REJECT, request.group, request.id, keys)
    }
    fun acceptDecision(code: MembershipCode) {
        require(code.kind == MembershipKind.APPROVE || code.kind == MembershipKind.REJECT)
        require(invite(code.group).signer == code.signer) { "Decision was signed by another device" }
        val request = requests(code.group).singleOrNull { it.id == code.value && it.signer == self }
        require(request != null) { "Decision belongs to a different request" }
        require(decision(request)?.id.let { it == null || it == code.id }) { "A decision is already recorded" }
    }
}
