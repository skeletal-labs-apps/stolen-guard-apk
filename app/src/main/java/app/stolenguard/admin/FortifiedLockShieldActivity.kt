package app.stolenguard.admin

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.KeyEvent
import app.stolenguard.R
import app.stolenguard.data.ProtectionRepository

class FortifiedLockShieldActivity : Activity() {
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) releaseShield()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!ProtectionRepository(this).fortifiedLockShieldEnabled || !FortifiedRecovery.isAvailable(this)) {
            finish()
            return
        }
        setContentView(R.layout.activity_fortified_lock_shield)
        registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))
        FortifiedRecovery.enter(this)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(unlockReceiver) }
        super.onDestroy()
    }

    private fun releaseShield() {
        FortifiedRecovery.exit(this)
        finishAndRemoveTask()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        return if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_APP_SWITCH) true else super.dispatchKeyEvent(event)
    }

    @Deprecated("The lock shield is released by Android device authentication")
    override fun onBackPressed() = Unit
}
