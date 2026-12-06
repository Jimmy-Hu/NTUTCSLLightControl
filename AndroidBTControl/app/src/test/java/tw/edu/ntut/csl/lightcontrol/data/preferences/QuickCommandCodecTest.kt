package tw.edu.ntut.csl.lightcontrol.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Test
import tw.edu.ntut.csl.lightcontrol.model.QuickCommand
import tw.edu.ntut.csl.lightcontrol.model.UserSettings

class QuickCommandCodecTest {

    @Test
    fun `encode and decode round-trips special characters and Traditional Chinese labels`() {
        val original = listOf(
            QuickCommand(id = "cmd_1", label = "全亮模式\t100%", payload = "bright100\\ok"),
            QuickCommand(id = "cmd_2", label = "關閉電源", payload = "powerof"),
        )
        val encoded = QuickCommandCodec.encode(original)
        val decoded = QuickCommandCodec.decode(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `decode returns defaults on null and empty list on blank string`() {
        assertEquals(UserSettings.defaultQuickCommands(), QuickCommandCodec.decode(null))
        assertEquals(emptyList<QuickCommand>(), QuickCommandCodec.decode(""))
    }
}
