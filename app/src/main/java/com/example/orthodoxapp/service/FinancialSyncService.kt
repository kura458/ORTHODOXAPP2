package com.example.orthodoxapp.service
 
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.orthodoxapp.R
import com.example.orthodoxapp.sync.SyncWorker
 
/**
 * A Background/Foreground Service example.
 * Used for syncing offline financial data with the server.
 */
class FinancialSyncService : Service() {

    override fun onCreate() {
        super.onCreate()
        Log.d("FinancialSyncService", "Service Created")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d("FinancialSyncService", "Enqueueing durable WorkManager sync")

        val viewIntent = Intent(this, com.example.orthodoxapp.MainActivity::class.java)
        val pendingIntent = android.app.PendingIntent.getActivity(
            this, 0, viewIntent, android.app.PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, "SYNC_CHANNEL_ID")
            .setContentTitle("Orthodox App Sync")
            .setContentText("Scheduling offline financial sync...")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .addAction(R.drawable.ic_launcher_foreground, "View Dashboard", pendingIntent)
            .build()

        startForeground(1, notification)
        SyncWorker.enqueue(applicationContext)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d("FinancialSyncService", "Service Destroyed")
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                "SYNC_CHANNEL_ID",
                "Sync Service Channel",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(serviceChannel)
        }
    }
}
