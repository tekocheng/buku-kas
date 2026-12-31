package id.kas.buku.util

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class PairedPrinter(
    val name: String,
    val address: String,
)

object EscPosEncoder {
    private val INIT = byteArrayOf(0x1B, 0x40)
    private val ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)
    private val FEED_LINES = byteArrayOf(0x1B, 0x64, 0x04)
    private val CUT_PARTIAL = byteArrayOf(0x1D, 0x56, 0x41, 0x10)

    fun encodeText(text: String, cutPaper: Boolean = false): ByteArray {
        val ascii = Formatters.sanitizeAscii(text)
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        val out = ByteArrayOutputStream()
        out.write(INIT)
        out.write(ALIGN_LEFT)
        out.write(ascii.toByteArray(Charsets.US_ASCII))
        out.write('\n'.code)
        out.write(FEED_LINES)
        if (cutPaper) {
            out.write(CUT_PARTIAL)
        }
        return out.toByteArray()
    }
}

object BluetoothThermalPrinter {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private const val CONNECT_TIMEOUT_MS = 8_000L
    private const val WRITE_TIMEOUT_MS = 15_000L

    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun listPairedDevices(context: Context): Result<List<PairedPrinter>> {
        if (!hasPermission(context)) {
            return Result.failure(SecurityException("Izin Bluetooth belum diberikan."))
        }
        val manager = context.getSystemService(BluetoothManager::class.java)
            ?: return Result.failure(IllegalStateException("Bluetooth tidak tersedia di perangkat ini."))
        val adapter = manager.adapter
            ?: return Result.failure(IllegalStateException("Bluetooth tidak tersedia di perangkat ini."))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Aktifkan Bluetooth terlebih dahulu."))
        }
        return runCatching {
            adapter.bondedDevices.orEmpty()
                .map { device ->
                    PairedPrinter(
                        name = device.name?.takeIf { it.isNotBlank() } ?: device.address,
                        address = device.address,
                    )
                }
                .sortedBy { it.name.lowercase() }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun printText(
        context: Context,
        printerAddress: String,
        receiptText: String,
        cutPaper: Boolean = false,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (printerAddress.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Printer thermal belum dipilih di Pengaturan."))
        }
        if (!hasPermission(context)) {
            return@withContext Result.failure(SecurityException("Izin Bluetooth belum diberikan."))
        }
        val manager = context.getSystemService(BluetoothManager::class.java)
            ?: return@withContext Result.failure(IllegalStateException("Bluetooth tidak tersedia di perangkat ini."))
        val adapter = manager.adapter
            ?: return@withContext Result.failure(IllegalStateException("Bluetooth tidak tersedia di perangkat ini."))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("Aktifkan Bluetooth terlebih dahulu."))
        }

        val payload = EscPosEncoder.encodeText(receiptText, cutPaper = cutPaper)
        val socket = try {
            val device = adapter.getRemoteDevice(printerAddress)
            device.createRfcommSocketToServiceRecord(SPP_UUID)
        } catch (_: IllegalArgumentException) {
            return@withContext Result.failure(IllegalStateException("Alamat printer tidak valid."))
        } catch (e: SecurityException) {
            return@withContext Result.failure(e)
        } catch (_: IOException) {
            return@withContext Result.failure(IOException("Gagal membuka koneksi ke printer."))
        }

        val timedOut = AtomicBoolean(false)
        try {
            runCatching { adapter.cancelDiscovery() }
            coroutineScope {
                val connectWatchdog = launch {
                    delay(CONNECT_TIMEOUT_MS)
                    timedOut.set(true)
                    runCatching { socket.close() }
                }
                try {
                    socket.connect()
                } finally {
                    connectWatchdog.cancel()
                }

                val writeWatchdog = launch {
                    delay(WRITE_TIMEOUT_MS)
                    timedOut.set(true)
                    runCatching { socket.close() }
                }
                try {
                    socket.outputStream.use { out ->
                        out.write(payload)
                        out.flush()
                    }
                } finally {
                    writeWatchdog.cancel()
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val message = if (timedOut.get()) {
                "Koneksi printer melebihi batas waktu. Pastikan printer menyala dan dekat dengan HP."
            } else {
                "Gagal mencetak. Pastikan printer menyala dan dekat dengan HP."
            }
            Result.failure(IOException(message, e))
        } finally {
            runCatching { socket.close() }
        }
    }
}
