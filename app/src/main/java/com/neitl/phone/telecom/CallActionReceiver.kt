package com.neitl.phone.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CallActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action) {
            ACTION_ANSWER -> CallManager.answer()
            ACTION_REJECT -> CallManager.reject()
            ACTION_HANGUP -> CallManager.hangup()
            ACTION_TOGGLE_MUTE -> CallManager.toggleMute()
            ACTION_TOGGLE_SPEAKER -> CallManager.toggleSpeakerOrCycleAudio()
        }
    }

    companion object {
        const val ACTION_ANSWER = "com.neitl.phone.action.ANSWER"
        const val ACTION_REJECT = "com.neitl.phone.action.REJECT"
        const val ACTION_HANGUP = "com.neitl.phone.action.HANGUP"
        const val ACTION_TOGGLE_MUTE = "com.neitl.phone.action.TOGGLE_MUTE"
        const val ACTION_TOGGLE_SPEAKER = "com.neitl.phone.action.TOGGLE_SPEAKER"
    }
}
