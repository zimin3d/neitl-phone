package com.neitl.phone.util

import com.neitl.phone.data.AudioRoute
import com.neitl.phone.data.CallState
import com.neitl.phone.ui.ThemeId
import com.neitl.phone.ui.ThemeManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallStateFormatterTest {

    @Test
    fun formatsLiveCallTimer() {
        assertEquals("00:00", CallStateFormatter.formatTimer(-1000L))
        assertEquals("00:00", CallStateFormatter.formatTimer(0L))
        assertEquals("00:09", CallStateFormatter.formatTimer(9_500L))
        assertEquals("01:23", CallStateFormatter.formatTimer(83_000L))
        assertEquals("1:02:05", CallStateFormatter.formatTimer(3_725_000L))
    }

    @Test
    fun formatsCallStateLabelsAndDisconnectCause() {
        assertEquals("ВХОДЯЩИЙ ЗВОНОК", CallStateFormatter.stateLabel(CallState.RINGING))
        assertEquals("НАБОР...", CallStateFormatter.stateLabel(CallState.DIALING))
        assertEquals("АКТИВЕН", CallStateFormatter.stateLabel(CallState.ACTIVE))
        assertEquals("НА УДЕРЖАНИИ", CallStateFormatter.stateLabel(CallState.HOLDING))
        assertEquals("ЗАВЕРШЁН", CallStateFormatter.stateLabel(CallState.DISCONNECTED))
        assertEquals("ЗАВЕРШЁН · занято", CallStateFormatter.stateLabel(CallState.DISCONNECTED, "занято"))
    }

    @Test
    fun formatsAudioRoutesAndValidatesDtmfChars() {
        assertEquals("[ТРУБКА]", CallStateFormatter.audioRouteBadge(AudioRoute.EARPIECE))
        assertEquals("[ДИНАМИК]", CallStateFormatter.audioRouteBadge(AudioRoute.SPEAKER))
        assertEquals("[BLUETOOTH]", CallStateFormatter.audioRouteBadge(AudioRoute.BLUETOOTH))
        assertEquals("[ГАРНИТУРА]", CallStateFormatter.audioRouteBadge(AudioRoute.WIRED_HEADSET))

        assertEquals("[ГРОМКАЯ ●]", CallStateFormatter.audioToggleLabel(AudioRoute.SPEAKER))
        assertEquals("[BT ●]", CallStateFormatter.audioToggleLabel(AudioRoute.BLUETOOTH))
        assertEquals("[ГРОМКАЯ]", CallStateFormatter.audioToggleLabel(AudioRoute.EARPIECE))

        assertTrue(CallStateFormatter.isValidDtmfChar('0'))
        assertTrue(CallStateFormatter.isValidDtmfChar('9'))
        assertTrue(CallStateFormatter.isValidDtmfChar('*'))
        assertTrue(CallStateFormatter.isValidDtmfChar('#'))
        assertFalse(CallStateFormatter.isValidDtmfChar('+'))
        assertFalse(CallStateFormatter.isValidDtmfChar('A'))
    }

    @Test
    fun resolvesAllTenNeitlThemes() {
        assertEquals(10, ThemeId.entries.size)
        assertEquals(ThemeId.OLED, ThemeId.fromId(null))
        assertEquals(ThemeId.OLED, ThemeId.fromId("unknown"))
        assertEquals(ThemeId.PAPER, ThemeId.fromId("paper"))

        for (id in ThemeId.entries) {
            val palette = ThemeManager.palette(id)
            assertEquals(id, palette.id)
            assertEquals(id == ThemeId.PAPER, palette.isLight)
        }
    }
}
