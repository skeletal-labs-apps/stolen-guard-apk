package app.stolenguard

import android.app.Application
import app.stolenguard.firebase.FirebaseRuntime
import app.stolenguard.firebase.AppCheckInstaller

class StolenGuardApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppCheckInstaller.install(this)
        FirebaseRuntime.initialize(this)
    }
}
