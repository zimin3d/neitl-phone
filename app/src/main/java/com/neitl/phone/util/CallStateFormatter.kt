package com.neitl.phone.util

import com.neitl.phone.data.AudioRoute
import com.neitl.phone.data.CallState
import java.util.Locale

object CallStateFormatter {

    /**
     * Formats elapsed call seconds as MM:SS or H:MM:SS for the live in-call timer.
     */
    fun formatTimer(elapsedMillis: Long): String {
        val totalSec = (elapsedMillis / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    /**
     * Returns a compact Russian monospace status string for the given call state.
     */
    fun stateLabel(state: CallState, disconnectCause: String = ""): String = when (state) {
        CallState.IDLE -> "ОЖИДАНИЕ"
        CallState.RINGING -> "ВХОДЯЩИЙ ЗВОНОК"
        CallState.DIALING -> "НАБОР..."
        CallState.CONNECTING -> "СОЕДИНЕНИЕ..."
        CallState.ACTIVE -> "АКТИВЕН"
        CallState.HOLDING -> "НА УДЕРЖАНИИ"
        CallState.DISCONNECTING -> "ЗАВЕРШЕНИЕ..."
        CallState.DISCONNECTED -> if (disconnectCause.isNotBlank()) "ЗАВЕРШЁН · $disconnectCause" else "ЗАВЕРШЁН"
    }

    /**
     * Compact audio route badge label for the in-call header.
     */
    fun audioRouteBadge(route: AudioRoute): String = when (route) {
        AudioRoute.EARPIECE -> "[ТРУБКА]"
        AudioRoute.SPEAKER -> "[ДИНАМИК]"
        AudioRoute.BLUETOOTH -> "[BLUETOOTH]"
        AudioRoute.WIRED_HEADSET -> "[ГАРНИТУРА]"
    }

    /**
     * Compact speaker/audio toggle button label.
     */
    fun audioToggleLabel(route: AudioRoute): String = when (route) {
        AudioRoute.SPEAKER -> "[ГРОМКАЯ ●]"
        AudioRoute.BLUETOOTH -> "[BT ●]"
        AudioRoute.WIRED_HEADSET -> "[ГАРНИТУРА]"
        AudioRoute.EARPIECE -> "[ГРОМКАЯ]"
    }

    /**
     * Returns true if [ch] is a valid standard DTMF keypad character (0-9, *, #).
     */
    fun isValidDtmfChar(ch: Char): Boolean = ch in '0'..'9' || ch == '*' || ch == '#'
}
