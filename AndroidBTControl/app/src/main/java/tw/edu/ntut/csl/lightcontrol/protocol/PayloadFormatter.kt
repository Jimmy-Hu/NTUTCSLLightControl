package tw.edu.ntut.csl.lightcontrol.protocol

import java.nio.charset.StandardCharsets
import tw.edu.ntut.csl.lightcontrol.model.LineEnding
import tw.edu.ntut.csl.lightcontrol.model.LogDisplayMode

object PayloadFormatter {

    fun encodeCommand(payload: String, lineEnding: LineEnding): ByteArray {
        return (payload + lineEnding.sequence).toByteArray(StandardCharsets.UTF_8)
    }

    fun formatBytes(bytes: ByteArray, mode: LogDisplayMode): String {
        if (bytes.isEmpty()) return ""
        return when (mode) {
            LogDisplayMode.TEXT -> formatText(bytes)
            LogDisplayMode.ASCII_BRACKET -> formatAsciiBracket(bytes)
            LogDisplayMode.HEX -> formatHex(bytes)
        }
    }

    private fun formatText(bytes: ByteArray): String {
        val decoded = String(bytes, StandardCharsets.UTF_8)
        val trimmed = decoded
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trimEnd('\n')
        if (trimmed.isNotEmpty()) {
            return trimmed
        }
        // If payload consisted solely of line breaks, render escaped control symbols
        return buildString {
            for (b in bytes) {
                when (b.toInt() and 0xFF) {
                    0x0D -> append("\\r")
                    0x0A -> append("\\n")
                    else -> append("0x%02X".format(b.toInt() and 0xFF))
                }
            }
        }
    }

    /**
     * Formats every byte in the buffer as `[char] (code)` separated by commas, e.g. `[A] (65),[B] (66)`.
     * Fixes the legacy 2017 MainActivity bug where a loop overwrote the string instead of appending.
     */
    private fun formatAsciiBracket(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 10)
        bytes.forEachIndexed { index, byte ->
            if (index > 0) sb.append(',')
            val unsigned = byte.toInt() and 0xFF
            val symbol = when (unsigned) {
                0x0A -> "\\n"
                0x0D -> "\\r"
                0x09 -> "\\t"
                in 32..126 -> unsigned.toChar().toString()
                else -> "0x%02X".format(unsigned)
            }
            sb.append('[').append(symbol).append("] (").append(unsigned).append(')')
        }
        return sb.toString()
    }

    private fun formatHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 3)
        bytes.forEachIndexed { index, byte ->
            if (index > 0) sb.append(' ')
            sb.append("%02X".format(byte.toInt() and 0xFF))
        }
        return sb.toString()
    }
}
