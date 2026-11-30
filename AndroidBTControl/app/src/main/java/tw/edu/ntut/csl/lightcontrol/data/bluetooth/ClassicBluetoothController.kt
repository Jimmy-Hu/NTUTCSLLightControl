package tw.edu.ntut.csl.lightcontrol.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import tw.edu.ntut.csl.lightcontrol.R
import tw.edu.ntut.csl.lightcontrol.model.BondStatus
import tw.edu.ntut.csl.lightcontrol.model.BtDeviceUiModel

class ClassicBluetoothController(
    private val appContext: Context,
) : BluetoothDeviceController {

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(BluetoothManager::class.java)

    private val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    override val isHardwareSupported: Boolean =
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) &&
            adapter != null

    private val _isAdapterEnabled = MutableStateFlow(adapter?.isEnabled == true)
    override val isAdapterEnabled: StateFlow<Boolean> = _isAdapterEnabled.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    override val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _pairedDevices = MutableStateFlow<List<BtDeviceUiModel>>(emptyList())
    override val pairedDevices: StateFlow<List<BtDeviceUiModel>> = _pairedDevices.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<BtDeviceUiModel>>(emptyList())
    override val discoveredDevices: StateFlow<List<BtDeviceUiModel>> = _discoveredDevices.asStateFlow()

    private val receiverRegistered = AtomicBoolean(false)

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    _isAdapterEnabled.value = (state == BluetoothAdapter.STATE_ON)
                    if (state == BluetoothAdapter.STATE_ON) {
                        refreshAdapterAndDevices()
                    } else if (state == BluetoothAdapter.STATE_OFF) {
                        _isScanning.value = false
                        _pairedDevices.value = emptyList()
                        _discoveredDevices.value = emptyList()
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _isScanning.value = true
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isScanning.value = false
                }
                BluetoothDevice.ACTION_FOUND -> {
                    val device = IntentCompat.getParcelableExtra(
                        intent,
                        BluetoothDevice.EXTRA_DEVICE,
                        BluetoothDevice::class.java,
                    ) ?: return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }
                        ?.toInt()
                    onDeviceDiscovered(device, rssi)
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    refreshAdapterAndDevices()
                    val device = IntentCompat.getParcelableExtra(
                        intent,
                        BluetoothDevice.EXTRA_DEVICE,
                        BluetoothDevice::class.java,
                    )
                    if (device != null) {
                        onDeviceDiscovered(device, null)
                    }
                }
            }
        }
    }

    init {
        registerReceiverIfNeeded()
        refreshAdapterAndDevices()
    }

    private fun registerReceiverIfNeeded() {
        if (!isHardwareSupported) return
        if (receiverRegistered.compareAndSet(false, true)) {
            val filter = IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            }
            ContextCompat.registerReceiver(
                appContext,
                bluetoothReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
        }
    }

    override fun hasConnectPermission(): Boolean =
        BluetoothPermissionHelper.hasConnectPermission(appContext)

    override fun hasScanPermission(): Boolean =
        BluetoothPermissionHelper.hasScanPermission(appContext)

    @SuppressLint("MissingPermission")
    override fun refreshAdapterAndDevices() {
        val btAdapter = adapter
        if (!isHardwareSupported || btAdapter == null) {
            _isAdapterEnabled.value = false
            _pairedDevices.value = emptyList()
            return
        }
        _isAdapterEnabled.value = btAdapter.isEnabled
        if (!btAdapter.isEnabled || !hasConnectPermission()) {
            _pairedDevices.value = emptyList()
            return
        }
        val bonded = runCatching { btAdapter.bondedDevices.orEmpty() }
            .getOrDefault(emptySet())
            .map { it.toUiModel(rssi = null) }
            .sortedBy { it.name.lowercase() }
        _pairedDevices.value = bonded
    }

    @SuppressLint("MissingPermission")
    private fun onDeviceDiscovered(device: BluetoothDevice, rssi: Int?) {
        if (!hasConnectPermission()) return
        val model = runCatching { device.toUiModel(rssi = rssi) }.getOrNull() ?: return
        _discoveredDevices.update { current ->
            if (model.bondStatus == BondStatus.BONDED) {
                current.filterNot { it.address == model.address }
            } else {
                val existingIdx = current.indexOfFirst { it.address == model.address }
                if (existingIdx >= 0) {
                    current.toMutableList().also { list ->
                        val prev = list[existingIdx]
                        list[existingIdx] = model.copy(rssi = rssi ?: prev.rssi)
                    }
                } else {
                    current + model
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun startScan(): Boolean {
        val btAdapter = adapter ?: return false
        if (!btAdapter.isEnabled || !hasScanPermission() || !hasConnectPermission()) {
            return false
        }
        _discoveredDevices.value = emptyList()
        return runCatching {
            if (btAdapter.isDiscovering) {
                btAdapter.cancelDiscovery()
            }
            val started = btAdapter.startDiscovery()
            _isScanning.value = started
            started
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    override fun stopScan() {
        val btAdapter = adapter ?: return
        if (hasScanPermission()) {
            runCatching {
                if (btAdapter.isDiscovering) {
                    btAdapter.cancelDiscovery()
                }
            }
        }
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    override fun initiatePairing(address: String): Boolean {
        val btAdapter = adapter ?: return false
        if (!btAdapter.isEnabled || !hasConnectPermission()) return false
        stopScan()
        return runCatching {
            val remote = btAdapter.getRemoteDevice(address)
            remote.createBond()
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    override suspend fun openRfcommSession(
        device: BtDeviceUiModel,
        allowInsecureFallback: Boolean,
    ): SerialSession = withContext(Dispatchers.IO) {
        val btAdapter = adapter
            ?: throw IOException("Bluetooth hardware not available")
        if (!btAdapter.isEnabled) {
            throw IOException("Bluetooth adapter is disabled")
        }
        if (!hasConnectPermission()) {
            throw SecurityException("Missing BLUETOOTH_CONNECT permission")
        }

        // Cancel ongoing discovery before opening RFCOMM socket so connection handshake succeeds reliably
        if (hasScanPermission()) {
            runCatching {
                if (btAdapter.isDiscovering) {
                    btAdapter.cancelDiscovery()
                }
            }
            _isScanning.value = false
        }

        val remoteDevice = btAdapter.getRemoteDevice(device.address)
        var primarySocket: BluetoothSocket? = null
        try {
            primarySocket = remoteDevice.createRfcommSocketToServiceRecord(SPP_UUID)
            primarySocket.connect()
            return@withContext RfcommSerialSession(primarySocket)
        } catch (primaryError: IOException) {
            runCatching { primarySocket?.close() }
            if (!allowInsecureFallback) {
                throw primaryError
            }
            var fallbackSocket: BluetoothSocket? = null
            try {
                fallbackSocket = remoteDevice.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
                fallbackSocket.connect()
                return@withContext RfcommSerialSession(fallbackSocket)
            } catch (fallbackError: IOException) {
                runCatching { fallbackSocket?.close() }
                throw primaryError
            }
        }
    }

    override fun release() {
        stopScan()
        if (receiverRegistered.compareAndSet(true, false)) {
            runCatching { appContext.unregisterReceiver(bluetoothReceiver) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun BluetoothDevice.toUiModel(rssi: Int?): BtDeviceUiModel {
        val resolvedName = runCatching { name }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.device_unknown_name)
        val status = when (runCatching { bondState }.getOrDefault(BluetoothDevice.BOND_NONE)) {
            BluetoothDevice.BOND_BONDED -> BondStatus.BONDED
            BluetoothDevice.BOND_BONDING -> BondStatus.BONDING
            else -> BondStatus.NONE
        }
        return BtDeviceUiModel(
            name = resolvedName,
            address = address,
            bondStatus = status,
            isSimulated = false,
            rssi = rssi,
        )
    }
}

private class RfcommSerialSession(
    private val socket: BluetoothSocket,
) : SerialSession {

    private val closed = AtomicBoolean(false)
    private val inputStream = socket.inputStream
    private val outputStream = socket.outputStream

    override val incomingBytes: Flow<ByteArray> = flow {
        val buffer = ByteArray(1024)
        while (currentCoroutineContext().isActive && !closed.get()) {
            val bytesRead = try {
                inputStream.read(buffer)
            } catch (ioe: IOException) {
                if (closed.get()) {
                    break
                } else {
                    throw ioe
                }
            }
            if (bytesRead <= 0) {
                break
            }
            emit(buffer.copyOfRange(0, bytesRead))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) {
        if (closed.get()) {
            throw IOException("Bluetooth socket is closed")
        }
        outputStream.write(bytes)
        outputStream.flush()
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            runCatching { socket.close() }
        }
    }
}
