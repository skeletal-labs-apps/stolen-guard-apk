package app.stolenguard.admin

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import app.stolenguard.R
import app.stolenguard.data.ProtectionRepository
import app.stolenguard.ui.MainActivity

class FortifiedLockShieldService : Service() {
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) launchShield()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, notification())
        registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val enabled = ProtectionRepository(this).fortifiedLockShieldEnabled && FortifiedRecovery.isAvailable(this)
        if (!enabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) launchShield()
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun launchShield() {
        if (!ProtectionRepository(this).fortifiedLockShieldEnabled || !FortifiedRecovery.isAvailable(this)) return
        startActivity(Intent(this, FortifiedLockShieldActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    private fun createChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Fortified Lock Shield", NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun notification(): Notification {
        val pending = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.shield_mark)
            .setContentTitle("Fortified Lock Shield is active")
            .setContentText("The normal power menu is restricted while this device is locked.")
            .setOngoing(true)
            .setContentIntent(pending)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "fortified_lock_shield"
        const val NOTIFICATION_ID = 4402
    }
}
