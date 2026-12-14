package com.invenfactu.posbridge.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Build
import com.invenfactu.posbridge.data.PrinterPreferences
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.concurrent.withLock

class BluetoothPrinterManager(
    context: Context,
    private val prefs: PrinterPreferences,
) {
    private val appContext = context.applicationContext
    private val lock = java.util.concurrent.locks.ReentrantLock()
    private val writeExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var socket: BluetoothSocket? = null

    private val adapter: BluetoothAdapter?
        get() {
            val manager = appContext.getSystemService(BluetoothManager::class.java)
            return manager?.adapter
        }

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun bondedPrinters(): List<BondedPrinter> {
        val adapter = adapter ?: return emptyList()
        return adapter.bondedDevices
            .orEmpty()
            .map { BondedPrinter(name = it.name ?: "Impresora", address = it.address) }
            .sortedBy { it.name.lowercase() }
    }

    fun selectedPrinter(): BondedPrinter? {
        val address = prefs.printerAddress ?: return null
        val name = prefs.printerName ?: "Impresora"
        return BondedPrinter(name = name, address = address)
    }

    fun selectPrinter(printer: BondedPrinter) {
        prefs.printerName = printer.name
        prefs.printerAddress = printer.address
        disconnect()
    }

    fun clearSelection() {
        prefs.clearPrinter()
        disconnect()
    }

    fun isConnected(): Boolean = lock.withLock { socket?.isConnected == true }

    @SuppressLint("MissingPermission")
    fun connect(): Result<BondedPrinter> = lock.withLock {
        val selected = selectedPrinter()
            ?: return Result.failure(IllegalStateException("Selecciona una impresora emparejada."))
        val adapter = adapter
            ?: return Result.failure(IllegalStateException("Bluetooth no disponible."))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Activa Bluetooth en el dispositivo."))
        }

        val current = socket
        if (current?.isConnected == true) {
            return Result.success(selected)
        }
        closeSocketLocked()

        val device = try {
            adapter.getRemoteDevice(selected.address)
        } catch (e: IllegalArgumentException) {
            return Result.failure(IllegalStateException("Dirección Bluetooth inválida.", e))
        }

        return try {
            val created = createSocket(device)
            adapter.cancelDiscovery()
            created.connect()
            socket = created
            Result.success(selected)
        } catch (e: IOException) {
            closeSocketLocked()
            Result.failure(IOException("No se pudo conectar a ${selected.name}: ${e.message}", e))
        }
    }

    fun disconnect() = lock.withLock { closeSocketLocked() }

    fun write(bytes: ByteArray): Result<Unit> {
        val connectResult = connect()
        if (connectResult.isFailure) {
            return Result.failure(connectResult.exceptionOrNull()!!)
        }

        return try {
            writeExecutor.submit<Unit> {
                lock.withLock {
                    val out = socket?.outputStream
                        ?: throw IOException("Socket de impresora no disponible.")
                    var offset = 0
                    while (offset < bytes.size) {
                        val len = minOf(CHUNK_SIZE, bytes.size - offset)
                        out.write(bytes, offset, len)
                        out.flush()
                        offset += len
                        Thread.sleep(20)
                    }
                }
            }.get()
            Result.success(Unit)
        } catch (e: Exception) {
            disconnect()
            Result.failure(IOException("Error al enviar datos a la impresora: ${e.message}", e))
        }
    }

    @SuppressLint("MissingPermission")
    private fun createSocket(device: BluetoothDevice): BluetoothSocket {
        return try {
            device.createRfcommSocketToServiceRecord(SPP_UUID)
        } catch (e: IOException) {
            // Fallback used by some cheap Chinese thermal printers.
            val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            method.invoke(device, 1) as BluetoothSocket
        }
    }

    private fun closeSocketLocked() {
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        socket = null
    }

    data class BondedPrinter(
        val name: String,
        val address: String,
    )

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val CHUNK_SIZE = 100

        fun needsRuntimeBluetoothPermissions(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }
}
