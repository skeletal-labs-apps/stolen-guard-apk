package app.stolenguard.admin

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build

object FortifiedRecovery {
    fun isAvailable(context: Context): Boolean =
        context.getSystemService(DevicePolicyManager::class.java).isDeviceOwnerApp(context.packageName)

    fun enter(activity: Activity): Boolean {
        if (!isAvailable(activity)) return false
        val policy = activity.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(activity, StolenGuardAdminReceiver::class.java)
        return runCatching {
            policy.setLockTaskPackages(admin, arrayOf(activity.packageName))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                // Keep Android's credential screen available, but do not expose global actions.
                policy.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD)
            }
            activity.startLockTask()
            true
        }.getOrDefault(false)
    }

    fun exit(activity: Activity) {
        runCatching { activity.stopLockTask() }
    }
}
