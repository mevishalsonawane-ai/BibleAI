package org.bibleai

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

@Composable
fun OfflineGroupsScreen() {
    val context = LocalContext.current.applicationContext
    val loaded = scriptureResult(context) {
        val storage = MembershipStorage(context)
        storage to storage.load()
    }
    val data = loaded?.getOrNull()
    if (data == null) {
        Text(if (loaded == null) "Opening groups…" else "The local group identity could not be opened.")
        return
    }
    val (storage, initial) = data
    var entries by remember(storage) { mutableStateOf(initial) }
    val ledger = remember(entries) { OfflineMembership(storage.keys, entries) }
    var selected by rememberSaveable { mutableStateOf("") }
    var dialog by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var wire by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    fun perform(action: () -> Unit) {
        try { action() } catch (e: Exception) {
            message = if (e is IllegalArgumentException || e is IllegalStateException)
                "Could not accept this code. Check the group, request and signing device."
                else "Could not process this group action on this device."
        }
    }
    fun show(code: MembershipCode) { wire = code.wire; dialog = "qr" }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { scan ->
        if (scan.originalIntent?.getBooleanExtra("MISSING_CAMERA_PERMISSION", false) == true) {
            message = "Allow camera access in Android settings to scan group codes."
        }
        scan.contents?.let { payload -> perform {
            val code = MembershipCode.parse(payload)
            when (code.kind) {
                MembershipKind.INVITE -> {
                    val known = ledger.groups.find { it.group == code.group }
                    if (known != null) {
                        require(known.id == code.id)
                        selected = known.group
                        message = "Group already on this device."
                    } else {
                        wire = code.wire; name = ""; dialog = "join"
                    }
                }
                MembershipKind.REQUEST -> {
                    ledger.review(code)
                    entries = storage.append(code)
                    selected = code.group
                    val prior = ledger.decision(code)
                    if (prior != null) show(prior) else { wire = code.wire; dialog = "review" }
                }
                MembershipKind.APPROVE, MembershipKind.REJECT -> {
                    ledger.acceptDecision(code)
                    entries = storage.append(code)
                    selected = code.group
                    message = if (code.kind == MembershipKind.APPROVE) "Membership approved." else "Request rejected."
                }
            }
        } }
    }
    Text("Offline groups", style = MaterialTheme.typography.headlineSmall)
    Text("Exchange codes in person. The group creator approves each member.", style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { name = ""; dialog = "create" }) { Text("Create group") }
        OutlinedButton(onClick = {
            scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false)
                .setBarcodeImageEnabled(false).setPrompt("Scan a Divine Harmony group code"))
        }) { Text("Scan group QR") }
    }
    if (ledger.groups.isEmpty()) Text("Create a group or scan an invite to request membership.")
    ledger.groups.forEach { group ->
        val admin = group.signer == ledger.self
        val requests = ledger.requests(group.group)
        Card(modifier = Modifier.fillMaxWidth(), onClick = { selected = if (selected == group.group) "" else group.group }) {
            Column(Modifier.padding(16.dp)) {
                Text(group.value, style = MaterialTheme.typography.titleLarge)
                if (admin) {
                    Text("Admin · ${requests.count { ledger.decision(it) == null }} pending")
                } else {
                    val outcome = requests.find { it.signer == ledger.self }?.let(ledger::decision)
                    Text(when (outcome?.kind) {
                        MembershipKind.APPROVE -> "Approved member"
                        MembershipKind.REJECT -> "Request rejected"
                        else -> "Awaiting admin decision"
                    })
                }
            }
        }
        if (selected == group.group) {
            val member = ChatMember.local(ledger, group)
            if (member != null) {
                Button(onClick = { dialog = "chat" }) { Text("Open group chat") }
                if (dialog == "chat") GroupChatScreen(group, member, storage.keys, requests.filter { ledger.decision(it)?.kind == MembershipKind.APPROVE }.map { it.value }) { dialog = "" }
            }
            if (admin) {
                OutlinedButton(onClick = { show(group) }) { Text("Show invite QR") }
                if (requests.isEmpty()) Text("Scan an applicant’s request QR to review it.")
                requests.forEach { request ->
                    val decision = ledger.decision(request)
                    TextButton(onClick = {
                        if (decision == null) { wire = request.wire; dialog = "review" } else show(decision)
                    }) { Text(when (decision?.kind) {
                        MembershipKind.APPROVE -> "${request.value} · Approved · Show decision"
                        MembershipKind.REJECT -> "${request.value} · Rejected · Show decision"
                        else -> "Review ${request.value}"
                    }) }
                }
            } else requests.filter { it.signer == ledger.self && ledger.decision(it) == null }.forEach {
                OutlinedButton(onClick = { show(it) }) { Text("Show my request QR") }
            }
        }
    }
    val code = remember(wire) { runCatching { MembershipCode.parse(wire) }.getOrNull() }
    when (dialog) {
        "create", "join" -> AlertDialog(onDismissRequest = { dialog = "" },
            title = { Text(if (dialog == "create") "Create offline group" else "Request to join ${code?.value.orEmpty()}") },
            text = { OutlinedTextField(name, { if (it.length <= 64) name = it }, singleLine = true,
                label = { Text(if (dialog == "create") "Group name" else "Your display name") }) },
            confirmButton = { Button(enabled = name.isNotBlank(), onClick = { perform {
                if (dialog == "create") {
                    val group = ledger.create(name); entries = storage.append(group); selected = group.group; show(group)
                } else if (code != null) {
                    val request = ledger.request(code, name)
                    entries = storage.append(code, request); selected = code.group; show(request)
                }
            } }) { Text(if (dialog == "create") "Create invite" else "Create request") } },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel") } })
        "review" -> if (code != null) AlertDialog(onDismissRequest = { dialog = "" },
            title = { Text("Verify ${code.value}") },
            text = { Text("Confirm the person and compare request code ${code.id.take(10)} with their screen before deciding.") },
            confirmButton = { Button(onClick = { perform {
                val decision = ledger.decide(code, true); entries = storage.append(decision); show(decision)
            } }) { Text("Approve") } },
            dismissButton = { TextButton(onClick = { perform {
                val decision = ledger.decide(code, false); entries = storage.append(decision); show(decision)
            } }) { Text("Reject") } })
        "qr" -> if (code != null) {
            val bitmap = remember(code.wire) {
                val matrix = QRCodeWriter().encode(code.wire, BarcodeFormat.QR_CODE, 600, 600)
                val pixels = IntArray(matrix.width * matrix.height) { i ->
                    if (matrix[i % matrix.width, i / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                }
                Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
            }
            AlertDialog(onDismissRequest = { dialog = "" }, title = { Text(when (code.kind) {
                MembershipKind.INVITE -> "Group invite"
                MembershipKind.REQUEST -> "Membership request"
                MembershipKind.APPROVE -> "Approved decision"
                MembershipKind.REJECT -> "Rejected decision"
            }) }, text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(bitmap, "Offline group exchange QR", Modifier.fillMaxWidth().aspectRatio(1f))
                Text(when (code.kind) {
                    MembershipKind.INVITE -> "Ask the applicant to scan this in Groups."
                    MembershipKind.REQUEST -> "Show this to the admin. Verification code: ${code.id.take(10)}"
                    else -> "Ask the applicant to scan this decision on the phone that created the request."
                })
            } }, confirmButton = { TextButton(onClick = { dialog = "" }) { Text("Done") } })
        }
    }
    if (message.isNotEmpty()) AlertDialog(onDismissRequest = { message = "" }, text = { Text(message) },
        confirmButton = { TextButton(onClick = { message = "" }) { Text("OK") } })
}
