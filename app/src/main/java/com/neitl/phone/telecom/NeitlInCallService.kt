package com.neitl.phone.telecom

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.neitl.phone.provider.ContactsProvider
import com.neitl.phone.ui.InCallActivity
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class NeitlInCallService : InCallService() {

    private lateinit var notifManager: CallNotificationManager
    private lateinit var contactsProvider: ContactsProvider
    private val lookupExecutor = Executors.newSingleThreadExecutor()
    private val callbacks = ConcurrentHashMap<Call, Call.Callback>()

    @Volatile
    private var resolvedCallerName: String? = null

    @Volatile
    private var lastLookedUpNumber: String = ""

    override fun onCreate() {
        super.onCreate()
        notifManager = CallNotificationManager(this)
        contactsProvider = ContactsProvider(this)
        CallManager.attachService(this)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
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

        val number = call.details?.handle?.schemeSpecificPart?.trim().orEmpty()
        resolveCallerNameAsync(number)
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
