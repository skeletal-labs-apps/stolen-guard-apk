package app.stolenguard.firebase

import android.content.Context
import android.telephony.TelephonyManager
import java.util.Locale

data class CoarseRegion(val countryCode: String, val source: String)

object RegionalTelemetry {
    fun detect(context: Context): CoarseRegion? {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val candidates = listOf(
            telephony?.simCountryIso to "sim",
            telephony?.networkCountryIso to "mobile_network",
            context.resources.configuration.locales.get(0)?.country to "device_region",
            Locale.getDefault().country to "device_region",
        )
        return candidates.firstNotNullOfOrNull { (value, source) ->
            value?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.matches(Regex("[A-Z]{2}")) }?.let { CoarseRegion(it, source) }
        }
    }
}
