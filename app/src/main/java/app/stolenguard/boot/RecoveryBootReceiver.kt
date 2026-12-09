package app.stolenguard.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.stolenguard.data.ProtectionRepository
import app.stolenguard.recovery.RecoveryService
import app.stolenguard.admin.FortifiedLockShieldService
import app.stolenguard.admin.FortifiedRecovery

class RecoveryBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val repository = ProtectionRepository(context)
        if (repository.fortifiedLockShieldEnabled && FortifiedRecovery.isAvailable(context)) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, FortifiedLockShieldService::class.java)) }
        }
        if (repository.isRecoveryActive) {
            runCatching { ContextCompat.startForegroundService(context, RecoveryService.startIntent(context)) }
        }
    }
}
