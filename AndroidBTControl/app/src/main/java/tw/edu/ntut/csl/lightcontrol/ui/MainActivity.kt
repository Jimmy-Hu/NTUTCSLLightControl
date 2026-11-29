package tw.edu.ntut.csl.lightcontrol.ui

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tw.edu.ntut.csl.lightcontrol.LightControlApp
import tw.edu.ntut.csl.lightcontrol.R
import tw.edu.ntut.csl.lightcontrol.data.bluetooth.BluetoothPermissionHelper
import tw.edu.ntut.csl.lightcontrol.model.DashboardTab
import tw.edu.ntut.csl.lightcontrol.ui.components.AppIcons
import tw.edu.ntut.csl.lightcontrol.ui.components.BrandHeader
import tw.edu.ntut.csl.lightcontrol.ui.components.ConnectionStatusBanner
import tw.edu.ntut.csl.lightcontrol.ui.screens.ControlScreen
import tw.edu.ntut.csl.lightcontrol.ui.screens.DevicesSettingsScreen
import tw.edu.ntut.csl.lightcontrol.ui.screens.TerminalScreen
import tw.edu.ntut.csl.lightcontrol.ui.theme.CslLightControlTheme

class MainActivity : AppCompatActivity() {

    private val viewModel: LightControlViewModel by viewModels {
        val app = application as LightControlApp
        LightControlViewModel.provideFactory(
            repository = app.lightControllerRepository,
            preferencesRepository = app.preferencesRepository,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            CslLightControlTheme(themeMode = uiState.settings.themeMode) {
                LightControlDashboard(viewModel = viewModel, uiState = uiState)
            }
        }
    }
}

@Composable
fun LightControlDashboard(
    viewModel: LightControlViewModel,
    uiState: LightControlUiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val demoDeviceName = stringResource(R.string.demo_device_name)

    val connectPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.onPermissionsUpdated()
    }

    val scanPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        viewModel.onPermissionsUpdated()
        if (grants.values.all { it }) {
            viewModel.startScan()
        }
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshDevices()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onPermissionsUpdated()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requestConnectPermissions = {
        val perms = BluetoothPermissionHelper.requiredConnectPermissions()
        if (perms.isNotEmpty()) {
            connectPermissionsLauncher.launch(perms.toTypedArray())
        } else {
            viewModel.onPermissionsUpdated()
        }
    }

    val requestScanOrStart = {
        val perms = BluetoothPermissionHelper.requiredScanPermissions()
        if (!viewModel.uiState.value.hasScanPermission && perms.isNotEmpty()) {
            scanPermissionsLauncher.launch(perms.toTypedArray())
        } else {
            viewModel.startScan()
            Unit
        }
    }

    val requestEnableBluetooth = {
        if (uiState.hasConnectPermission) {
            runCatching {
                enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }
        } else {
            requestConnectPermissions()
        }
        Unit
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = uiState.selectedTab == DashboardTab.CONTROL,
                    onClick = { viewModel.selectTab(DashboardTab.CONTROL) },
                    icon = { Icon(AppIcons.Lightbulb, contentDescription = null) },
                    label = { Text(stringResource(R.string.tab_control)) },
                    modifier = Modifier.testTag("nav_tab_control"),
                )
                NavigationBarItem(
                    selected = uiState.selectedTab == DashboardTab.TERMINAL,
                    onClick = { viewModel.selectTab(DashboardTab.TERMINAL) },
                    icon = { Icon(AppIcons.Terminal, contentDescription = null) },
                    label = { Text(stringResource(R.string.tab_terminal)) },
                    modifier = Modifier.testTag("nav_tab_terminal"),
                )
                NavigationBarItem(
                    selected = uiState.selectedTab == DashboardTab.DEVICES_SETTINGS,
                    onClick = { viewModel.selectTab(DashboardTab.DEVICES_SETTINGS) },
                    icon = { Icon(AppIcons.Bluetooth, contentDescription = null) },
                    label = { Text(stringResource(R.string.tab_devices_settings)) },
                    modifier = Modifier.testTag("nav_tab_devices_settings"),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            BrandHeader()
            ConnectionStatusBanner(
                connectionState = uiState.connectionState,
                canQuickReconnect = uiState.canQuickReconnect,
                onDisconnect = viewModel::disconnect,
                onQuickReconnect = { viewModel.reconnectLastDevice(demoDeviceName) },
                onSelectDevice = { viewModel.selectTab(DashboardTab.DEVICES_SETTINGS) },
            )

            when (uiState.selectedTab) {
                DashboardTab.CONTROL -> ControlScreen(
                    uiState = uiState,
                    onSendCommand = viewModel::sendCommand,
                    onRequestConnectPermissions = requestConnectPermissions,
                    onRequestEnableBluetooth = requestEnableBluetooth,
                    onConnectDemoDevice = { viewModel.connectSimulatedDevice(demoDeviceName) },
                    onOpenTerminalTab = { viewModel.selectTab(DashboardTab.TERMINAL) },
                    onUpdatePowerCommands = viewModel::setPowerCommands,
                    onSaveQuickCommand = viewModel::saveQuickCommand,
                    onDeleteQuickCommand = viewModel::deleteQuickCommand,
                    onResetQuickCommands = viewModel::resetQuickCommands,
                    modifier = Modifier.weight(1f),
                )
                DashboardTab.TERMINAL -> TerminalScreen(
                    uiState = uiState,
                    onSelectDisplayMode = viewModel::setLogDisplayMode,
                    onSelectFilter = viewModel::setLogFilter,
                    onToggleAutoScroll = viewModel::setAutoScrollTerminal,
                    onClearLog = viewModel::clearLog,
                    onSendCommand = viewModel::sendCommand,
                    modifier = Modifier.weight(1f),
                )
                DashboardTab.DEVICES_SETTINGS -> DevicesSettingsScreen(
                    uiState = uiState,
                    onToggleDemoMode = viewModel::setDemoModeEnabled,
                    onConnectDemoDevice = { viewModel.connectSimulatedDevice(demoDeviceName) },
                    onConnectDevice = viewModel::connectToDevice,
                    onDisconnect = viewModel::disconnect,
                    onPairDevice = viewModel::pairDevice,
                    onRefreshPaired = viewModel::refreshDevices,
                    onStartScan = requestScanOrStart,
                    onStopScan = viewModel::stopScan,
                    onOpenSystemBluetoothSettings = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                        }
                    },
                    onRequestConnectPermissions = requestConnectPermissions,
                    onSetLineEnding = viewModel::setLineEnding,
                    onSetAutoSendOnConnect = viewModel::setAutoSendOnConnect,
                    onSetAllowInsecureRfcomm = viewModel::setAllowInsecureRfcommFallback,
                    onSetThemeMode = viewModel::setThemeMode,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
