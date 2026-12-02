package com.neitl.phone.data

data class ContactEntry(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val number: String,
    val normalizedNumber: String,
    val starred: Boolean
)

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED,
    OTHER
}

data class CallLogEntry(
    val id: Long,
    val number: String,
    val cachedName: String,
    val direction: CallDirection,
    val timestampMillis: Long,
    val durationSec: Long
)

enum class CallState {
    IDLE,
    RINGING,
    DIALING,
    CONNECTING,
    ACTIVE,
    HOLDING,
    DISCONNECTING,
    DISCONNECTED
}

enum class AudioRoute {
    EARPIECE,
    SPEAKER,
    BLUETOOTH,
    WIRED_HEADSET
}

data class CallUiState(
    val hasCall: Boolean = false,
    val state: CallState = CallState.IDLE,
    val number: String = "",
    val callerDisplayName: String = "",
    val connectTimeMillis: Long = 0L,
    val isMuted: Boolean = false,
    val audioRoute: AudioRoute = AudioRoute.EARPIECE,
    val supportsBluetooth: Boolean = false,
    val canHold: Boolean = false,
    val disconnectCauseLabel: String = ""
)
