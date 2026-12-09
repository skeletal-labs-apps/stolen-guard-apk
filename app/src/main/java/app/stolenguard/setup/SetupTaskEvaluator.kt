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
            !granted(Manifest.permission.RECEIVE_SMS) -> PendingSetupTask("sms", "Allow recovery messages", "Stolen Guard needs SMS access to receive your private command.", SetupTaskPriority.REQUIRED, SetupTaskAction.PERMISSIONS)
            !devicePolicy.isAdminActive(admin) -> PendingSetupTask("lock", "Allow screen locking", "This lets Stolen Guard lock the phone after a valid STOLEN command.", SetupTaskPriority.REQUIRED, SetupTaskAction.SCREEN_LOCK)
            !granted(Manifest.permission.CAMERA) -> PendingSetupTask("torch", "Allow the recovery light", "Camera access is needed only to flash the torch during recovery.", SetupTaskPriority.IMPORTANT, SetupTaskAction.PERMISSIONS)
            Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS) -> PendingSetupTask("notifications", "Allow recovery alerts", "Notifications help Android keep the recovery alarm visible and active.", SetupTaskPriority.IMPORTANT, SetupTaskAction.PERMISSIONS)
            !notifications.isNotificationPolicyAccessGranted -> PendingSetupTask("dnd", "Let the alarm pass silent mode", "Allow Stolen Guard to sound during Do Not Disturb.", SetupTaskPriority.IMPORTANT, SetupTaskAction.DND)
            Build.VERSION.SDK_INT >= 34 && !notifications.canUseFullScreenIntent() -> PendingSetupTask("full_screen", "Show the recovery screen", "Allow the recovery screen to appear over the lock screen.", SetupTaskPriority.IMPORTANT, SetupTaskAction.FULL_SCREEN)
            !power.isIgnoringBatteryOptimizations(context.packageName) -> PendingSetupTask("battery", "Keep recovery ready", "Remove battery limits so Android is less likely to stop Stolen Guard.", SetupTaskPriority.IMPORTANT, SetupTaskAction.BATTERY)
            !repository.adaptiveRecoveryReviewed -> PendingSetupTask("device", "Finish this phone's checks", "Review the safeguards available on this phone model.", SetupTaskPriority.IMPORTANT, SetupTaskAction.DEVICE_GUIDANCE)
            else -> null
        }
    }
}
