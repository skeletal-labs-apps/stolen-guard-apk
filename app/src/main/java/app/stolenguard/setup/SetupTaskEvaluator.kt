package app.stolenguard.setup

import android.Manifest
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import app.stolenguard.admin.StolenGuardAdminReceiver
import app.stolenguard.data.ProtectionRepository

enum class SetupTaskPriority { REQUIRED, IMPORTANT }
enum class SetupTaskAction { RECOVERY_CODES, PERMISSIONS, SCREEN_LOCK, DND, FULL_SCREEN, BATTERY, DEVICE_GUIDANCE }

data class PendingSetupTask(
    val id: String,
    val title: String,
    val message: String,
    val priority: SetupTaskPriority,
    val action: SetupTaskAction,
)

object SetupTaskEvaluator {
    fun next(context: Context, repository: ProtectionRepository): PendingSetupTask? {
        fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        val notifications = context.getSystemService(NotificationManager::class.java)
        val devicePolicy = context.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(context, StolenGuardAdminReceiver::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        return when {
            !repository.isConfigured -> PendingSetupTask("codes", "Set your recovery codes", "Your phone cannot respond until you create the two private codes.", SetupTaskPriority.REQUIRED, SetupTaskAction.RECOVERY_CODES)
            !granted(Manifest.permission.RECEIVE_SMS) -> PendingSetupTask("sms", "Let a friend’s text reach your phone", "So a friend’s text can reach your phone.", SetupTaskPriority.IMPORTANT, SetupTaskAction.PERMISSIONS)
            !devicePolicy.isAdminActive(admin) -> PendingSetupTask("lock", "Allow screen locking", "Locks the phone after a STOLEN text.", SetupTaskPriority.IMPORTANT, SetupTaskAction.SCREEN_LOCK)
            !granted(Manifest.permission.CAMERA) -> PendingSetupTask("torch", "Allow the recovery light", "Only used to flash the torch light when the alarm rings.", SetupTaskPriority.IMPORTANT, SetupTaskAction.PERMISSIONS)
            Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS) -> PendingSetupTask("notifications", "Allow recovery alerts", "So you can see alarm alerts.", SetupTaskPriority.IMPORTANT, SetupTaskAction.PERMISSIONS)
            !notifications.isNotificationPolicyAccessGranted -> PendingSetupTask("dnd", "Let the alarm pass silent mode", "Let the alarm ring even when your phone is on silent.", SetupTaskPriority.IMPORTANT, SetupTaskAction.DND)
            Build.VERSION.SDK_INT >= 34 && !notifications.canUseFullScreenIntent() -> PendingSetupTask("full_screen", "Show the recovery screen", "Let the alarm screen show even on the locked screen.", SetupTaskPriority.IMPORTANT, SetupTaskAction.FULL_SCREEN)
            !power.isIgnoringBatteryOptimizations(context.packageName) -> PendingSetupTask("battery", "Keep recovery ready", "Stop the phone from closing Stolen Guard just to save battery.", SetupTaskPriority.IMPORTANT, SetupTaskAction.BATTERY)
            !repository.adaptiveRecoveryReviewed -> PendingSetupTask("device", "Finish this phone's checks", "Check the extra safety steps for this phone.", SetupTaskPriority.IMPORTANT, SetupTaskAction.DEVICE_GUIDANCE)
            else -> null
        }
    }
}
