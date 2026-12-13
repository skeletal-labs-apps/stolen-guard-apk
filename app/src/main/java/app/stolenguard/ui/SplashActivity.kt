package app.stolenguard.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.animation.PathInterpolator
import app.stolenguard.R
import app.stolenguard.admin.DeviceCapabilityScanner
import app.stolenguard.data.ProtectionRepository
import java.util.concurrent.Executors

class SplashActivity : Activity() {
    private val scanner = Executors.newSingleThreadExecutor()
    @Volatile private var scanFinished = false
    private var animationFinished = false
    private var startedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startedAt = SystemClock.elapsedRealtime()
        setContentView(R.layout.activity_splash)
        scanner.execute {
            runCatching { DeviceCapabilityScanner.scan(applicationContext) }
                .onSuccess { ProtectionRepository(applicationContext).saveDeviceCapabilityProfile(it.toJson()) }
            scanFinished = true
            runOnUiThread(::continueWhenReady)
        }
        val mark = findViewById<View>(R.id.splash_mark)
        val name = findViewById<View>(R.id.splash_name)
        val company = findViewById<View>(R.id.splash_company)
        listOf(mark, name, company).forEach { it.alpha = 0f }
        mark.scaleX = 0.84f; mark.scaleY = 0.84f
        val ease = PathInterpolator(0.16f, 1f, 0.3f, 1f)
        val motion = motionDuration(1) > 0
        mark.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(motionDuration(520)).setInterpolator(ease).start()
        name.animate().alpha(1f).setStartDelay(if (motion) 150 else 0).setDuration(motionDuration(420)).setInterpolator(ease).start()
        company.animate().alpha(1f).setStartDelay(if (motion) 260 else 0).setDuration(motionDuration(420)).setInterpolator(ease).withEndAction {
            window.decorView.postDelayed({ animationFinished = true; continueWhenReady() }, if (motion) 1_000 else 250)
        }.start()
    }

    private fun continueWhenReady() {
        if (!animationFinished) return
        val elapsed = SystemClock.elapsedRealtime() - startedAt
        if (scanFinished || elapsed >= MAX_SPLASH_MS) continueToApp()
        else window.decorView.postDelayed(::continueWhenReady, 100)
    }

    private fun continueToApp() {
        // If recovery is still marked active (e.g. the phone was powered off
        // or the app force-stopped mid-alarm), go straight back to the PIN
        // pad. Without this the persisted active flag silently blocks future
        // triggers and the owner has no way back to the stop screen.
        val repository = ProtectionRepository(this)
        val destination = when {
            repository.isConfigured && repository.isRecoveryActive -> RecoveryActivity::class.java
            repository.hasCompletedOnboarding -> MainActivity::class.java
            else -> OnboardingActivity::class.java
        }
        startActivity(Intent(this, destination))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onDestroy() {
        scanner.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val MAX_SPLASH_MS = 3_200L
    }
}
