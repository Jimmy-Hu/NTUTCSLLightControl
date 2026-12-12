package tw.edu.ntut.csl.lightcontrol.model

enum class BondStatus {
    BONDED,
    BONDING,
    NONE,
}

data class BtDeviceUiModel(
    val name: String,
    val address: String,
    val bondStatus: BondStatus,
    val isSimulated: Boolean = false,
    val rssi: Int? = null,
) {
    companion object {
        const val SIMULATED_MAC_ADDRESS = "00:14:03:06:CS:L1"
    }
}

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val device: BtDeviceUiModel) : ConnectionState
    data class Connected(val device: BtDeviceUiModel) : ConnectionState
    data class Error(val device: BtDeviceUiModel?, val message: String) : ConnectionState
}

data class QuickCommand(
    val id: String,
    val label: String,
    val payload: String,
)

enum class LogDirection {
    TX,
    RX,
    SYS,
}

enum class LogFilter {
    ALL,
    RX,
    TX,
}

enum class LogDisplayMode {
    TEXT,
    ASCII_BRACKET,
    HEX,
}

enum class LineEnding(val sequence: String) {
    LF("\n"),
    CRLF("\r\n"),
    CR("\r"),
    NONE(""),
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class AppLanguage(val languageTag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    TRADITIONAL_CHINESE("zh-TW"),
}

enum class DashboardTab {
    CONTROL,
    TERMINAL,
    DEVICES_SETTINGS,
}

data class SerialLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val formattedTime: String,
    val direction: LogDirection,
    val bytes: ByteArray,
    val systemMessage: String? = null,
) {
    val byteCount: Int get() = bytes.size

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SerialLogEntry) return false
        return id == other.id &&
            timestampMillis == other.timestampMillis &&
            formattedTime == other.formattedTime &&
            direction == other.direction &&
            bytes.contentEquals(other.bytes) &&
            systemMessage == other.systemMessage
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + timestampMillis.hashCode()
        result = 31 * result + formattedTime.hashCode()
        result = 31 * result + direction.hashCode()
        result = 31 * result + bytes.contentHashCode()
        result = 31 * result + (systemMessage?.hashCode() ?: 0)
        return result
    }
}

data class UserSettings(
    val powerOnPayload: String = DEFAULT_POWER_ON,
    val powerOffPayload: String = DEFAULT_POWER_OFF,
    val quickCommands: List<QuickCommand> = defaultQuickCommands(),
    val lineEnding: LineEnding = LineEnding.LF,
    val autoSendOnConnect: Boolean = false,
    val autoSendPayload: String = DEFAULT_POWER_OFF,
    val allowInsecureRfcommFallback: Boolean = true,
    val demoModeEnabled: Boolean = false,
    val logDisplayMode: LogDisplayMode = LogDisplayMode.ASCII_BRACKET,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lastConnectedAddress: String? = null,
    val lastConnectedName: String? = null,
    val lastConnectedSimulated: Boolean = false,
) {
    companion object {
        const val DEFAULT_POWER_ON = "poweron"
        const val DEFAULT_POWER_OFF = "powerof"

        fun defaultQuickCommands(): List<QuickCommand> = listOf(
            QuickCommand(id = "preset_status", label = "Status", payload = "status"),
            QuickCommand(id = "preset_poweroff_2f", label = "PowerOff (2f)", payload = "poweroff"),
            QuickCommand(id = "preset_bright_high", label = "Bright 100%", payload = "bright100"),
            QuickCommand(id = "preset_bright_dim", label = "Bright 50%", payload = "bright50"),
        )
    }
}
