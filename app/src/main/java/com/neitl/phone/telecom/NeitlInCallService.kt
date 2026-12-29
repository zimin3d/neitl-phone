package com.neitl.phone.telecom

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telephony.PhoneNumberUtils
import com.neitl.phone.data.Prefs
import com.neitl.phone.provider.ContactsProvider
import com.neitl.phone.ui.InCallActivity
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class NeitlInCallService : InCallService() {

    private lateinit var prefs: Prefs
    private lateinit var notifManager: CallNotificationManager
    private lateinit var contactsProvider: ContactsProvider
    private val lookupExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val callbacks = ConcurrentHashMap<Call, Call.Callback>()

    @Volatile
    private var resolvedCallerName: String? = null

    @Volatile
    private var lastLookedUpNumber: String = ""

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        notifManager = CallNotificationManager(this)
        contactsProvider = ContactsProvider(this)
        CallManager.attachService(this)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        val number = call.details?.handle?.schemeSpecificPart?.trim().orEmpty()
        @Suppress("DEPRECATION")
        val isRinging = call.state == Call.STATE_RINGING
        if (isRinging && prefs.isContactsOnlyCallsEnabled() && contactsProvider.hasContactsPermission()) {
            val isEmergency = number.isNotEmpty() && try {
                @Suppress("DEPRECATION")
                PhoneNumberUtils.isEmergencyNumber(number)
            } catch (_: Exception) {
                false
            }
            if (!isEmergency && !lookupExecutor.isShutdown) {
                try {
                    lookupExecutor.execute {
                        val knownName = if (number.isNotEmpty()) contactsProvider.lookupCallerName(number) else null
                        mainHandler.post {
                            @Suppress("DEPRECATION")
                            val stillActive = call in calls && call.state != Call.STATE_DISCONNECTED
                            if (!stillActive) return@post
                            if (knownName == null) {
                                try {
                                    call.reject(false, null)
                                } catch (_: Exception) {
                                }
                            } else {
                                lastLookedUpNumber = number
                                resolvedCallerName = knownName
                                acceptCallIntoUi(call, number, skipLookup = true)
                            }
                        }
                    }
                    return
                } catch (_: Exception) {
                }
            }
        }
        acceptCallIntoUi(call, number, skipLookup = false)
    }

    private fun acceptCallIntoUi(call: Call, number: String, skipLookup: Boolean) {
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                CallManager.onCallStateChanged(call)
                refreshNotification()
            }

            override fun onDetailsChanged(call: Call, details: Call.Details) {
                CallManager.onCallDetailsChanged(call)
                refreshNotification()
            }
        }
        callbacks[call] = callback
        call.registerCallback(callback)
        CallManager.onCallAdded(call)

        if (!skipLookup) {
            resolveCallerNameAsync(number)
        }
        refreshNotification()
        launchInCallUi()
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        callbacks.remove(call)?.let {
            try {
                call.unregisterCallback(it)
            } catch (_: Exception) {
            }
        }
        val remaining = calls.filter { it !== call }
        CallManager.onCallRemoved(call, remaining)
        if (remaining.isEmpty()) {
            resolvedCallerName = null
            lastLookedUpNumber = ""
            notifManager.cancel()
        } else {
            refreshNotification()
        }
    }

    @Deprecated("Deprecated in API 34")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        CallManager.onAudioStateChanged(audioState)
        refreshNotification()
    }

    override fun onDestroy() {
        callbacks.forEach { (call, cb) ->
            try {
                call.unregisterCallback(cb)
            } catch (_: Exception) {
            }
        }
        callbacks.clear()
        notifManager.cancel()
        CallManager.detachService(this)
        mainHandler.removeCallbacksAndMessages(null)
        lookupExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun resolveCallerNameAsync(number: String) {
        if (number.isEmpty() || number == lastLookedUpNumber) return
        lastLookedUpNumber = number
        resolvedCallerName = null
        if (lookupExecutor.isShutdown) return
        try {
            lookupExecutor.execute {
                val found = contactsProvider.lookupCallerName(number)
                if (lastLookedUpNumber == number) {
                    resolvedCallerName = found
                    refreshNotification()
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun refreshNotification() {
        val state = CallManager.getState()
        notifManager.update(state, resolvedCallerName)
    }

    private fun launchInCallUi() {
        val intent = Intent(this, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }
}
