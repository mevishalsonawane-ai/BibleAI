package org.bibleai

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import android.content.pm.PackageManager
import android.provider.Settings
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.KeyPair

@SuppressLint("MissingPermission")
@Composable
fun ChatNearbyUi(group: MembershipCode, who: ChatMember, keys: KeyPair, close: () -> Unit, refresh: () -> Unit) {
    val context = LocalContext.current
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    val scope = rememberCoroutineScope()
    var allowed by remember { mutableStateOf(Build.VERSION.SDK_INT < 31 ||
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) }
    var transfer by remember { mutableStateOf<NearbyChat?>(null) }
    var info by remember { mutableStateOf("Pair both phones in Android Bluetooth settings. Open the same group on each phone.") }
    var devices by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    DisposableEffect(Unit) { onDispose { transfer?.close() } }
    fun start(address: String?) {
        val active = NearbyChat()
        transfer = active; devices = false
        info = if (address == null) "Waiting for a nearby group member…" else "Connecting and checking group membership…"
        scope.launch {
            try {
                val name = withContext(Dispatchers.IO) {
                    val bluetooth = requireNotNull(adapter)
                    ChatHistory(context).use { active.exchange(bluetooth,address?.let { id -> bluetooth.getRemoteDevice(id) },group,who,keys,it) }
                }
                info = "Exchange complete with $name."
            } catch (_: Exception) { info = "Exchange stopped. Check Bluetooth, group membership and the other phone’s Receive screen, then retry." }
            finally { transfer = null; refresh() }
        }
    }
    AlertDialog(onDismissRequest = { transfer?.close(); close() }, title = { Text("Nearby group exchange") },
        text = { Column {
            Text(if (adapter == null) "Bluetooth is unavailable on this device." else info)
            if (adapter != null && transfer == null) {
                if (!allowed && Build.VERSION.SDK_INT >= 31) Button(onClick = { permission.launch(Manifest.permission.BLUETOOTH_CONNECT) }) { Text("Allow nearby devices") }
                else {
                    TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) { Text("Bluetooth settings") }
                    if (adapter.isEnabled) {
                        Button(onClick = { start(null) }) { Text("Receive connection") }
                        OutlinedButton(onClick = { devices = true }) { Text("Connect to paired phone") }
                    }
                }
            }
        } }, confirmButton = { TextButton(onClick = { transfer?.close(); close() }) { Text(if (transfer == null) "Done" else "Cancel exchange") } })
    if (devices && allowed && adapter != null) {
        val paired = adapter.bondedDevices.sortedBy { it.name ?: it.address }
        if (paired.isEmpty()) { info = "No paired phones. Pair both devices in Bluetooth settings first."; devices = false }
        else {
            val labels = paired.map { "${it.name ?: "Device"} · ${it.address.takeLast(5)}" }
            OptionSheet("Paired devices", mapOf("" to labels), { devices = false }) { label -> start(paired[labels.indexOf(label)].address) }
        }
    }
}
