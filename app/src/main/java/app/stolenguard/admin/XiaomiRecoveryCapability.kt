package app.stolenguard.admin

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

data class XiaomiRecoveryCapability(
    val findDeviceInstalled: Boolean,
    val xiaomiSettingsIntent: Intent,
    val androidSecurityIntent: Intent,
) {
    companion object {
        fun detect(context: Context): XiaomiRecoveryCapability? {
            if (!Build.MANUFACTURER.equals("xiaomi", ignoreCase = true)) return null
            val security = Intent(Settings.ACTION_SECURITY_SETTINGS)
            if (security.resolveActivity(context.packageManager) == null) return null
            val cloud = Intent("miui.intent.action.CLOUD_SERVICE_SETTINGS")
            val xiaomiSettings = if (cloud.resolveActivity(context.packageManager) != null) cloud else Intent(Settings.ACTION_SETTINGS)
            val installed = runCatching { context.packageManager.getPackageInfo("com.xiaomi.finddevice", 0) }.isSuccess
            return XiaomiRecoveryCapability(installed, xiaomiSettings, security)
        }
    }
}
