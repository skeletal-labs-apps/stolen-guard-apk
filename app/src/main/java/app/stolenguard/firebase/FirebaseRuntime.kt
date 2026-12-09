package app.stolenguard.firebase

import android.content.Context
import android.util.Log
import app.stolenguard.R
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import app.stolenguard.data.ProtectionRepository

object FirebaseRuntime {
    private const val TAG = "FirebaseRuntime"
    private const val UPDATE_TOPIC = "stolen_guard_updates"

    fun initialize(context: Context): Boolean {
        val app = FirebaseApp.initializeApp(context) ?: run {
            Log.i(TAG, "Firebase configuration is absent; offline protection remains active.")
            return false
        }
        FirebaseRemoteConfig.getInstance(app).apply {
            setConfigSettingsAsync(
                FirebaseRemoteConfigSettings.Builder()
                    .setMinimumFetchIntervalInSeconds(12 * 60 * 60)
                    .build(),
            )
            setDefaultsAsync(R.xml.remote_config_defaults)
            fetchAndActivate()
        }
        FirebaseMessaging.getInstance().subscribeToTopic(UPDATE_TOPIC)
        setDiagnosticsConsent(context, ProtectionRepository(context).anonymousStatisticsEnabled)
        return true
    }

    fun setDiagnosticsConsent(context: Context, enabled: Boolean) {
        if (FirebaseApp.getApps(context).isEmpty()) return
        FirebaseAnalytics.getInstance(context).apply {
            setAnalyticsCollectionEnabled(enabled)
            if (enabled) RegionalTelemetry.detect(context)?.let { region ->
                setUserProperty("country_code", region.countryCode)
                setUserProperty("country_source", region.source)
            }
        }
        FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(enabled)
    }

    fun recordNonFatal(context: Context, error: Throwable, area: String) {
        if (!ProtectionRepository(context).anonymousStatisticsEnabled || FirebaseApp.getApps(context).isEmpty()) return
        FirebaseCrashlytics.getInstance().apply {
            setCustomKey("failure_area", area)
            setCustomKey("device_manufacturer", android.os.Build.MANUFACTURER)
            setCustomKey("device_model", android.os.Build.MODEL)
            setCustomKey("android_api", android.os.Build.VERSION.SDK_INT)
            RegionalTelemetry.detect(context)?.let {
                setCustomKey("country_code", it.countryCode)
                setCustomKey("country_source", it.source)
            }
            recordException(error)
        }
    }
}
