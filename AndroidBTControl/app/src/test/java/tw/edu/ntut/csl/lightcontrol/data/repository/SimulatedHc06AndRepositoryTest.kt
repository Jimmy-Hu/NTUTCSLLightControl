package tw.edu.ntut.csl.lightcontrol.data.repository

import java.io.IOException
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.edu.ntut.csl.lightcontrol.data.bluetooth.BluetoothDeviceController
import tw.edu.ntut.csl.lightcontrol.data.bluetooth.SerialSession
import tw.edu.ntut.csl.lightcontrol.data.bluetooth.SimulatedHc06Session
import tw.edu.ntut.csl.lightcontrol.data.preferences.InMemoryPreferencesRepository
import tw.edu.ntut.csl.lightcontrol.model.BondStatus
import tw.edu.ntut.csl.lightcontrol.model.BtDeviceUiModel
import tw.edu.ntut.csl.lightcontrol.model.ConnectionState
import tw.edu.ntut.csl.lightcontrol.model.LogDirection
import tw.edu.ntut.csl.lightcontrol.model.UserSettings

class FakeBluetoothDeviceController(
    var nextSessionFactory: () -> SerialSession = { SimulatedHc06Session(responseDelayMs = 0L) },
) : BluetoothDeviceController {
    override val isHardwareSupported: Boolean = true
    override val isAdapterEnabled: StateFlow<Boolean> = MutableStateFlow(true)
    override val isScanning: StateFlow<Boolean> = MutableStateFlow(false)
    override val pairedDevices: StateFlow<List<BtDeviceUiModel>> = MutableStateFlow(emptyList())
    override val discoveredDevices: StateFlow<List<BtDeviceUiModel>> = MutableStateFlow(emptyList())

    override fun hasConnectPermission(): Boolean = true
    override fun hasScanPermission(): Boolean = true
    override fun refreshAdapterAndDevices() = Unit
    override fun startScan(): Boolean = true
    override fun stopScan() = Unit
    override fun initiatePairing(address: String): Boolean = true

    override suspend fun openRfcommSession(
        device: BtDeviceUiModel,
        allowInsecureFallback: Boolean,
    ): SerialSession = nextSessionFactory()

    override fun release() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class SimulatedHc06AndRepositoryTest {

    private val demoDevice = BtDeviceUiModel(
        name = "HC-06 Sim",
        address = BtDeviceUiModel.SIMULATED_MAC_ADDRESS,
        bondStatus = BondStatus.BONDED,
        isSimulated = true,
    )

    @Test
    fun `connect and send poweron and legacy powerof updates simulator and records TX RX logs`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val simSession = SimulatedHc06Session(responseDelayMs = 0L)
        val prefs = InMemoryPreferencesRepository()
        val repo = LightControllerRepository(
            bluetoothController = FakeBluetoothDeviceController(),
            preferencesRepository = prefs,
            externalScope = backgroundScope,
            ioDispatcher = dispatcher,
            simulatedSessionFactory = { simSession },
        )

        repo.connectInternal(demoDevice)
        assertTrue(repo.connectionState.value is ConnectionState.Connected)
        assertEquals(demoDevice.address, prefs.settings.first().lastConnectedAddress)

        assertTrue(repo.sendCommandSuspend("poweron"))
        assertTrue(simSession.isLightPoweredOn)

        // Legacy single-'f' command from 2017 Arduino Due sketch
        assertTrue(repo.sendCommandSuspend("powerof"))
        assertFalse(simSession.isLightPoweredOn)

        val rxPayloads = repo.serialLog.value
            .filter { it.direction == LogDirection.RX }
            .map { String(it.bytes, StandardCharsets.UTF_8) }

        assertTrue(rxPayloads.any { it.contains("OK:LIGHT=ON") })
        assertTrue(rxPayloads.any { it.contains("OK:LIGHT=OFF") })
        assertEquals(16L, repo.totalTxBytes.value) // "poweron\n" (8) + "powerof\n" (8)

        repo.disconnectSuspend()
        assertEquals(ConnectionState.Disconnected, repo.connectionState.value)
    }

    @Test
    fun `autoSendOnConnect transmits configured payload immediately after connection`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val simSession = SimulatedHc06Session(responseDelayMs = 0L)
        val prefs = InMemoryPreferencesRepository(
            UserSettings(
                autoSendOnConnect = true,
                autoSendPayload = "powerof",
            ),
        )
        val repo = LightControllerRepository(
            bluetoothController = FakeBluetoothDeviceController(),
            preferencesRepository = prefs,
            externalScope = backgroundScope,
            ioDispatcher = dispatcher,
            simulatedSessionFactory = { simSession },
        )

        repo.connectInternal(demoDevice)

        val txPayloads = repo.serialLog.value
            .filter { it.direction == LogDirection.TX }
            .map { String(it.bytes, StandardCharsets.UTF_8) }
        assertEquals(listOf("powerof\n"), txPayloads)
    }

    @Test
    fun `bounded ring buffer evicts oldest entries instead of wiping all logs`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val simSession = SimulatedHc06Session(responseDelayMs = 0L)
        val repo = LightControllerRepository(
            bluetoothController = FakeBluetoothDeviceController(),
            preferencesRepository = InMemoryPreferencesRepository(),
            externalScope = backgroundScope,
            ioDispatcher = dispatcher,
            simulatedSessionFactory = { simSession },
            maxLogEntries = 5,
        )

        repo.connectInternal(demoDevice)
        repeat(6) { idx ->
            repo.sendCommandSuspend("cmd$idx")
        }

        assertEquals(5, repo.serialLog.value.size)
    }

    @Test
    fun `unexpected stream IOException closes session cleanly and sets Error state without infinite loop`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        var closedCalled = false
        val failingSession = object : SerialSession {
            override val incomingBytes: Flow<ByteArray> = flow {
                emit("HI".toByteArray(StandardCharsets.UTF_8))
                throw IOException("RFCOMM socket broken pipe")
            }

            override suspend fun write(bytes: ByteArray) = Unit
            override fun close() {
                closedCalled = true
            }
        }

        val fakeBt = FakeBluetoothDeviceController { failingSession }
        val repo = LightControllerRepository(
            bluetoothController = fakeBt,
            preferencesRepository = InMemoryPreferencesRepository(),
            externalScope = backgroundScope,
            ioDispatcher = dispatcher,
        )

        val realDevice = BtDeviceUiModel(
            name = "HC-06",
            address = "98:D3:31:FD:12:34",
            bondStatus = BondStatus.BONDED,
            isSimulated = false,
        )
        repo.connectInternal(realDevice)

        assertTrue(closedCalled)
        val state = repo.connectionState.value
        assertTrue(state is ConnectionState.Error)
        assertEquals("RFCOMM socket broken pipe", (state as ConnectionState.Error).message)
    }
}
