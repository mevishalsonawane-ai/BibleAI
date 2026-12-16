package org.bibleai

import android.content.Context
import android.net.Uri
import android.os.Build
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The optional on-device language model. Nothing is bundled or downloaded by the app:
 * the reader imports a LiteRT-LM model file (.litertlm) they obtained themselves, and
 * every answer is generated on the phone from passages retrieved from the installed Bible.
 */
object LocalModel {
    private val lock = Mutex()
    /** Held for the whole of a generation, so the engine is never closed while it is writing. */
    private val inUse = Mutex()
    private var engine: Engine? = null
    private var loadedPath: String? = null

    fun file(context: Context) = File(File(context.filesDir, "models"), "study.litertlm")
    fun installed(context: Context) = file(context).let { it.isFile && it.length() > 0 }

    /** LiteRT-LM ships native code for 64-bit ARM; other ABIs (most emulators) cannot run it. */
    val supportedDevice: Boolean get() = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    suspend fun import(context: Context, uri: Uri, progress: (Long) -> Unit): Long = withContext(Dispatchers.IO) {
        inUse.withLock { close() }
        val target = file(context)
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "import.tmp")
        var copied = 0L
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 20)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        progress(copied)
                    }
                }
            } ?: error("The selected file could not be opened.")
            require(looksLikeModel(temp)) { "This file is not a LiteRT-LM model." }
            if (!temp.renameTo(target)) { temp.copyTo(target, overwrite = true) }
            copied
        } finally { temp.delete() }
    }

    suspend fun remove(context: Context) = withContext(Dispatchers.IO) { inUse.withLock { close(); file(context).delete() } }

    suspend fun close() = lock.withLock {
        runCatching { engine?.close() }
        engine = null; loadedPath = null
    }

    private suspend fun ready(context: Context): Engine = lock.withLock {
        val path = file(context).absolutePath
        engine?.takeIf { loadedPath == path }?.let { return@withLock it }
        runCatching { engine?.close() }
        val created = Engine(EngineConfig(modelPath = path, backend = Backend.CPU(), cacheDir = context.cacheDir.path))
        created.initialize()
        engine = created; loadedPath = path
        created
    }

    /** Streams the reply text as it grows. Each emission is the full text so far. */
    fun answer(context: Context, prompt: String): Flow<String> = flow {
        inUse.withLock {
            val conversation = ready(context).createConversation()
            try {
                val text = StringBuilder()
                conversation.sendMessageAsync(prompt).collect { part ->
                    text.append(part.toString())
                    emit(text.toString())
                }
            } finally { runCatching { conversation.close() } }
        }
    }.flowOn(Dispatchers.IO)

    private fun looksLikeModel(file: File): Boolean {
        if (file.length() < 1_000_000) return false
        val head = ByteArray(8)
        file.inputStream().use { it.read(head) }
        // .litertlm files begin with the "LITERTLM" magic; older .task bundles are zip archives.
        return String(head, Charsets.US_ASCII).startsWith("LITERTLM") || (head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte())
    }
}
