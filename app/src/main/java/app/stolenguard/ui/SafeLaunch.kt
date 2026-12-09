package app.stolenguard.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import app.stolenguard.firebase.FirebaseRuntime

fun Activity.openSafely(intent: Intent, area: String) {
    runCatching {
        require(intent.resolveActivity(packageManager) != null) { "No activity can handle this setting" }
        startActivity(intent)
    }.onFailure { error ->
        FirebaseRuntime.recordNonFatal(this, error, area)
        Toast.makeText(this, "That setting is not available here. Opening Stolen Guard settings instead.", Toast.LENGTH_LONG).show()
        runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
            .onFailure { FirebaseRuntime.recordNonFatal(this, it, "${area}_fallback") }
    }
}
