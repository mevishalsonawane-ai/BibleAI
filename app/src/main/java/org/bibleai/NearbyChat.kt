package org.bibleai

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import java.io.*
import java.security.KeyPair
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal fun chatChallenge(group: String, prover: String, verifier: String, nonce: ByteArray, other: ByteArray): ByteArray =
    ByteArrayOutputStream().also { buffer -> DataOutputStream(buffer).use {
        it.writeUTF("DivineHarmony/peer/1"); it.writeUTF(group); it.writeUTF(prover); it.writeUTF(verifier); it.write(nonce); it.write(other)
    } }.toByteArray()

@SuppressLint("MissingPermission")
class NearbyChat : Closeable {
    private val resources = mutableListOf<Closeable>()
    private var closed = false
    @Synchronized private fun <T:Closeable> track(resource:T):T {
        if (closed) { resource.close(); throw IOException("Exchange closed") }
        resources.add(resource); return resource
    }
    @Synchronized override fun close() {
        closed = true
        resources.asReversed().forEach { runCatching { it.close() } }
        resources.clear()
    }
    fun exchange(adapter: BluetoothAdapter, peer: BluetoothDevice?, invite: MembershipCode, who: ChatMember,
                 keys: KeyPair, history: ChatHistory): String {
        val timer = Executors.newSingleThreadScheduledExecutor()
        timer.schedule({ close() }, 120, TimeUnit.SECONDS)
        try {
            val service = UUID.fromString("6ad90615-8b3f-44c2-91a8-267f251db6a2")
            val socket = if (peer == null) {
                val listener = track(adapter.listenUsingRfcommWithServiceRecord("Divine Harmony",service))
                track(listener.accept(90000)).also { listener.close() }
            } else track(peer.createRfcommSocketToServiceRecord(service)).also { it.connect() }
            return exchangeMessages(socket.inputStream, socket.outputStream, peer == null, invite, who, keys, history)
        } finally { timer.shutdownNow(); close() }
    }
}

internal interface ExchangeHistory {
    fun ids(group: String): List<String>
    fun wire(group: String, id: String): ByteArray
    fun save(event: ChatEvent, exchanged: Boolean)
    fun markShared(group: String, id: String)
}

internal fun exchangeMessages(source: InputStream, sink: OutputStream, receivingFirst: Boolean,
                              invite: MembershipCode, who: ChatMember, keys: KeyPair, history: ExchangeHistory): String {
    val input = DataInputStream(BufferedInputStream(source))
    val out = DataOutputStream(BufferedOutputStream(sink))
    val nonce = ByteArray(32).also { SecureRandom().nextBytes(it) }
    out.writeUTF("DH-NEARBY-1"); out.writeUTF(invite.group); who.write(out); out.write(nonce); out.flush()
    require(input.readUTF() == "DH-NEARBY-1" && input.readUTF() == invite.group)
    val remote = ChatMember.read(input)
    val name = remote.name(invite)
    require(remote.key != who.key)
    val theirNonce = ByteArray(32).also(input::readFully)
    val proof = signed(keys, chatChallenge(invite.group,who.key,remote.key,nonce,theirNonce))
    out.writeInt(proof.size); out.write(proof); out.flush()
    val theirProof = ByteArray(input.readInt().also { require(it in 1..128) }).also(input::readFully)
    verifySignature(remote.key, chatChallenge(invite.group,remote.key,who.key,theirNonce,nonce),theirProof)
    fun send() {
        val known = HashSet<String>()
        repeat(input.readInt().also { require(it in 0..100000) }) { known.add(input.readUTF()) }
        val pending = history.ids(invite.group).filterNot { it in known }.take(200)
        out.writeInt(pending.size); out.flush()
        for (id in pending) {
            val bytes = history.wire(invite.group,id)
            out.writeInt(bytes.size); out.write(bytes); out.flush()
            require(input.readUTF() == id)
            history.markShared(invite.group,id)
        }
    }
    fun receive() {
        val known = history.ids(invite.group)
        require(known.size <= 100000)
        out.writeInt(known.size); known.forEach(out::writeUTF); out.flush()
        repeat(input.readInt().also { require(it in 0..200) }) {
            val bytes = ByteArray(input.readInt().also { require(it in 1..350000) }).also(input::readFully)
            val event = ChatEvent.parse(bytes)
            event.validate(invite)
            history.save(event,true)
            out.writeUTF(event.id); out.flush()
        }
    }
    if (receivingFirst) { receive(); send() } else { send(); receive() }
    return name
}
