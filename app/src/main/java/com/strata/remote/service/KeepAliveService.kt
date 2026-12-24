package com.strata.remote.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.strata.remote.R

/**
 * Keeps the process alive while an answer is streaming.
 *
 * Android can freeze or kill a backgrounded app within seconds, which would cut the
 * SSE connection mid-answer. The chat starts this service when streaming begins and
 * stops it when the answer finishes (or the user presses Stop). It carries no logic:
 * the stream itself stays in ChatViewModel, the service only pins the process and
 * shows an ongoing notification.
 *
 * Manifest side: FOREGROUND_SERVICE + FOREGROUND_SERVICE_DATA_SYNC permissions and a
 * dataSync service declaration. On Android 13+ the notification needs POST_NOTIFICATIONS;
 * without it the service still runs, the notification is just hidden.
 */
class KeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Ricezione della risposta in corso…")
            .setSmallIcon(android.R.drawable.ic_menu_send)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            // dataSync type exists from API 34; older devices pass 0 (untyped).
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        return START_NOT_STICKY
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Streaming", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private companion object {
        const val CHANNEL_ID = "streaming"
        const val NOTIFICATION_ID = 1
    }
}