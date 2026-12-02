package tw.edu.ntut.csl.lightcontrol.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import tw.edu.ntut.csl.lightcontrol.model.BtDeviceUiModel
import tw.edu.ntut.csl.lightcontrol.model.LineEnding
import tw.edu.ntut.csl.lightcontrol.model.LogDisplayMode
import tw.edu.ntut.csl.lightcontrol.model.QuickCommand
import tw.edu.ntut.csl.lightcontrol.model.ThemeMode
import tw.edu.ntut.csl.lightcontrol.model.UserSettings

private val Context.cslDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "csl_light_control_prefs",
)

interface PreferencesRepository {
    val settings: Flow<UserSettings>
    suspend fun setPowerCommands(powerOn: String, powerOff: String)
    suspend fun saveQuickCommand(id: String?, label: String, payload: String)
    suspend fun deleteQuickCommand(id: String)
    suspend fun resetQuickCommandsToDefault()
    suspend fun setLineEnding(lineEnding: LineEnding)
    suspend fun setAutoSendOnConnect(enabled: Boolean, payload: String? = null)
    suspend fun setAllowInsecureRfcommFallback(enabled: Boolean)
    suspend fun setDemoModeEnabled(enabled: Boolean)
    suspend fun setLogDisplayMode(mode: LogDisplayMode)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun recordLastConnectedDevice(device: BtDeviceUiModel)
}

internal object QuickCommandCodec {
    fun encode(commands: List<QuickCommand>): String {
        return commands.joinToString(separator = "\n") { cmd ->
            listOf(escape(cmd.id), escape(cmd.label), escape(cmd.payload)).joinToString("\t")
        }
    }

    fun decode(serialized: String?): List<QuickCommand> {
        if (serialized == null) return UserSettings.defaultQuickCommands()
        if (serialized.isEmpty()) return emptyList()
        return serialized.split('\n').mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size != 3) {
                null
            } else {
                QuickCommand(
                    id = unescape(parts[0]),
                    label = unescape(parts[1]),
                    payload = unescape(parts[2]),
                )
            }
        }
    }

    private fun escape(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    private fun unescape(encoded: String): String = buildString(encoded.length) {
        var i = 0
        while (i < encoded.length) {
            val ch = encoded[i]
            if (ch == '\\' && i + 1 < encoded.length) {
                when (val next = encoded[i + 1]) {
                    '\\' -> append('\\')
                    't' -> append('\t')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    else -> append(next)
                }
                i += 2
            } else {
                append(ch)
                i++
            }
        }
    }
}

class DataStorePreferencesRepository(
    private val context: Context,
) : PreferencesRepository {

    private object Keys {
        val POWER_ON = stringPreferencesKey("power_on_payload")
        val POWER_OFF = stringPreferencesKey("power_off_payload")
        val QUICK_COMMANDS = stringPreferencesKey("quick_commands_v1")
        val LINE_ENDING = stringPreferencesKey("line_ending")
        val AUTO_SEND_ENABLED = booleanPreferencesKey("auto_send_on_connect")
        val AUTO_SEND_PAYLOAD = stringPreferencesKey("auto_send_payload")
        val INSECURE_RFCOMM = booleanPreferencesKey("allow_insecure_rfcomm")
        val DEMO_MODE = booleanPreferencesKey("demo_mode_enabled")
        val LOG_DISPLAY_MODE = stringPreferencesKey("log_display_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_DEVICE_ADDRESS = stringPreferencesKey("last_device_address")
        val LAST_DEVICE_NAME = stringPreferencesKey("last_device_name")
        val LAST_DEVICE_SIMULATED = booleanPreferencesKey("last_device_simulated")
    }

    override val settings: Flow<UserSettings> = context.cslDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserSettings(
                powerOnPayload = prefs[Keys.POWER_ON] ?: UserSettings.DEFAULT_POWER_ON,
                powerOffPayload = prefs[Keys.POWER_OFF] ?: UserSettings.DEFAULT_POWER_OFF,
                quickCommands = QuickCommandCodec.decode(prefs[Keys.QUICK_COMMANDS]),
                lineEnding = prefs[Keys.LINE_ENDING]
                    ?.let { runCatching { LineEnding.valueOf(it) }.getOrNull() }
                    ?: LineEnding.LF,
                autoSendOnConnect = prefs[Keys.AUTO_SEND_ENABLED] ?: false,
                autoSendPayload = prefs[Keys.AUTO_SEND_PAYLOAD] ?: UserSettings.DEFAULT_POWER_OFF,
                allowInsecureRfcommFallback = prefs[Keys.INSECURE_RFCOMM] ?: true,
                demoModeEnabled = prefs[Keys.DEMO_MODE] ?: false,
                logDisplayMode = prefs[Keys.LOG_DISPLAY_MODE]
                    ?.let { runCatching { LogDisplayMode.valueOf(it) }.getOrNull() }
                    ?: LogDisplayMode.ASCII_BRACKET,
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.SYSTEM,
                lastConnectedAddress = prefs[Keys.LAST_DEVICE_ADDRESS],
                lastConnectedName = prefs[Keys.LAST_DEVICE_NAME],
                lastConnectedSimulated = prefs[Keys.LAST_DEVICE_SIMULATED] ?: false,
            )
        }

    override suspend fun setPowerCommands(powerOn: String, powerOff: String) {
        context.cslDataStore.edit { prefs ->
            prefs[Keys.POWER_ON] = powerOn
            prefs[Keys.POWER_OFF] = powerOff
        }
    }

    override suspend fun saveQuickCommand(id: String?, label: String, payload: String) {
        val trimmedLabel = label.trim()
        if (trimmedLabel.isEmpty() || payload.isEmpty()) return
        context.cslDataStore.edit { prefs ->
            val current = QuickCommandCodec.decode(prefs[Keys.QUICK_COMMANDS]).toMutableList()
            if (id != null) {
                val idx = current.indexOfFirst { it.id == id }
                if (idx >= 0) {
                    current[idx] = QuickCommand(id = id, label = trimmedLabel, payload = payload)
                } else {
                    current.add(QuickCommand(id = id, label = trimmedLabel, payload = payload))
                }
            } else {
                current.add(
                    QuickCommand(
                        id = UUID.randomUUID().toString(),
                        label = trimmedLabel,
                        payload = payload,
                    ),
                )
            }
            prefs[Keys.QUICK_COMMANDS] = QuickCommandCodec.encode(current)
        }
    }

    override suspend fun deleteQuickCommand(id: String) {
        context.cslDataStore.edit { prefs ->
            val filtered = QuickCommandCodec.decode(prefs[Keys.QUICK_COMMANDS])
                .filterNot { it.id == id }
            prefs[Keys.QUICK_COMMANDS] = QuickCommandCodec.encode(filtered)
        }
    }

    override suspend fun resetQuickCommandsToDefault() {
        context.cslDataStore.edit { prefs ->
            prefs[Keys.POWER_ON] = UserSettings.DEFAULT_POWER_ON
            prefs[Keys.POWER_OFF] = UserSettings.DEFAULT_POWER_OFF
            prefs[Keys.QUICK_COMMANDS] = QuickCommandCodec.encode(UserSettings.defaultQuickCommands())
        }
    }

    override suspend fun setLineEnding(lineEnding: LineEnding) {
        context.cslDataStore.edit { prefs ->
            prefs[Keys.LINE_ENDING] = lineEnding.name
        }
    }

    override suspend fun setAutoSendOnConnect(enabled: Boolean, payload: String?) {
        context.cslDataStore.edit { prefs ->
            prefs[Keys.AUTO_SEND_ENABLED] = enabled
            if (payload != null) {
                prefs[Keys.AUTO_SEND_PAYLOAD] = payload
            }
        }
    }

    override suspend fun setAllowInsecureRfcommFallback(enabled: Boolean) {
        context.cslDataStore.edit { prefs ->
            prefs[Keys.INSECURE_RFCOMM] = enabled
        }
    }

    override suspend fun setDemoModeEnabled(enabled: Boolean) {
        context.cslDataStore.edit { prefs ->
            prefs[Keys.DEMO_MODE] = enabled
        }
    }

    override suspend fun setLogDisplayMode(mode: LogDisplayMode) {
        context.cslDataStore.edit { prefs ->
            prefs[Keys.LOG_DISPLAY_MODE] = mode.name
        }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.cslDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    override suspend fun recordLastConnectedDevice(device: BtDeviceUiModel) {
        context.cslDataStore.edit { prefs ->
            prefs[Keys.LAST_DEVICE_ADDRESS] = device.address
            prefs[Keys.LAST_DEVICE_NAME] = device.name
            prefs[Keys.LAST_DEVICE_SIMULATED] = device.isSimulated
        }
    }
}

/**
 * Pure in-memory implementation used for fast JVM unit tests and Compose Previews.
 */
class InMemoryPreferencesRepository(
    initial: UserSettings = UserSettings(),
) : PreferencesRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<UserSettings> = state.asStateFlow()

    override suspend fun setPowerCommands(powerOn: String, powerOff: String) {
        state.update { it.copy(powerOnPayload = powerOn, powerOffPayload = powerOff) }
    }

    override suspend fun saveQuickCommand(id: String?, label: String, payload: String) {
        val trimmedLabel = label.trim()
        if (trimmedLabel.isEmpty() || payload.isEmpty()) return
        state.update { current ->
            val updated = current.quickCommands.toMutableList()
            if (id != null) {
                val idx = updated.indexOfFirst { it.id == id }
                if (idx >= 0) {
                    updated[idx] = QuickCommand(id = id, label = trimmedLabel, payload = payload)
                } else {
                    updated.add(QuickCommand(id = id, label = trimmedLabel, payload = payload))
                }
            } else {
                updated.add(
                    QuickCommand(
                        id = UUID.randomUUID().toString(),
                        label = trimmedLabel,
                        payload = payload,
                    ),
                )
            }
            current.copy(quickCommands = updated)
        }
    }

    override suspend fun deleteQuickCommand(id: String) {
        state.update { current ->
            current.copy(quickCommands = current.quickCommands.filterNot { it.id == id })
        }
    }

    override suspend fun resetQuickCommandsToDefault() {
        state.update {
            it.copy(
                powerOnPayload = UserSettings.DEFAULT_POWER_ON,
                powerOffPayload = UserSettings.DEFAULT_POWER_OFF,
                quickCommands = UserSettings.defaultQuickCommands(),
            )
        }
    }

    override suspend fun setLineEnding(lineEnding: LineEnding) {
        state.update { it.copy(lineEnding = lineEnding) }
    }

    override suspend fun setAutoSendOnConnect(enabled: Boolean, payload: String?) {
        state.update {
            it.copy(
                autoSendOnConnect = enabled,
                autoSendPayload = payload ?: it.autoSendPayload,
            )
        }
    }

    override suspend fun setAllowInsecureRfcommFallback(enabled: Boolean) {
        state.update { it.copy(allowInsecureRfcommFallback = enabled) }
    }

    override suspend fun setDemoModeEnabled(enabled: Boolean) {
        state.update { it.copy(demoModeEnabled = enabled) }
    }

    override suspend fun setLogDisplayMode(mode: LogDisplayMode) {
        state.update { it.copy(logDisplayMode = mode) }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        state.update { it.copy(themeMode = mode) }
    }

    override suspend fun recordLastConnectedDevice(device: BtDeviceUiModel) {
        state.update {
            it.copy(
                lastConnectedAddress = device.address,
                lastConnectedName = device.name,
                lastConnectedSimulated = device.isSimulated,
            )
        }
    }
}
