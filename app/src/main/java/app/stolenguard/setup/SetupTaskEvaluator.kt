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
enum class SetupTaskAction { RECOVERY_CODES, CONTACTS, PERMISSIONS, SCREEN_LOCK, DND, FULL_SCREEN, BATTERY, DEVICE_GUIDANCE }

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
            // Both recovery contacts are REQUIRED: the finder screen, the
            // spoken numbers and the rescue-text stop all depend on them.
            listOf(repository.recoveryContacts.ownerName, repository.recoveryContacts.contactOneName, repository.recoveryContacts.contactOnePhone, repository.recoveryContacts.contactTwoName, repository.recoveryContacts.contactTwoPhone).any(String::isBlank) -> PendingSetupTask("contacts", "Add two people who can be called", "A finder needs two trusted numbers to call — and only those numbers can rescue-stop the alarm by text.", SetupTaskPriority.REQUIRED, SetupTaskAction.CONTACTS)
            // Core runtime permissions are REQUIRED, not snoozable: without the
            // text permission no alarm can start, without notifications the
            // alarm notification (the owner's way back to the PIN pad after an
            // escape) is hidden by Android, and without the camera the torch
            // cannot flash. Skipping these silently breaks recovery.
            !granted(Manifest.permission.RECEIVE_SMS) -> PendingSetupTask("sms", "Let a friend’s text reach your phone", "So a friend’s text can reach your phone and start the alarm.", SetupTaskPriority.REQUIRED, SetupTaskAction.PERMISSIONS)
            Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS) -> PendingSetupTask("notifications", "Allow recovery alerts", "So the alarm alert stays visible and you can get back to the PIN pad to stop it.", SetupTaskPriority.REQUIRED, SetupTaskAction.PERMISSIONS)
            !granted(Manifest.permission.CAMERA) -> PendingSetupTask("torch", "Allow the recovery light", "Only used to flash the torch light when the alarm rings.", SetupTaskPriority.REQUIRED, SetupTaskAction.PERMISSIONS)
            !devicePolicy.isAdminActive(admin) -> PendingSetupTask("lock", "Allow screen locking", "Find Stolen Guard, tap it, then tap Activate. It locks the phone after a STOLEN text.", SetupTaskPriority.IMPORTANT, SetupTaskAction.SCREEN_LOCK)
            !notifications.isNotificationPolicyAccessGranted -> PendingSetupTask("dnd", "Let the alarm pass silent mode", "In the list, scroll to Stolen Guard, tap it and turn it on. Then come back here.", SetupTaskPriority.IMPORTANT, SetupTaskAction.DND)
            Build.VERSION.SDK_INT >= 34 && !notifications.canUseFullScreenIntent() -> PendingSetupTask("full_screen", "Show the recovery screen", "Scroll to Stolen Guard and turn on showing over the lock screen. Then come back here.", SetupTaskPriority.IMPORTANT, SetupTaskAction.FULL_SCREEN)
            !power.isIgnoringBatteryOptimizations(context.packageName) -> PendingSetupTask("battery", "Keep recovery ready", "Tap Allow so Stolen Guard can always run in the background. Then come back here.", SetupTaskPriority.IMPORTANT, SetupTaskAction.BATTERY)
            !repository.adaptiveRecoveryReviewed -> PendingSetupTask("device", "Finish this phone's checks", "Check the extra safety steps for this phone.", SetupTaskPriority.IMPORTANT, SetupTaskAction.DEVICE_GUIDANCE)
            else -> null
        }
    }
}
