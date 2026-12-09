package app.stolenguard.admin

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.PowerManager

data class RecoveryGuidanceAction(val label: String, val intent: Intent)

data class AdaptiveRecoveryGuidance(
    val label: String,
    val title: String,
    val explanation: String,
    val checklist: List<String>,
    val actions: List<RecoveryGuidanceAction>,
)

object AdaptiveRecoveryGuidanceFactory {
    fun create(context: Context, profile: DeviceCapabilityProfile): AdaptiveRecoveryGuidance {
        val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        val battery = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        val security = Intent(Settings.ACTION_SECURITY_SETTINGS)
        val actions = mutableListOf(RecoveryGuidanceAction("Open Stolen Guard app settings", appDetails))
        val batteryExempt = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        if (!batteryExempt && battery.resolveActivity(context.packageManager) != null) {
            actions += RecoveryGuidanceAction("Allow unrestricted background use", battery)
        }
        if (profile.hasSecuritySettings) {
            actions += RecoveryGuidanceAction("Open Android security settings", security)
        }
        if (profile.family == DeviceFamily.OPPO_FAMILY && !Settings.canDrawOverlays(context)) {
            val overlay = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            if (overlay.resolveActivity(context.packageManager) != null) {
                actions += RecoveryGuidanceAction("Allow recovery screen over other apps", overlay)
            }
        }

        return when (profile.family) {
            DeviceFamily.TRANSSION -> AdaptiveRecoveryGuidance(
                "${profile.manufacturer.uppercase()} RELIABILITY",
                "Keep Stolen Guard awake.",
                "${profile.model} belongs to the Tecno, Infinix and itel family. These phones can apply extra background and battery controls, so confirm the available controls before the recovery drill.",
                listOf(
                    "Stolen Guard is allowed to auto-start or run in the background",
                    "Battery use is Unrestricted or Not optimized",
                    "Stolen Guard is locked in Recent apps if this phone offers that control",
                ),
                actions,
            )
            DeviceFamily.HUAWEI, DeviceFamily.HONOR -> AdaptiveRecoveryGuidance(
                "${profile.manufacturer.uppercase()} RECOVERY",
                "Preserve both recovery paths.",
                "Keep Stolen Guard running in the background and enable the manufacturer's Find Device service. Google Find Hub may not exist on every ${profile.manufacturer} phone.",
                listOf(
                    "Background activity and auto-launch are allowed",
                    "Manufacturer Find Device is enabled where available",
                    "The offline SMS recovery drill succeeds",
                ),
                actions,
            )
            DeviceFamily.GOOGLE, DeviceFamily.MOTOROLA, DeviceFamily.NOKIA_HMD, DeviceFamily.SONY, DeviceFamily.ASUS, DeviceFamily.ZTE, DeviceFamily.LG -> AdaptiveRecoveryGuidance(
                "ANDROID RECOVERY",
                "Layer Stolen Guard with Android.",
                "This phone uses a mostly standard Android recovery route. Enable every Google theft-protection option the device actually offers, then retain Stolen Guard for offline SMS response.",
                listOf(
                    "Find Hub is enabled",
                    "Offline Device Lock is enabled if present",
                    "Battery use for Stolen Guard is unrestricted",
                ),
                actions,
            )
            DeviceFamily.VIVO -> AdaptiveRecoveryGuidance(
                "VIVO RECOVERY",
                "Allow reliable background response.",
                "Vivo and iQOO software may expose auto-start and background power controls. Enable only the controls present on this phone, then verify recovery with a safe SMS drill.",
                listOf(
                    "Auto-start or background start is allowed",
                    "Battery use is Unrestricted or Not optimized",
                    "The offline SMS recovery drill succeeds",
                ),
                actions,
            )
            DeviceFamily.SAMSUNG -> AdaptiveRecoveryGuidance(
                "SAMSUNG RECOVERY",
                "Keep recovery awake and findable.",
                "Android checks the main battery exemption automatically. Samsung has one extra list that only you can change. Open Battery, then Background usage limits, and add Stolen Guard to Never auto sleeping apps. In Google Find Hub, choose With network everywhere if available.",
                listOf(
                    "Battery exemption is active",
                    "Stolen Guard is in Samsung Never auto sleeping apps",
                    "Find Hub offline finding is set to With network everywhere",
                ),
                actions,
            )
            DeviceFamily.XIAOMI -> AdaptiveRecoveryGuidance(
                "XIAOMI RELIABILITY",
                "Allow offline response.",
                "HyperOS or MIUI may restrict auto-start and background activity. Enable the controls available on this phone before completing the Xiaomi offline-recovery page.",
                listOf("Auto-start is allowed", "Battery use is unrestricted", "Background activity is allowed"),
                actions,
            )
            DeviceFamily.OPPO_FAMILY -> AdaptiveRecoveryGuidance(
                "${profile.manufacturer.uppercase()} RELIABILITY",
                "Let recovery come to the front.",
                "Realme UI, ColorOS and OxygenOS may suppress a recovery screen while another app is open. Allow auto-launch, background activity and recovery display over other apps, then verify both SMS modes.",
                listOf(
                    "Auto-launch is allowed",
                    "Battery use is unrestricted",
                    "Background activity is allowed",
                    "Display over other apps or background pop-up windows is allowed",
                ),
                actions,
            )
            DeviceFamily.OTHER -> AdaptiveRecoveryGuidance(
                "DEVICE RECOVERY",
                "Verify what this phone supports.",
                "Stolen Guard does not assume protected manufacturer features on ${profile.model}. Keep background use unrestricted and verify the universal offline SMS response.",
                listOf("Battery use is unrestricted", "The offline SMS recovery drill succeeds"),
                actions,
            )
        }
    }
}
