package app.stolenguard.ui

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.hardware.biometrics.BiometricPrompt
import android.view.WindowManager
import android.view.KeyEvent
import android.media.AudioManager
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import android.widget.TextView
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.text.Editable
import android.text.TextWatcher
import app.stolenguard.R
import app.stolenguard.data.ProtectionRepository
import app.stolenguard.data.RecoveryMode
import app.stolenguard.data.EventClass
import app.stolenguard.data.RecoveryEvent
import app.stolenguard.data.RecoveryEventStore
import app.stolenguard.data.ContactDisclosure
import app.stolenguard.recovery.RecoveryService
import app.stolenguard.recovery.StopAttemptLimiter
import app.stolenguard.admin.FortifiedRecovery

class RecoveryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(R.layout.activity_recovery)
        val repository = ProtectionRepository(this)
        prioritizeOwnerControls()
        bindMode(repository)
        bindRecoveryContacts(repository)
        bindMissingBiometric(repository)
        bindOwnerDrawer(repository)
        bindConnectivityControls(repository)
        if (repository.recoveryMode == RecoveryMode.STOLEN) {
            FortifiedRecovery.enter(this)
        }
        dismissKeyguard()
        val limiter = StopAttemptLimiter(this)
        val pinInput = findViewById<EditText>(R.id.recovery_pin_input)
        val stopButton = findViewById<Button>(R.id.stop_recovery_button)
        stopButton.isEnabled = false
        stopButton.alpha = 0.42f
        pinInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(value: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(value: CharSequence?, start: Int, before: Int, count: Int) {
                val ready = !value.isNullOrBlank()
                stopButton.isEnabled = ready
                stopButton.animate().alpha(if (ready) 1f else 0.42f).setDuration(180L).start()
            }
            override fun afterTextChanged(value: Editable?) = Unit
        })
        stopButton.setOnClickListener {
            val blockedFor = limiter.secondsRemaining()
            if (blockedFor > 0) {
                toast("Try again in $blockedFor seconds")
                return@setOnClickListener
            }
            val candidate = pinInput.text.toString().toCharArray()
            pinInput.text.clear()
            if (repository.stopPinMatches(candidate)) {
                limiter.clear()
                stopRecovery(repository, "PIN accepted — alarm stopped")
            } else {
                limiter.recordFailure()
                RecoveryEventStore(this).record(
                    RecoveryEvent(
                        if (repository.isRecoveryDrill) EventClass.DRILL else EventClass.REAL,
                        "Wrong PIN typed",
                        "The alarm keeps ringing",
                    ),
                )
                toast("Wrong PIN — try again")
            }
        }
    }

    private fun bindMissingBiometric(repository: ProtectionRepository) {
        if (repository.recoveryMode != RecoveryMode.MISSING || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        findViewById<Button>(R.id.biometric_stop_button).apply {
            visibility = View.VISIBLE
            setOnClickListener {
                suppressRelaunchUntilMs = SystemClock.uptimeMillis() + 60_000L
                BiometricPrompt.Builder(this@RecoveryActivity)
                    .setTitle("Stop the nearby ringing")
                    .setSubtitle("Confirm that you found your phone")
                    .setNegativeButton("Use my PIN instead", mainExecutor) { _, _ -> }
                    .build()
                    .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            stopRecovery(repository, "Fingerprint or face accepted")
                        }
                    })
            }
        }
    }

    private fun stopRecovery(repository: ProtectionRepository, detail: String) {
        val wasDrill = repository.isRecoveryDrill
        RecoveryEventStore(this).record(
            RecoveryEvent(
                if (repository.isRecoveryDrill) EventClass.DRILL else EventClass.REAL,
                "Alarm stopped",
                detail,
            ),
        )
        FortifiedRecovery.exit(this)
        runCatching { stopLockTask() }
        repository.setRecoveryActive(false)
        startService(RecoveryService.stopIntent(this))
        if (wasDrill) finish() else finishAndRemoveTask()
    }

    private fun bindMode(repository: ProtectionRepository) {
        val missing = repository.recoveryMode == RecoveryMode.MISSING
        findViewById<TextView>(R.id.recovery_status).text = if (missing) "MISSING SEARCH ACTIVE" else "RECOVERY ACTIVE"
        findViewById<TextView>(R.id.recovery_title).text = if (missing) "Your phone is ringing." else "This phone is lost."
        findViewById<TextView>(R.id.recovery_message).text = if (missing) {
            "Listen for the ringing and watch for the flashing light. When you find the phone, type your 6-digit PIN."
        } else {
            "Thank you for helping this phone get home. Please call the owner. The alarm won’t stop until the owner types their PIN."
        }
        findViewById<TextView>(R.id.recovery_auth_title).text = if (missing) "Found it?" else "Owner? Unlock"
        findViewById<TextView>(R.id.recovery_auth_message).text = "Type your 6-digit PIN to stop it. Your 4-digit code can’t stop it — it only starts it."
    }

    private fun bindRecoveryContacts(repository: ProtectionRepository) {
        val contacts = repository.recoveryContacts
        val hasAllContacts = listOf(contacts.ownerName, contacts.contactOneName, contacts.contactOnePhone, contacts.contactTwoName, contacts.contactTwoPhone).all(String::isNotBlank)
        val showContacts = hasAllContacts && repository.recoveryMode == RecoveryMode.STOLEN
        findViewById<View>(R.id.recovery_contacts_card).visibility = if (showContacts) View.VISIBLE else View.GONE
        if (!showContacts) return
        findViewById<TextView>(R.id.recovery_owner_name).text = contacts.ownerName
        findViewById<TextView>(R.id.recovery_owner_phone).visibility = View.GONE
        findViewById<TextView>(R.id.recovery_contact_one).text = "${contacts.contactOneName}  ·  ${contacts.contactOnePhone}"
        findViewById<TextView>(R.id.recovery_contact_two).text = "${contacts.contactTwoName}  ·  ${contacts.contactTwoPhone}"
        val ownerName = findViewById<TextView>(R.id.recovery_owner_name)
        val ownerPhone = findViewById<TextView>(R.id.recovery_owner_phone)
        val contactOne = findViewById<TextView>(R.id.recovery_contact_one)
        val contactTwo = findViewById<TextView>(R.id.recovery_contact_two)
        val reveal = findViewById<Button>(R.id.reveal_contacts_button)
        contactOne.isClickable = false
        contactTwo.isClickable = false
        when (repository.contactDisclosure) {
            ContactDisclosure.FULL -> Unit
            ContactDisclosure.ALTERNATIVES_ONLY -> {
                ownerName.visibility = View.GONE
                ownerPhone.visibility = View.GONE
            }
            ContactDisclosure.TAP_TO_REVEAL -> {
                listOf(ownerName, ownerPhone, contactOne, contactTwo).forEach { it.visibility = View.GONE }
                reveal.visibility = View.VISIBLE
                reveal.setOnClickListener {
                    listOf(ownerName, ownerPhone, contactOne, contactTwo).forEach { view -> view.visibility = View.VISIBLE }
                    reveal.visibility = View.GONE
                }
            }
        }
    }

    private fun bindOwnerDrawer(repository: ProtectionRepository) {
        val unlock = findViewById<Button>(R.id.owner_unlock_button)
        val card = findViewById<LinearLayout>(R.id.recovery_auth_card)
        unlock.visibility = View.GONE
        card.visibility = View.VISIBLE
    }

    private fun prioritizeOwnerControls() {
        val contacts = findViewById<View>(R.id.recovery_contacts_card)
        val authentication = findViewById<View>(R.id.recovery_auth_card)
        val parent = contacts.parent as? LinearLayout ?: return
        val contactIndex = parent.indexOfChild(contacts)
        if (parent.indexOfChild(authentication) > contactIndex) {
            parent.removeView(authentication)
            parent.addView(authentication, contactIndex)
        }
    }

    private fun bindConnectivityControls(repository: ProtectionRepository) {
        findViewById<Button>(R.id.recovery_connectivity_button).apply {
            visibility = if (repository.recoveryMode == RecoveryMode.STOLEN) View.VISIBLE else View.GONE
            setOnClickListener {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                } else {
                    Intent(Settings.ACTION_WIRELESS_SETTINGS)
                }
                suppressRelaunchUntilMs = SystemClock.uptimeMillis() + 30_000L
                // The internet panel does not exist on some phone brands (Tecno/HiOS included) —
                // fall back to the wireless settings screen, then give up quietly. Never crash.
                val opened = listOf(intent, Intent(Settings.ACTION_WIRELESS_SETTINGS))
                    .firstOrNull { candidate -> runCatching { startActivity(candidate); true }.getOrDefault(false) }
                if (opened == null) toast("Internet settings couldn’t open on this phone")
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) {
            val audio = getSystemService(AudioManager::class.java)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        isInForeground = true
        // Pin this task while recovery is active so Home/recents cannot move
        // past it — but ONLY when screen pinning is already switched on in
        // system settings. When it is off (the default), startLockTask()
        // pops a system "pin this app?" choice that a thief can simply
        // refuse, and the dialog pausing this screen made the service's
        // re-lock loop blink the screen on/off. In that case the one-time
        // STOLEN lock plus the service watchdog (cool-down re-lock on
        // escape) are the backstop, with no dialog ever shown.
        // Released in stopRecovery() on PIN entry.
        val pinningAlreadyOn = runCatching {
            Settings.Global.getInt(contentResolver, "lock_to_app_enabled", 0) == 1
        }.getOrDefault(false)
        if (pinningAlreadyOn && ProtectionRepository(this).isRecoveryActive) runCatching { startLockTask() }
    }

    override fun onPause() {
        isInForeground = false
        super.onPause()
        pullTaskToFront()
        schedulePullRetries()
    }

    // While recovery is active this screen must stay in front. Pulling the
    // task forward synchronously from onUserLeaveHint/onPause (still the
    // foreground task at that moment) is the reliable kiosk behaviour; the
    // Handler retries cover the case where the launcher wins the first race.
    // RecoveryService's front-guard loop + screen-on receiver are the
    // backstop if this activity/task is gone entirely. The suppression
    // window (Internet settings / biometric prompt) is always honoured, and
    // everything stops once the repository flag clears (Owner PIN stop).
    private fun pullTaskToFront(force: Boolean = false) {
        if (isFinishing || !ProtectionRepository(this).isRecoveryActive) return
        if (SystemClock.uptimeMillis() < suppressRelaunchUntilMs) return
        if (!force && !shouldRelaunchToFront()) return
        runCatching {
            getSystemService(ActivityManager::class.java)
                ?.moveTaskToFront(taskId, ActivityManager.MOVE_TASK_WITH_HOME)
        }
    }

    private fun schedulePullRetries() {
        val handler = Handler(Looper.getMainLooper())
        listOf(400L, 1_000L, 2_000L).forEach { delay -> handler.postDelayed({ pullTaskToFront() }, delay) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            val audio = getSystemService(AudioManager::class.java)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        }
    }

    @Deprecated("Recovery cannot be dismissed without authentication")
    override fun onBackPressed() = Unit

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        pullTaskToFront(force = true)
        schedulePullRetries()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        dismissKeyguard()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun dismissKeyguard() {
        val km = getSystemService(KeyguardManager::class.java) as KeyguardManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {}
                    override fun onDismissCancelled() {}
                    override fun onDismissError() {}
                })
            } catch (_: Exception) {
                // Fallback: window flags already set showWhenLocked + turnScreenOn
            }
        }
    }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun styleDialog(dialog: AlertDialog) {
        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_modal)
        dialog.window?.decorView?.post { applyDialogTypeface(dialog.window?.decorView) }
    }

    private fun applyDialogTypeface(view: View?) {
        if (view == null) return
        if (view is TextView) {
            val titleId = resources.getIdentifier("alertTitle", "id", "android")
            view.typeface = resources.getFont(if (view.id == titleId) R.font.fraunces else R.font.manrope)
            view.fontVariationSettings = if (view.id == titleId) "'opsz' 72, 'wght' 620, 'SOFT' 0, 'WONK' 0" else "'wght' 500"
        }
        if (view is ViewGroup) for (index in 0 until view.childCount) applyDialogTypeface(view.getChildAt(index))
    }

    companion object {
        @Volatile var isInForeground = false
        @Volatile var suppressRelaunchUntilMs = 0L

        fun shouldRelaunchToFront(): Boolean =
            !isInForeground && SystemClock.uptimeMillis() >= suppressRelaunchUntilMs
    }
}
