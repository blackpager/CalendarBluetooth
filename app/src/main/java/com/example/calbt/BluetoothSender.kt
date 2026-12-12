package com.example.calbt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

object BluetoothSender {

    /** Standard Serial Port Profile UUID — what most RFCOMM receivers (PCs, microcontrollers, apps) listen on. */
    val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun saveIcs(ctx: Context, ics: String): File {
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        return File(dir, "calendar-events.ics").apply { writeText(ics) }
    }

    fun uriFor(ctx: Context, file: File): Uri =
        FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)

    /**
     * Option 1 – Bluetooth file transfer (OBEX Object Push), handled by the system Bluetooth app.
     * Works with phones, tablets and computers that accept Bluetooth files. Falls back to the
     * share sheet if the phone's Bluetooth app has a non-standard package name.
     */
    fun sendFileViaSystemBluetooth(ctx: Context, file: File) {
        val uri = uriFor(ctx, file)
        val base = Intent(Intent.ACTION_SEND).apply {
            type = "text/calendar"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            ctx.startActivity(Intent(base).setPackage("com.android.bluetooth"))
        } catch (_: ActivityNotFoundException) {
            ctx.startActivity(Intent.createChooser(base, "Send via Bluetooth"))
        }
    }

    @SuppressLint("MissingPermission") // caller checks BLUETOOTH_CONNECT
    fun pairedDevices(ctx: Context): List<BluetoothDevice> {
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()
        return adapter.bondedDevices.orEmpty().sortedBy { it.name ?: it.address }
    }

    fun isBluetoothOn(ctx: Context): Boolean =
        ctx.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

    /**
     * Option 2 – send the raw .ics bytes over an RFCOMM (SPP) socket to a paired device that is
     * listening on [SPP_UUID]. Framing: an ASCII header line "CALBT <byteCount>\n", then the bytes.
     * Blocking — call from a background thread.
     */
    @SuppressLint("MissingPermission")
    fun sendOverRfcomm(ctx: Context, device: BluetoothDevice, payload: ByteArray) {
        ctx.getSystemService(BluetoothManager::class.java)?.adapter?.cancelDiscovery()
        val socket = try {
            device.createRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
        } catch (e: Exception) {
            // Some devices only accept an insecure (unauthenticated) connection.
            device.createInsecureRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
        }
        socket.use { s ->
            val out = s.outputStream
            out.write("CALBT ${payload.size}\n".toByteArray())
            out.write(payload)
            out.flush()
            Thread.sleep(500) // give the receiver time to drain before closing
        }
    }
}
