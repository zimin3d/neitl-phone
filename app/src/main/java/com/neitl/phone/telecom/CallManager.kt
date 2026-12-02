package com.neitl.phone.telecom

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.neitl.phone.data.AudioRoute
import com.neitl.phone.data.CallState
import com.neitl.phone.data.CallUiState
import com.neitl.phone.util.CallStateFormatter
import java.util.concurrent.CopyOnWriteArraySet

object CallManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<(CallUiState) -> Unit>()

    @Volatile
    private var service: InCallService? = null

    @Volatile
    private var activeCall: Call? = null

    @Volatile
    private var lastAudioState: CallAudioState? = null

    @Volatile
    private var fallbackConnectMillis: Long = 0L

    @Volatile
    private var currentState: CallUiState = CallUiState()

    fun getState(): CallUiState = currentState

    fun addListener(listener: (CallUiState) -> Unit) {
        listeners.add(listener)
        val snapshot = currentState
        mainHandler.post { listener(snapshot) }
    }

    fun removeListener(listener: (CallUiState) -> Unit) {
        listeners.remove(listener)
    }

    internal fun attachService(inCallService: InCallService) {
        service = inCallService
        @Suppress("DEPRECATION")
        lastAudioState = inCallService.callAudioState
        publishState()
    }

    internal fun detachService(inCallService: InCallService) {
        if (service === inCallService) {
            service = null
            activeCall = null
            lastAudioState = null
            fallbackConnectMillis = 0L
            updateAndNotify(CallUiState())
        }
    }

    internal fun onCallAdded(call: Call) {
        activeCall = call
        fallbackConnectMillis = 0L
        publishState()
    }

    internal fun onCallStateChanged(call: Call) {
        if (activeCall === call) {
            if (mapCallState(rawState(call)) == CallState.ACTIVE && fallbackConnectMillis == 0L) {
                fallbackConnectMillis = System.currentTimeMillis()
            }
            publishState()
        }
    }

    internal fun onCallDetailsChanged(call: Call) {
        if (activeCall === call) {
            publishState()
        }
    }

    internal fun onCallRemoved(call: Call, remainingCalls: List<Call>) {
        if (activeCall === call) {
            activeCall = remainingCalls.firstOrNull()
            if (activeCall == null) {
                fallbackConnectMillis = 0L
                val prev = currentState
                updateAndNotify(
                    prev.copy(
                        hasCall = false,
                        state = CallState.DISCONNECTED,
                        disconnectCauseLabel = disconnectLabel(call.details?.disconnectCause)
                    )
                )
                return
            }
        }
        publishState()
    }

    internal fun onAudioStateChanged(audioState: CallAudioState) {
        lastAudioState = audioState
        publishState()
    }

    fun answer() {
        val call = activeCall ?: return
        try {
            call.answer(VideoProfile.STATE_AUDIO_ONLY)
        } catch (_: Exception) {
        }
    }

    fun reject() {
        val call = activeCall ?: return
        try {
            if (mapCallState(rawState(call)) == CallState.RINGING) {
                call.reject(false, null)
            } else {
                call.disconnect()
            }
        } catch (_: Exception) {
        }
    }

    fun hangup() {
        val call = activeCall ?: return
        try {
            if (mapCallState(rawState(call)) == CallState.RINGING) {
                call.reject(false, null)
            } else {
                call.disconnect()
            }
        } catch (_: Exception) {
        }
    }

    fun toggleMute() {
        val svc = service ?: return
        @Suppress("DEPRECATION")
        val currentlyMuted = lastAudioState?.isMuted ?: svc.callAudioState?.isMuted ?: false
        try {
            svc.setMuted(!currentlyMuted)
        } catch (_: Exception) {
        }
    }

    fun toggleSpeakerOrCycleAudio() {
        val svc = service ?: return
        @Suppress("DEPRECATION")
        val audio = lastAudioState ?: svc.callAudioState
        val route = audio?.route ?: CallAudioState.ROUTE_EARPIECE
        val supported = audio?.supportedRouteMask ?: (CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER)
        val hasBt = (supported and CallAudioState.ROUTE_BLUETOOTH) != 0
        val hasWired = (supported and CallAudioState.ROUTE_WIRED_HEADSET) != 0

        val nextRoute = when (route) {
            CallAudioState.ROUTE_SPEAKER -> when {
                hasBt -> CallAudioState.ROUTE_BLUETOOTH
                hasWired -> CallAudioState.ROUTE_WIRED_HEADSET
                else -> CallAudioState.ROUTE_EARPIECE
            }
            CallAudioState.ROUTE_BLUETOOTH -> CallAudioState.ROUTE_SPEAKER
            else -> CallAudioState.ROUTE_SPEAKER
        }
        try {
            @Suppress("DEPRECATION")
            svc.setAudioRoute(nextRoute)
        } catch (_: Exception) {
        }
    }

    fun toggleHold() {
        val call = activeCall ?: return
        try {
            when (mapCallState(rawState(call))) {
                CallState.HOLDING -> call.unhold()
                CallState.ACTIVE -> call.hold()
                else -> Unit
            }
        } catch (_: Exception) {
        }
    }

    fun playDtmf(digit: Char) {
        if (!CallStateFormatter.isValidDtmfChar(digit)) return
        val call = activeCall ?: return
        try {
            call.playDtmfTone(digit)
            mainHandler.postDelayed({
                try {
                    call.stopDtmfTone()
                } catch (_: Exception) {
                }
            }, 150L)
        } catch (_: Exception) {
        }
    }

    private fun publishState() {
        val call = activeCall
        if (call == null) {
            updateAndNotify(CallUiState())
            return
        }
        val details = call.details
        val state = mapCallState(rawState(call))
        val number = details?.handle?.schemeSpecificPart?.trim().orEmpty()
        val displayName = details?.callerDisplayName?.trim().orEmpty()
        val connectMs = details?.connectTimeMillis?.takeIf { it > 0L } ?: fallbackConnectMillis

        @Suppress("DEPRECATION")
        val audio = lastAudioState ?: service?.callAudioState
        val isMuted = audio?.isMuted ?: false
        val route = mapAudioRoute(audio?.route ?: CallAudioState.ROUTE_EARPIECE)
        val supportedMask = audio?.supportedRouteMask ?: 0
        val supportsBt = (supportedMask and CallAudioState.ROUTE_BLUETOOTH) != 0
        val caps = details?.callCapabilities ?: 0
        val canHold = (caps and Call.Details.CAPABILITY_HOLD) != 0 ||
            (caps and Call.Details.CAPABILITY_SUPPORT_HOLD) != 0

        updateAndNotify(
            CallUiState(
                hasCall = state != CallState.DISCONNECTED,
                state = state,
                number = number,
                callerDisplayName = displayName,
                connectTimeMillis = connectMs,
                isMuted = isMuted,
                audioRoute = route,
                supportsBluetooth = supportsBt,
                canHold = canHold,
                disconnectCauseLabel = disconnectLabel(details?.disconnectCause)
            )
        )
    }

    private fun updateAndNotify(next: CallUiState) {
        currentState = next
        mainHandler.post {
            for (listener in listeners) {
                listener(next)
            }
        }
    }

    private fun rawState(call: Call): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details.state
        } else {
            @Suppress("DEPRECATION")
            call.state
        }

    private fun mapCallState(state: Int): CallState = when (state) {
        Call.STATE_RINGING -> CallState.RINGING
        Call.STATE_DIALING, Call.STATE_PULLING_CALL -> CallState.DIALING
        Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT, Call.STATE_NEW -> CallState.CONNECTING
        Call.STATE_ACTIVE -> CallState.ACTIVE
        Call.STATE_HOLDING -> CallState.HOLDING
        Call.STATE_DISCONNECTING -> CallState.DISCONNECTING
        Call.STATE_DISCONNECTED -> CallState.DISCONNECTED
        else -> CallState.IDLE
    }

    private fun mapAudioRoute(route: Int): AudioRoute = when (route) {
        CallAudioState.ROUTE_SPEAKER -> AudioRoute.SPEAKER
        CallAudioState.ROUTE_BLUETOOTH -> AudioRoute.BLUETOOTH
        CallAudioState.ROUTE_WIRED_HEADSET -> AudioRoute.WIRED_HEADSET
        else -> AudioRoute.EARPIECE
    }

    private fun disconnectLabel(cause: DisconnectCause?): String {
        if (cause == null) return ""
        return when (cause.code) {
            DisconnectCause.BUSY -> "занято"
            DisconnectCause.REJECTED -> "отклонён"
            DisconnectCause.MISSED -> "пропущен"
            DisconnectCause.REMOTE -> "собеседник завершил"
            DisconnectCause.LOCAL -> "вы завершили"
            DisconnectCause.CANCELED -> "отменён"
            DisconnectCause.ERROR -> "ошибка сети"
            else -> ""
        }
    }
}
