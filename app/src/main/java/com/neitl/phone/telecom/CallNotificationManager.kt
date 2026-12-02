package com.neitl.phone.telecom

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.neitl.phone.R
import com.neitl.phone.data.CallState
import com.neitl.phone.data.CallUiState
import com.neitl.phone.ui.InCallActivity
import com.neitl.phone.util.CallStateFormatter
import com.neitl.phone.util.PhoneUtils

class CallNotificationManager(private val context: Context) {

    private val nm = NotificationManagerCompat.from(context)

    init {
        ensureChannels()
    }

    private fun ensureChannels() {
        val sysNm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val incoming = NotificationChannel(
            CHANNEL_INCOMING,
            context.getString(R.string.notif_channel_incoming),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            setSound(null, null)
        }
        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            context.getString(R.string.notif_channel_ongoing),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
        }
        sysNm.createNotificationChannel(incoming)
        sysNm.createNotificationChannel(ongoing)
    }

    fun update(state: CallUiState, resolvedName: String? = null) {
        if (!state.hasCall || state.state == CallState.IDLE || state.state == CallState.DISCONNECTED) {
            cancel()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val fullScreenIntent = Intent(context, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        val contentPi = PendingIntent.getActivity(
            context,
            100,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formattedNum = PhoneUtils.formatNumber(state.number).ifEmpty { "Скрытый номер" }
        val title = resolvedName?.takeIf { it.isNotBlank() }
            ?: state.callerDisplayName.takeIf { it.isNotBlank() }
            ?: formattedNum
        val isIncoming = state.state == CallState.RINGING
        val subtitle = buildString {
            append(CallStateFormatter.stateLabel(state.state, state.disconnectCauseLabel))
            if (title != formattedNum && formattedNum.isNotEmpty()) {
                append(" · ")
                append(formattedNum)
            }
        }

        val builder = NotificationCompat.Builder(
            context,
            if (isIncoming) CHANNEL_INCOMING else CHANNEL_ONGOING
        )
            .setSmallIcon(R.drawable.ic_call_notif)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(contentPi)

        if (isIncoming) {
            builder
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setFullScreenIntent(contentPi, true)
                .addAction(
                    0,
                    "ОТВЕТИТЬ",
                    actionPi(CallActionReceiver.ACTION_ANSWER, 101)
                )
                .addAction(
                    0,
                    "СБРОСИТЬ",
                    actionPi(CallActionReceiver.ACTION_REJECT, 102)
                )
        } else {
            builder.setPriority(NotificationCompat.PRIORITY_DEFAULT)
            if (state.state == CallState.ACTIVE && state.connectTimeMillis > 0L) {
                builder.setWhen(state.connectTimeMillis).setUsesChronometer(true)
            }
            val muteLabel = if (state.isMuted) "ВКЛ. МИКР." else "МИКРОФОН"
            builder
                .addAction(
                    0,
                    muteLabel,
                    actionPi(CallActionReceiver.ACTION_TOGGLE_MUTE, 103)
                )
                .addAction(
                    0,
                    "ЗАВЕРШИТЬ",
                    actionPi(CallActionReceiver.ACTION_HANGUP, 104)
                )
        }

        try {
            nm.notify(NOTIF_ID_CALL, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancel() {
        try {
            nm.cancel(NOTIF_ID_CALL)
        } catch (_: Exception) {
        }
    }

    private fun actionPi(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, CallActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val CHANNEL_INCOMING = "neitl_incoming_call"
        private const val CHANNEL_ONGOING = "neitl_ongoing_call"
        private const val NOTIF_ID_CALL = 4101
    }
}
