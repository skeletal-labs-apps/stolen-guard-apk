package app.stolenguard.admin

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

data class ManufacturerPowerProtection(
    val manufacturer: String,
    val featureName: String,
    val directions: String,
    val settingsIntent: Intent,
) {
    companion object {
        fun detect(context: Context): ManufacturerPowerProtection? {
            val maker = Build.MANUFACTURER.lowercase()
            val intent = Intent(Settings.ACTION_SECURITY_SETTINGS)
            if (intent.resolveActivity(context.packageManager) == null) return null
            return when {
                maker == "samsung" -> ManufacturerPowerProtection(
                    "Samsung",
                    "Lock network and security",
                    "Open Lock screen and AOD > Secure lock settings. Enable ‘Lock network and security’ and ‘Lock instantly with Side key’. Then lock the phone and confirm that Power off asks for authentication.",
                    intent,
                )
                maker == "realme" -> ManufacturerPowerProtection(
                    "Realme",
                    "Require password to power off",
                    "Open Password & security > System security or System settings. Enable ‘Require password to power off’. Then lock the phone and confirm that Power off asks for authentication.",
                    intent,
                )
                maker == "oppo" || maker == "oneplus" -> ManufacturerPowerProtection(
                    Build.MANUFACTURER.replaceFirstChar(Char::titlecase),
                    "Require password to power off",
                    "Open Password & security or System security. Enable ‘Require password to power off’, then lock the phone and confirm that Power off asks for authentication.",
                    intent,
                )
                else -> null
            }
        }
    }
}
