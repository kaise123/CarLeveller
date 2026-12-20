package com.carleveller.sensor

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** Talks to a WitMotion BLE 5.0 sensor. Create it only once Bluetooth permission is granted. */
@SuppressLint("MissingPermission")
class BleSensorClient(
    private val context: Context,
    scope: CoroutineScope,
    private val address: String,
) : SensorClient {
    override val connection = MutableStateFlow(Connection.CONNECTING)
    override val samples = MutableSharedFlow<MotionSample>(extraBufferCapacity = 64)
    private val registers = MutableSharedFlow<RegisterBlock>(extraBufferCapacity = 16)

    @Volatile private var session: Session? = null

    private val job = scope.launch {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        var failures = 0
        while (true) {
            if (adapter?.isEnabled != true) {
                connection.value = Connection.BLUETOOTH_OFF
                delay(1000)
                continue
            }
            connection.value = if (failures == 0) Connection.CONNECTING else Connection.RECONNECTING
            failures = if (runSession(adapter)) 0 else failures + 1
            connection.value = Connection.RECONNECTING
            delay(BACKOFF_MS[failures.coerceAtMost(BACKOFF_MS.lastIndex)])
        }
    }

    /** Runs one connection to its end. Returns whether the sensor ever became ready. */
    private suspend fun runSession(adapter: BluetoothAdapter): Boolean {
        val s = Session()
        try {
            @Suppress("DEPRECATION") // The replacement only exists on the newest Android.
            s.gatt = adapter.getRemoteDevice(address)
                .connectGatt(context, false, s.callback, BluetoothDevice.TRANSPORT_LE) ?: return false
            if (withTimeoutOrNull(CONNECT_TIMEOUT_MS) { s.ready.await() } != true) return false
            session = s
            connection.value = Connection.CONNECTED
            s.closed.await()
            return true
        } catch (e: SecurityException) {
            Log.w(TAG, "Bluetooth permission was withdrawn", e)
            return false
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Invalid sensor address", e)
            return false
        } finally {
            session = null
            s.end()
            runCatching {
                s.gatt?.disconnect()
                s.gatt?.close()
            }
        }
    }

    override suspend fun send(command: ByteArray): Boolean = session?.write(command) ?: false

    override suspend fun read(register: Int, timeoutMs: Long): RegisterBlock? = withTimeoutOrNull(timeoutMs) {
        registers.onSubscription { send(WitProtocol.read(register)) }.first { it.start == register }
    }

    override suspend fun readRssi(): Int? = session?.readRssi()

    override fun close() = job.cancel()

    /** One GATT connection. Android allows a single operation at a time, so they are queued. */
    private inner class Session {
        @Volatile var gatt: BluetoothGatt? = null
        val ready = CompletableDeferred<Boolean>()
        val closed = CompletableDeferred<Unit>()
        private val operation = Mutex()
        @Volatile private var writeDone: CompletableDeferred<Boolean>? = null
        @Volatile private var rssiDone: CompletableDeferred<Int?>? = null
        @Volatile private var writeTarget: BluetoothGattCharacteristic? = null

        fun end() {
            ready.complete(false)
            closed.complete(Unit)
            writeDone?.complete(false)
            rssiDone?.complete(null)
        }

        suspend fun write(command: ByteArray): Boolean = operation.withLock {
            val g = gatt ?: return false
            val target = writeTarget ?: return false
            val done = CompletableDeferred<Boolean>()
            writeDone = done
            val type = if (target.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            }
            started { writeCharacteristic(g, target, command, type) } &&
                withTimeoutOrNull(OPERATION_TIMEOUT_MS) { done.await() } == true
        }

        suspend fun readRssi(): Int? = operation.withLock {
            val g = gatt ?: return null
            val done = CompletableDeferred<Int?>()
            rssiDone = done
            if (!started { g.readRemoteRssi() }) return null
            withTimeoutOrNull(OPERATION_TIMEOUT_MS) { done.await() }
        }

        private inline fun started(action: () -> Boolean) =
            try { action() } catch (_: SecurityException) { false }

        private fun fail(reason: String) {
            Log.w(TAG, reason)
            end()
        }

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                    if (!started { g.discoverServices() }) fail("Could not start service discovery")
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                    fail("Disconnected, status $status")
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                val characteristics = g.services.firstOrNull { it.uuid.isShort(SERVICE) }?.characteristics.orEmpty()
                val notify = characteristics.firstOrNull { it.uuid.isShort(NOTIFY) }
                val descriptor = notify?.getDescriptor(CLIENT_CONFIG)
                writeTarget = characteristics.firstOrNull { it.uuid.isShort(WRITE) }
                if (notify == null || descriptor == null || writeTarget == null) {
                    fail("Not a supported WitMotion sensor")
                } else if (!started { g.setCharacteristicNotification(notify, true) && enableNotifications(g, descriptor) }) {
                    fail("Could not enable notifications")
                }
            }

            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) ready.complete(true) else fail("Notifications refused, status $status")
            }

            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                writeDone?.complete(status == BluetoothGatt.GATT_SUCCESS)
            }

            override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
                rssiDone?.complete(rssi.takeIf { status == BluetoothGatt.GATT_SUCCESS })
            }

            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) =
                receive(value)

            @Deprecated("Called by Android 12 and older")
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
                @Suppress("DEPRECATION")
                c.value?.let { receive(it.copyOf()) }
            }
        }
    }

    private fun receive(data: ByteArray) {
        for (packet in WitProtocol.parse(data)) when (packet) {
            is WitPacket.Motion -> samples.tryEmit(packet.sample)
            is WitPacket.Registers -> registers.tryEmit(packet.block)
        }
    }

    private companion object {
        const val TAG = "BleSensorClient"
        const val CONNECT_TIMEOUT_MS = 15_000L
        const val OPERATION_TIMEOUT_MS = 2_000L
        val BACKOFF_MS = longArrayOf(1_000, 2_000, 5_000, 10_000)

        // WitMotion's UUIDs end in ...5f9a34fb, not the standard ...5f9b34fb, so only the
        // leading part is compared.
        const val SERVICE = 0xFFE5L
        const val NOTIFY = 0xFFE4L
        const val WRITE = 0xFFE9L
        val CLIENT_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        fun UUID.isShort(value: Long) = mostSignificantBits ushr 32 == value

        @SuppressLint("MissingPermission")
        fun writeCharacteristic(g: BluetoothGatt, c: BluetoothGattCharacteristic, data: ByteArray, type: Int): Boolean =
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeCharacteristic(c, data, type) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                run {
                    c.writeType = type
                    c.value = data
                    g.writeCharacteristic(c)
                }
            }

        @SuppressLint("MissingPermission")
        fun enableNotifications(g: BluetoothGatt, d: BluetoothGattDescriptor): Boolean {
            val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            return if (Build.VERSION.SDK_INT >= 33) {
                g.writeDescriptor(d, value) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                run {
                    d.value = value
                    g.writeDescriptor(d)
                }
            }
        }
    }
}
