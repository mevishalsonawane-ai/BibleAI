package org.bibleai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONArray
import java.io.File
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.spec.ECGenParameterSpec

class MembershipStorage(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "group-membership-v1"))
    private val alias = "divine-harmony-membership-v1"
    val keys: KeyPair = synchronized(MembershipStorage::class.java) {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val entry = store.getEntry(alias, null) as? KeyStore.PrivateKeyEntry
        if (entry != null) KeyPair(entry.certificate.publicKey, entry.privateKey) else {
            check(!file.baseFile.exists()) { "Group identity is unavailable" }
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").run {
                initialize(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256).build())
                generateKeyPair()
            }
        }
    }
    fun load(): List<MembershipCode> {
        val raw = try { file.readFully() } catch (_: java.io.FileNotFoundException) { return emptyList() }
        val array = JSONArray(String(raw, Charsets.UTF_8))
        return (0 until array.length()).map { MembershipCode.parse(array.getString(it)) }
    }
    fun append(vararg entries: MembershipCode): List<MembershipCode> = synchronized(MembershipStorage::class.java) {
        val next = (load() + entries).distinctBy { it.id }
        val stream = file.startWrite()
        try {
            stream.write(JSONArray(next.map { it.wire }).toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (e: Exception) { file.failWrite(stream); throw e }
        next
    }
}
