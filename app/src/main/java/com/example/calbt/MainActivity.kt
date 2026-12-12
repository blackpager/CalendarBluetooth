package com.example.calbt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { App() }
            }
        }
    }
}

private val btPermission: String? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else null

@SuppressLint("MissingPermission")
@Composable
private fun App() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    var hasCal by remember { mutableStateOf(granted(Manifest.permission.READ_CALENDAR)) }
    var calendars by remember { mutableStateOf(emptyList<CalendarInfo>()) }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    var events by remember { mutableStateOf(emptyList<CalEvent>()) }
    var icsFile by remember { mutableStateOf<File?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showDevices by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf(emptyList<BluetoothDevice>()) }

    val calPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCal = it }
    val btPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { devices = BluetoothSender.pairedDevices(ctx); showDevices = true }
        else status = "Bluetooth permission denied."
    }

    LaunchedEffect(hasCal) {
        if (hasCal) {
            calendars = withContext(Dispatchers.IO) { CalendarReader.calendars(ctx) }
            // Default: local (on-device) calendars if there are any, otherwise everything.
            selected = calendars.filter { it.isLocal }.map { it.id }.toSet()
                .ifEmpty { calendars.map { it.id }.toSet() }
        }
    }

    fun collect() {
        busy = true
        scope.launch {
            try {
                val (evs, file) = withContext(Dispatchers.IO) {
                    val evs = CalendarReader.events(ctx, selected)
                    val ics = IcsWriter.write(evs, calendars.associateBy { it.id })
                    evs to BluetoothSender.saveIcs(ctx, ics)
                }
                events = evs; icsFile = file
                status = "Collected ${evs.size} events (${file.length() / 1024} KB .ics)."
            } catch (e: Exception) {
                status = "Error reading calendar: ${e.message}"
            } finally { busy = false }
        }
    }

    fun openDevicePicker() {
        if (!BluetoothSender.isBluetoothOn(ctx)) { status = "Turn Bluetooth on first."; return }
        if (btPermission != null && !granted(btPermission)) btPerm.launch(btPermission)
        else { devices = BluetoothSender.pairedDevices(ctx); showDevices = true }
    }

    fun sendRfcomm(d: BluetoothDevice) {
        val file = icsFile ?: return
        showDevices = false
        busy = true
        status = "Connecting to ${d.name ?: d.address}…"
        scope.launch {
            status = try {
                withContext(Dispatchers.IO) { BluetoothSender.sendOverRfcomm(ctx, d, file.readBytes()) }
                "Sent ${events.size} events to ${d.name ?: d.address}."
            } catch (e: Exception) {
                "Send failed: ${e.message}. The other device must be running an RFCOMM/SPP receiver."
            } finally { busy = false }
        }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Calendar → Bluetooth", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        if (!hasCal) {
            Text("This app needs permission to read your calendars.")
            Button(onClick = { calPerm.launch(Manifest.permission.READ_CALENDAR) }) { Text("Grant calendar access") }
            return@Column
        }

        Text("Calendars", style = MaterialTheme.typography.titleMedium)
        Column(Modifier.heightIn(max = 220.dp)) {
            LazyColumn {
                items(calendars, key = { it.id }) { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            selected = if (c.id in selected) selected - c.id else selected + c.id
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = c.id in selected, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(c.name)
                            Text(
                                if (c.isLocal) "Local (on this phone)" else c.accountName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        if (calendars.isEmpty()) Text("No calendars found on this phone.")

        Button(onClick = ::collect, enabled = !busy && selected.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text("Collect events")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { icsFile?.let { BluetoothSender.sendFileViaSystemBluetooth(ctx, it) } },
                enabled = !busy && icsFile != null, modifier = Modifier.weight(1f),
            ) { Text("Send file (Bluetooth)") }
            OutlinedButton(
                onClick = ::openDevicePicker,
                enabled = !busy && icsFile != null, modifier = Modifier.weight(1f),
            ) { Text("Send raw (RFCOMM)") }
        }

        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)

        if (events.isNotEmpty()) {
            HorizontalDivider()
            val df = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
            LazyColumn(Modifier.weight(1f)) {
                items(events, key = { it.id }) { e ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(e.title.ifBlank { "(no title)" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            df.format(Date(e.start)) + (if (e.rrule != null) "  ↻ repeats" else ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showDevices) {
        AlertDialog(
            onDismissRequest = { showDevices = false },
            title = { Text("Paired devices") },
            text = {
                if (devices.isEmpty()) Text("No paired devices. Pair one in Android Bluetooth settings first.")
                else LazyColumn {
                    items(devices, key = { it.address }) { d ->
                        Column(Modifier.fillMaxWidth().clickable { sendRfcomm(d) }.padding(vertical = 10.dp)) {
                            Text(d.name ?: "Unknown")
                            Text(d.address, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDevices = false }) { Text("Cancel") } },
        )
    }
}
