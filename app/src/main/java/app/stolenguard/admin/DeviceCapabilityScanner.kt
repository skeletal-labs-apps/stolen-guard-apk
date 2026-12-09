package app.stolenguard.admin

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import org.json.JSONObject

enum class DeviceFamily {
    SAMSUNG, XIAOMI, TRANSSION, OPPO_FAMILY, VIVO, HUAWEI, HONOR,
    MOTOROLA, NOKIA_HMD, GOOGLE, SONY, ZTE, LG, ASUS, OTHER,
}

data class DeviceCapabilityProfile(
    val manufacturer: String,
    val model: String,
    val androidApi: Int,
    val family: DeviceFamily,
    val isLowRamDevice: Boolean,
    val hasTelephony: Boolean,
    val hasCameraFlash: Boolean,
    val hasSecuritySettings: Boolean,
    val hasGoogleServices: Boolean,
    val hasManufacturerFinder: Boolean,
    val scannedAt: Long = System.currentTimeMillis(),
) {
    fun toJson() = JSONObject()
        .put("manufacturer", manufacturer)
        .put("model", model)
        .put("androidApi", androidApi)
        .put("family", family.name)
        .put("isLowRamDevice", isLowRamDevice)
        .put("hasTelephony", hasTelephony)
        .put("hasCameraFlash", hasCameraFlash)
        .put("hasSecuritySettings", hasSecuritySettings)
        .put("hasGoogleServices", hasGoogleServices)
        .put("hasManufacturerFinder", hasManufacturerFinder)
        .put("scannedAt", scannedAt)
        .toString()

    companion object {
        fun fromJson(raw: String): DeviceCapabilityProfile? = runCatching {
            val json = JSONObject(raw)
            DeviceCapabilityProfile(
                manufacturer = json.getString("manufacturer"),
                model = json.getString("model"),
                androidApi = json.getInt("androidApi"),
                family = DeviceFamily.valueOf(json.getString("family")),
                isLowRamDevice = json.getBoolean("isLowRamDevice"),
                hasTelephony = json.getBoolean("hasTelephony"),
                hasCameraFlash = json.getBoolean("hasCameraFlash"),
                hasSecuritySettings = json.getBoolean("hasSecuritySettings"),
                hasGoogleServices = json.getBoolean("hasGoogleServices"),
                hasManufacturerFinder = json.getBoolean("hasManufacturerFinder"),
                scannedAt = json.getLong("scannedAt"),
            )
        }.getOrNull()
    }
}

object DeviceCapabilityScanner {
    fun scan(context: Context): DeviceCapabilityProfile {
        val packages = context.packageManager
        val manufacturer = Build.MANUFACTURER.trim().ifBlank { "Unknown" }
        val family = familyFor(manufacturer, Build.BRAND)
        return DeviceCapabilityProfile(
            manufacturer = manufacturer,
            model = Build.MODEL.trim().ifBlank { "Unknown model" },
            androidApi = Build.VERSION.SDK_INT,
            family = family,
            isLowRamDevice = context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true,
            hasTelephony = packages.hasSystemFeature(PackageManager.FEATURE_TELEPHONY),
            hasCameraFlash = packages.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH),
            hasSecuritySettings = Intent(Settings.ACTION_SECURITY_SETTINGS).resolveActivity(packages) != null,
            hasGoogleServices = isInstalled(packages, "com.google.android.gms"),
            hasManufacturerFinder = finderPackages(family).any { isInstalled(packages, it) },
        )
    }

    private fun familyFor(manufacturer: String, brand: String): DeviceFamily {
        val identity = "$manufacturer $brand".lowercase()
        return when {
            "samsung" in identity -> DeviceFamily.SAMSUNG
            listOf("xiaomi", "redmi", "poco").any(identity::contains) -> DeviceFamily.XIAOMI
            listOf("tecno", "infinix", "itel").any(identity::contains) -> DeviceFamily.TRANSSION
            listOf("oppo", "realme", "oneplus").any(identity::contains) -> DeviceFamily.OPPO_FAMILY
            "vivo" in identity || "iqoo" in identity -> DeviceFamily.VIVO
            "huawei" in identity -> DeviceFamily.HUAWEI
            "honor" in identity -> DeviceFamily.HONOR
            listOf("motorola", "lenovo").any(identity::contains) -> DeviceFamily.MOTOROLA
            listOf("nokia", "hmd").any(identity::contains) -> DeviceFamily.NOKIA_HMD
            "google" in identity || "pixel" in identity -> DeviceFamily.GOOGLE
            "sony" in identity -> DeviceFamily.SONY
            "zte" in identity || "nubia" in identity -> DeviceFamily.ZTE
            "lge" in identity || " lg" in identity -> DeviceFamily.LG
            "asus" in identity -> DeviceFamily.ASUS
            else -> DeviceFamily.OTHER
        }
    }

    private fun finderPackages(family: DeviceFamily) = when (family) {
        DeviceFamily.XIAOMI -> listOf("com.xiaomi.finddevice")
        DeviceFamily.SAMSUNG -> listOf("com.samsung.android.fmm")
        DeviceFamily.HUAWEI -> listOf("com.huawei.hidisk", "com.huawei.android.findmyphone")
        DeviceFamily.HONOR -> listOf("com.hihonor.hidisk", "com.hihonor.android.findmyphone")
        else -> emptyList()
    }

    @Suppress("DEPRECATION")
    private fun isInstalled(packages: PackageManager, packageName: String) = runCatching {
        if (Build.VERSION.SDK_INT >= 33) packages.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        else packages.getPackageInfo(packageName, 0)
    }.isSuccess
}
