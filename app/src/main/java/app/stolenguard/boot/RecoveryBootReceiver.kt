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
        // LOCKED_BOOT_COMPLETED fires before first unlock, so a stolen phone
        // that is powered off and on again resumes the alarm over the
        // keyguard instead of waiting silently for an unlock. The
        // active/mode values it needs live in device-protected storage
        // (see ProtectionRepository's direct-boot mirror).
        val recognized = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
        )
        if (intent.action !in recognized) return
        val repository = ProtectionRepository(context)
        // OFF until the owner confirms the unlock + stop path on their own
        // phone (see ProtectionRepository.bootPersistenceEnabled).
        if (!repository.bootPersistenceEnabled) return
        if (repository.fortifiedLockShieldEnabled && FortifiedRecovery.isAvailable(context)) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, FortifiedLockShieldService::class.java)) }
        }
        if (repository.isRecoveryActive) {
            runCatching { ContextCompat.startForegroundService(context, RecoveryService.startIntent(context)) }
        }
    }
}
