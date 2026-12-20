package tw.edu.ntut.csl.lightcontrol.data.repository

import java.io.IOException
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tw.edu.ntut.csl.lightcontrol.data.bluetooth.BluetoothDeviceController
import tw.edu.ntut.csl.lightcontrol.data.bluetooth.SerialSession
import tw.edu.ntut.csl.lightcontrol.data.bluetooth.SimulatedHc06Session
import tw.edu.ntut.csl.lightcontrol.data.preferences.PreferencesRepository
import tw.edu.ntut.csl.lightcontrol.model.BondStatus
import tw.edu.ntut.csl.lightcontrol.model.BtDeviceUiModel
import tw.edu.ntut.csl.lightcontrol.model.ConnectionState
import tw.edu.ntut.csl.lightcontrol.model.LogDirection
import tw.edu.ntut.csl.lightcontrol.model.SerialLogEntry
import tw.edu.ntut.csl.lightcontrol.protocol.PayloadFormatter

class LightControllerRepository(
    private val bluetoothController: BluetoothDeviceController,
    private val preferencesRepository: PreferencesRepository,
    private val externalScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val simulatedSessionFactory: () -> SerialSession = { SimulatedHc06Session() },
    private val maxLogEntries: Int = 500,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {

    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

    private val sessionMutex = Mutex()
    private val nextEntryId = AtomicLong(1L)
    private val intentionalDisconnect = AtomicBoolean(false)

    private var activeSession: SerialSession? = null
    private var activeDevice: BtDeviceUiModel? = null
    private var rxCollectorJob: Job? = null
    private var connectJob: Job? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _serialLog = MutableStateFlow<List<SerialLogEntry>>(emptyList())
    val serialLog: StateFlow<List<SerialLogEntry>> = _serialLog.asStateFlow()

    private val _totalRxBytes = MutableStateFlow(0L)
    val totalRxBytes: StateFlow<Long> = _totalRxBytes.asStateFlow()

    private val _totalTxBytes = MutableStateFlow(0L)
    val totalTxBytes: StateFlow<Long> = _totalTxBytes.asStateFlow()

    val isHardwareSupported: Boolean get() = bluetoothController.isHardwareSupported
    val isAdapterEnabled: StateFlow<Boolean> get() = bluetoothController.isAdapterEnabled
    val isScanning: StateFlow<Boolean> get() = bluetoothController.isScanning
    val pairedDevices: StateFlow<List<BtDeviceUiModel>> get() = bluetoothController.pairedDevices
    val discoveredDevices: StateFlow<List<BtDeviceUiModel>> get() = bluetoothController.discoveredDevices

    fun hasConnectPermission(): Boolean = bluetoothController.hasConnectPermission()
    fun hasScanPermission(): Boolean = bluetoothController.hasScanPermission()
    fun refreshDevices() = bluetoothController.refreshAdapterAndDevices()
    fun startScan(): Boolean = bluetoothController.startScan()
    fun stopScan() = bluetoothController.stopScan()
    fun initiatePairing(address: String): Boolean = bluetoothController.initiatePairing(address)

    fun connect(device: BtDeviceUiModel) {
        connectJob?.cancel()
        connectJob = externalScope.launch(ioDispatcher) {
            connectInternal(device)
        }
    }

    suspend fun connectInternal(device: BtDeviceUiModel) {
        sessionMutex.withLock {
            closeCurrentSessionLocked()
            intentionalDisconnect.set(false)
            _connectionState.value = ConnectionState.Connecting(device)
            appendSystemLog("Connecting to ${device.name} (${device.address})")
        }

        val currentSettings = preferencesRepository.settings.first()
        val session = try {
            if (device.isSimulated) {
                simulatedSessionFactory()
            } else {
                bluetoothController.openRfcommSession(
                    device = device,
                    allowInsecureFallback = currentSettings.allowInsecureRfcommFallback,
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val message = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
            sessionMutex.withLock {
                _connectionState.value = ConnectionState.Error(device, message)
                appendSystemLog("Connection failed: $message")
            }
            return
        }

        sessionMutex.withLock {
            activeSession = session
            activeDevice = device
            _connectionState.value = ConnectionState.Connected(device)
            appendSystemLog("Connected to ${device.name}")
            rxCollectorJob = externalScope.launch(ioDispatcher) {
                collectIncomingStream(device, session)
            }
        }

        preferencesRepository.recordLastConnectedDevice(device)

        if (currentSettings.autoSendOnConnect && currentSettings.autoSendPayload.isNotEmpty()) {
            sendCommandSuspend(currentSettings.autoSendPayload)
        }
    }

    private suspend fun collectIncomingStream(
        device: BtDeviceUiModel,
        session: SerialSession,
    ) {
        try {
            session.incomingBytes.collect { chunk ->
                if (chunk.isNotEmpty()) {
                    _totalRxBytes.update { it + chunk.size }
                    appendDataLog(LogDirection.RX, chunk)
                }
            }
            // Stream ended without throwing
            if (!intentionalDisconnect.get()) {
                sessionMutex.withLock {
                    if (activeSession === session) {
                        closeCurrentSessionLocked()
                        _connectionState.value = ConnectionState.Disconnected
                        appendSystemLog("Remote device closed connection")
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ioe: IOException) {
            if (!intentionalDisconnect.get()) {
                val msg = ioe.message?.takeIf { it.isNotBlank() } ?: "Connection lost"
                sessionMutex.withLock {
                    if (activeSession === session) {
                        closeCurrentSessionLocked()
                        _connectionState.value = ConnectionState.Error(device, msg)
                        appendSystemLog("Connection lost: $msg")
                    }
                }
            }
        }
    }

    fun sendCommand(payload: String) {
        externalScope.launch(ioDispatcher) {
            sendCommandSuspend(payload)
        }
    }

    suspend fun sendCommandSuspend(payload: String): Boolean {
        val session = sessionMutex.withLock { activeSession } ?: return false
        val device = sessionMutex.withLock { activeDevice }
        val settings = preferencesRepository.settings.first()
        val encoded = PayloadFormatter.encodeCommand(payload, settings.lineEnding)
        if (encoded.isEmpty()) return false

        return try {
            session.write(encoded)
            _totalTxBytes.update { it + encoded.size }
            appendDataLog(LogDirection.TX, encoded)
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (ioe: IOException) {
            val msg = ioe.message?.takeIf { it.isNotBlank() } ?: "Write failed"
            sessionMutex.withLock {
                if (activeSession === session) {
                    closeCurrentSessionLocked()
                    _connectionState.value = ConnectionState.Error(device, msg)
                    appendSystemLog("Write error: $msg")
                }
            }
            false
        }
    }

    fun disconnect() {
        connectJob?.cancel()
        externalScope.launch(ioDispatcher) {
            disconnectSuspend()
        }
    }

    suspend fun disconnectSuspend() {
        sessionMutex.withLock {
            val hadSession = activeSession != null || _connectionState.value !is ConnectionState.Disconnected
            intentionalDisconnect.set(true)
            closeCurrentSessionLocked()
            _connectionState.value = ConnectionState.Disconnected
            if (hadSession) {
                appendSystemLog("Disconnected")
            }
        }
    }

    fun reconnectLastDevice(simulatedFallbackName: String) {
        externalScope.launch(ioDispatcher) {
            val settings = preferencesRepository.settings.first()
            val address = settings.lastConnectedAddress ?: return@launch
            if (settings.lastConnectedSimulated) {
                if (!settings.demoModeEnabled) {
                    preferencesRepository.setDemoModeEnabled(true)
                }
                connectInternal(
                    BtDeviceUiModel(
                        name = settings.lastConnectedName ?: simulatedFallbackName,
                        address = BtDeviceUiModel.SIMULATED_MAC_ADDRESS,
                        bondStatus = BondStatus.BONDED,
                        isSimulated = true,
                    ),
                )
            } else {
                val matched = pairedDevices.value.firstOrNull { it.address == address }
                    ?: BtDeviceUiModel(
                        name = settings.lastConnectedName ?: address,
                        address = address,
                        bondStatus = BondStatus.BONDED,
                        isSimulated = false,
                    )
                connectInternal(matched)
            }
        }
    }

    fun clearLog() {
        _serialLog.value = emptyList()
        _totalRxBytes.value = 0L
        _totalTxBytes.value = 0L
    }

    private fun closeCurrentSessionLocked() {
        rxCollectorJob?.cancel()
        rxCollectorJob = null
        runCatching { activeSession?.close() }
        activeSession = null
        activeDevice = null
    }

    private fun appendDataLog(direction: LogDirection, bytes: ByteArray) {
        val now = clockMillis()
        val entry = SerialLogEntry(
            id = nextEntryId.getAndIncrement(),
            timestampMillis = now,
            formattedTime = timeFormatter.format(Instant.ofEpochMilli(now)),
            direction = direction,
            bytes = bytes,
            systemMessage = null,
        )
        pushEntry(entry)
    }

    private fun appendSystemLog(message: String) {
        val now = clockMillis()
        val entry = SerialLogEntry(
            id = nextEntryId.getAndIncrement(),
            timestampMillis = now,
            formattedTime = timeFormatter.format(Instant.ofEpochMilli(now)),
            direction = LogDirection.SYS,
            bytes = message.toByteArray(StandardCharsets.UTF_8),
            systemMessage = message,
        )
        pushEntry(entry)
    }

    private fun pushEntry(entry: SerialLogEntry) {
        _serialLog.update { existing ->
            if (existing.size >= maxLogEntries) {
                existing.drop(existing.size - maxLogEntries + 1) + entry
            } else {
                existing + entry
            }
        }
    }
}
