package tw.edu.ntut.csl.lightcontrol.ui.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import tw.edu.ntut.csl.lightcontrol.R
import tw.edu.ntut.csl.lightcontrol.model.AppLanguage
import tw.edu.ntut.csl.lightcontrol.model.BondStatus
import tw.edu.ntut.csl.lightcontrol.model.BtDeviceUiModel
import tw.edu.ntut.csl.lightcontrol.model.ConnectionState
import tw.edu.ntut.csl.lightcontrol.model.LineEnding
import tw.edu.ntut.csl.lightcontrol.model.ThemeMode
import tw.edu.ntut.csl.lightcontrol.ui.LightControlUiState
import tw.edu.ntut.csl.lightcontrol.ui.components.AppIcons

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevicesSettingsScreen(
    uiState: LightControlUiState,
    onToggleDemoMode: (Boolean) -> Unit,
    onConnectDemoDevice: () -> Unit,
    onConnectDevice: (BtDeviceUiModel) -> Unit,
    onDisconnect: () -> Unit,
    onPairDevice: (String) -> Unit,
    onRefreshPaired: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onOpenSystemBluetoothSettings: () -> Unit,
    onRequestConnectPermissions: () -> Unit,
    onSetLineEnding: (LineEnding) -> Unit,
    onSetAutoSendOnConnect: (enabled: Boolean, payload: String?) -> Unit,
    onSetAllowInsecureRfcomm: (Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeAddress = (uiState.connectionState as? ConnectionState.Connected)?.device?.address
    val connectingAddress = (uiState.connectionState as? ConnectionState.Connecting)?.device?.address
    val demoDeviceName = stringResource(R.string.demo_device_name)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Hardware-Free Demo Mode Card
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.section_demo_device),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.setting_demo_mode_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.setting_demo_mode_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.settings.demoModeEnabled,
                        onCheckedChange = onToggleDemoMode,
                        modifier = Modifier.testTag("switch_demo_mode"),
                    )
                }

                if (uiState.settings.demoModeEnabled) {
                    HorizontalDivider()
                    val isDemoConnected = activeAddress == BtDeviceUiModel.SIMULATED_MAC_ADDRESS
                    DeviceRowItem(
                        device = BtDeviceUiModel(
                            name = demoDeviceName,
                            address = BtDeviceUiModel.SIMULATED_MAC_ADDRESS,
                            bondStatus = BondStatus.BONDED,
                            isSimulated = true,
                        ),
                        isConnected = isDemoConnected,
                        isConnecting = connectingAddress == BtDeviceUiModel.SIMULATED_MAC_ADDRESS,
                        onPrimaryAction = {
                            if (isDemoConnected) {
                                onDisconnect()
                            } else {
                                onConnectDemoDevice()
                            }
                        },
                        onPairAction = null,
                    )
                }
            }
        }

        // 2. Paired Bluetooth Classic Devices
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.section_paired_devices),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onRefreshPaired,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_refresh))
                    }
                }

                OutlinedButton(
                    onClick = onOpenSystemBluetoothSettings,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = AppIcons.Bluetooth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_system_bt_settings))
                }

                when {
                    !uiState.isHardwareSupported -> {
                        Text(
                            text = stringResource(R.string.bt_unsupported_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    !uiState.hasConnectPermission -> {
                        Text(
                            text = stringResource(R.string.perm_required_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = onRequestConnectPermissions) {
                            Text(stringResource(R.string.action_grant_permissions))
                        }
                    }
                    uiState.pairedDevices.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.empty_paired_devices),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> {
                        uiState.pairedDevices.forEachIndexed { idx, device ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            val connected = activeAddress == device.address
                            DeviceRowItem(
                                device = device,
                                isConnected = connected,
                                isConnecting = connectingAddress == device.address,
                                onPrimaryAction = {
                                    if (connected) onDisconnect() else onConnectDevice(device)
                                },
                                onPairAction = null,
                            )
                        }
                    }
                }
            }
        }

        // 3. Nearby Bluetooth Classic Discovery
        if (uiState.isHardwareSupported) {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.section_nearby_devices),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (uiState.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(onClick = onStopScan) {
                                Text(stringResource(R.string.action_stop_scan))
                            }
                        } else {
                            FilledTonalButton(onClick = onStartScan) {
                                Text(stringResource(R.string.action_start_scan))
                            }
                        }
                    }

                    if (uiState.discoveredDevices.isEmpty()) {
                        Text(
                            text = stringResource(R.string.empty_discovered_devices),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        uiState.discoveredDevices.forEachIndexed { idx, device ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            val connected = activeAddress == device.address
                            DeviceRowItem(
                                device = device,
                                isConnected = connected,
                                isConnecting = connectingAddress == device.address,
                                onPrimaryAction = {
                                    if (connected) onDisconnect() else onConnectDevice(device)
                                },
                                onPairAction = if (device.bondStatus == BondStatus.NONE) {
                                    { onPairDevice(device.address) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
        }

        // 4. Protocol & Connection Settings
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
        ) {
            var autoPayloadDraft by rememberSaveable(uiState.settings.autoSendPayload) {
                mutableStateOf(uiState.settings.autoSendPayload)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.section_protocol_settings),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                Text(
                    text = stringResource(R.string.setting_line_ending),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = uiState.settings.lineEnding == LineEnding.LF,
                        onClick = { onSetLineEnding(LineEnding.LF) },
                        label = { Text(stringResource(R.string.line_ending_lf)) },
                    )
                    FilterChip(
                        selected = uiState.settings.lineEnding == LineEnding.CRLF,
                        onClick = { onSetLineEnding(LineEnding.CRLF) },
                        label = { Text(stringResource(R.string.line_ending_crlf)) },
                    )
                    FilterChip(
                        selected = uiState.settings.lineEnding == LineEnding.CR,
                        onClick = { onSetLineEnding(LineEnding.CR) },
                        label = { Text(stringResource(R.string.line_ending_cr)) },
                    )
                    FilterChip(
                        selected = uiState.settings.lineEnding == LineEnding.NONE,
                        onClick = { onSetLineEnding(LineEnding.NONE) },
                        label = { Text(stringResource(R.string.line_ending_none)) },
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.setting_auto_send_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.setting_auto_send_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.settings.autoSendOnConnect,
                        onCheckedChange = { enabled ->
                            onSetAutoSendOnConnect(enabled, autoPayloadDraft)
                        },
                    )
                }

                if (uiState.settings.autoSendOnConnect) {
                    OutlinedTextField(
                        value = autoPayloadDraft,
                        onValueChange = { updated ->
                            autoPayloadDraft = updated
                            onSetAutoSendOnConnect(true, updated)
                        },
                        label = { Text(stringResource(R.string.setting_auto_send_payload)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.setting_insecure_rfcomm_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.setting_insecure_rfcomm_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.settings.allowInsecureRfcommFallback,
                        onCheckedChange = onSetAllowInsecureRfcomm,
                    )
                }
            }
        }

        // 5. Appearance & App Language Settings
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
        ) {
            val activeLocaleTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            val selectedLanguage = when {
                activeLocaleTags.startsWith("zh", ignoreCase = true) -> AppLanguage.TRADITIONAL_CHINESE
                activeLocaleTags.startsWith("en", ignoreCase = true) -> AppLanguage.ENGLISH
                else -> AppLanguage.SYSTEM
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.section_appearance_language),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                Text(
                    text = stringResource(R.string.setting_theme),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = uiState.settings.themeMode == ThemeMode.SYSTEM,
                        onClick = { onSetThemeMode(ThemeMode.SYSTEM) },
                        label = { Text(stringResource(R.string.theme_system)) },
                    )
                    FilterChip(
                        selected = uiState.settings.themeMode == ThemeMode.LIGHT,
                        onClick = { onSetThemeMode(ThemeMode.LIGHT) },
                        label = { Text(stringResource(R.string.theme_light)) },
                    )
                    FilterChip(
                        selected = uiState.settings.themeMode == ThemeMode.DARK,
                        onClick = { onSetThemeMode(ThemeMode.DARK) },
                        label = { Text(stringResource(R.string.theme_dark)) },
                    )
                }

                HorizontalDivider()

                Text(
                    text = stringResource(R.string.setting_language),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = selectedLanguage == AppLanguage.SYSTEM,
                        onClick = {
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
                        },
                        label = { Text(stringResource(R.string.lang_system)) },
                    )
                    FilterChip(
                        selected = selectedLanguage == AppLanguage.ENGLISH,
                        onClick = {
                            AppCompatDelegate.setApplicationLocales(
                                LocaleListCompat.forLanguageTags(AppLanguage.ENGLISH.languageTag),
                            )
                        },
                        label = { Text(stringResource(R.string.lang_english)) },
                    )
                    FilterChip(
                        selected = selectedLanguage == AppLanguage.TRADITIONAL_CHINESE,
                        onClick = {
                            AppCompatDelegate.setApplicationLocales(
                                LocaleListCompat.forLanguageTags(AppLanguage.TRADITIONAL_CHINESE.languageTag),
                            )
                        },
                        label = { Text(stringResource(R.string.lang_traditional_chinese)) },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun DeviceRowItem(
    device: BtDeviceUiModel,
    isConnected: Boolean,
    isConnecting: Boolean,
    onPrimaryAction: () -> Unit,
    onPairAction: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = device.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            val bondLabel = when (device.bondStatus) {
                BondStatus.BONDED -> stringResource(R.string.device_bonded)
                BondStatus.BONDING -> stringResource(R.string.device_bonding)
                BondStatus.NONE -> stringResource(R.string.device_unbonded)
            }
            val rssiSuffix = device.rssi?.let { " • $it dBm" } ?: ""
            Text(
                text = "${device.address} • $bondLabel$rssiSuffix",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (onPairAction != null) {
            OutlinedButton(
                onClick = onPairAction,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.action_pair))
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        if (isConnected) {
            OutlinedButton(
                onClick = onPrimaryAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.action_disconnect))
            }
        } else {
            FilledTonalButton(
                onClick = onPrimaryAction,
                enabled = !isConnecting,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.action_connect))
            }
        }
    }
}
