package app.stolenguard.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.Manifest
import android.app.NotificationManager
import android.os.CountDownTimer
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ViewFlipper
import android.widget.Switch
import android.widget.Toast
import android.widget.CheckBox
import app.stolenguard.R
import app.stolenguard.admin.StolenGuardAdminReceiver
import app.stolenguard.data.ProtectionRepository
import app.stolenguard.firebase.FirebaseRuntime
import app.stolenguard.admin.ManufacturerPowerProtection
import app.stolenguard.data.ManufacturerPowerStatus
import app.stolenguard.admin.XiaomiRecoveryCapability
import app.stolenguard.admin.AdaptiveRecoveryGuidanceFactory
import app.stolenguard.admin.DeviceCapabilityProfile
import app.stolenguard.admin.DeviceCapabilityScanner
import app.stolenguard.data.EventClass
import app.stolenguard.data.RecoveryEvent
import app.stolenguard.data.RecoveryEventStore
import app.stolenguard.data.RecoveryMode
import app.stolenguard.recovery.RecoveryService

class OnboardingActivity : Activity() {
    private lateinit var pages: ViewFlipper
    private lateinit var back: Button
    private lateinit var next: Button
    private lateinit var indicator: TextView
    private lateinit var gap: View
    private lateinit var statistics: Switch
    private lateinit var trigger: EditText
    private lateinit var confirmTrigger: EditText
    private lateinit var key: EditText
    private lateinit var confirmKey: EditText
    private lateinit var missingExample: TextView
    private lateinit var stolenExample: TextView
    private var guided = false
    private val stepIds = mutableListOf("welcome", "sms_intro", "overview", "diagnostics")
    private var recoveryCodePageIndex = 4
    private var missingStoryPageIndex = 5
    private var stolenStoryPageIndex = 6
    private var ownerPinPageIndex = 7
    private var safeguardStartIndex = 8
    private var safeguardEndIndex = 12
    private var rehearsalPageIndex = 13
    private var manufacturerProtection: ManufacturerPowerProtection? = null
    private var manufacturerPageIndex: Int? = null
    private var manufacturerVerified: CheckBox? = null
    private var xiaomiPageIndex: Int? = null
    private var xiaomiChecks: List<CheckBox> = emptyList()
    private var adaptivePageIndex: Int? = null
    private var adaptiveChecks: List<CheckBox> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)
        pages = findViewById(R.id.onboarding_pages)
        back = findViewById(R.id.onboarding_back)
        next = findViewById(R.id.onboarding_next)
        indicator = findViewById(R.id.onboarding_indicator)
        gap = findViewById(R.id.onboarding_gap)
        statistics = findViewById(R.id.onboarding_statistics_switch)
        ProtectionRepository(this).let { repository ->
            statistics.isChecked = !repository.hasChosenAnonymousStatistics || repository.anonymousStatisticsEnabled
        }
        findViewById<Button>(R.id.onboarding_privacy_button).apply {
            enableTactilePress()
            setOnClickListener { startActivity(Intent(this@OnboardingActivity, PrivacyPolicyActivity::class.java)) }
        }
        pages.inAnimation = android.view.animation.AnimationUtils.loadAnimation(this, R.anim.page_in)
        pages.outAnimation = android.view.animation.AnimationUtils.loadAnimation(this, R.anim.page_out)
        back.enableTactilePress()
        next.enableTactilePress()
        back.setOnClickListener { showPage(pages.displayedChild - 1) }
        addGuidedPages()
        if (savedInstanceState != null) {
            val restored = savedInstanceState.getInt("setup_page", 0)
            pages.displayedChild = if (restored > recoveryCodePageIndex && !ProtectionRepository(this).isConfigured) recoveryCodePageIndex else restored.coerceIn(0, pages.childCount - 1)
            guided = savedInstanceState.getBoolean("permissions_requested", false)
        } else {
            val savedStep = getPreferences(MODE_PRIVATE).getString("setup_step_id", null)
            val index = stepIds.indexOf(savedStep)
            if (index >= recoveryCodePageIndex) pages.displayedChild = if (index > recoveryCodePageIndex && !ProtectionRepository(this).isConfigured) recoveryCodePageIndex else index
        }
        next.setOnClickListener { advance() }
        findViewById<Button>(R.id.onboarding_skip).visibility = View.GONE
        updateControls()
    }

    private fun showPage(index: Int) {
        if (index !in 0 until pages.childCount) return
        pages.displayedChild = index
        getPreferences(MODE_PRIVATE).edit().putString("setup_step_id", stepIds[index]).apply()
        updateControls()
    }

    private fun updateControls() {
        val page = pages.displayedChild
        back.visibility = if (page == 0) View.GONE else View.VISIBLE
        gap.visibility = back.visibility
        next.text = when {
            page == pages.childCount - 1 -> "Finish setup"
            page in safeguardStartIndex..safeguardEndIndex -> "Check or open settings"
            page == rehearsalPageIndex -> "Start Missing practice"
            else -> "Continue"
        }
        indicator.text = (0 until pages.childCount).joinToString("  ") { if (it == page) "●" else "○" }
    }

    private fun addGuidedPages() {
        recoveryCodePageIndex = pages.childCount
        stepIds += "recovery_code"
        val codes = guidedPage("YOUR RECOVERY CODE", "Choose four digits you will remember.", "This code tells Stolen Guard that a real recovery request came from you. You will use the same four digits for both Missing and Stolen mode.")
        trigger = codeField("4-digit Recovery Code")
        confirmTrigger = codeField("Repeat Recovery Code")
        codes.addView(trigger); codes.addView(confirmTrigger)

        missingStoryPageIndex = pages.childCount
        stepIds += "missing_story"
        val missingStory = guidedPage("READ THIS · MISSING MODE", "When your phone is nearby but you cannot see it.", "Ask anyone around you to send this text message to your phone:")
        missingExample = commandExample("MISSING 1234")
        missingStory.addView(missingExample)
        missingStory.addView(storyNote("Those four digits are your Recovery Code. Your phone will ring through silent mode and pulse its torch so you can find it."))

        stolenStoryPageIndex = pages.childCount
        stepIds += "stolen_story"
        val stolenStory = guidedPage("READ THIS · STOLEN MODE", "When your phone may be in unsafe hands.", "Ask a friend to send this text message to your phone:")
        stolenExample = commandExample("STOLEN 1234")
        stolenStory.addView(stolenExample)
        stolenStory.addView(storyNote("Use that same Recovery Code. Stolen mode responds more strongly: it locks the screen, raises the alarm, flashes the torch and shows your recovery contacts."))

        ownerPinPageIndex = pages.childCount
        stepIds += "owner_pin"
        val owner = guidedPage("YOUR OWNER PIN", "Only you should stop recovery.", "After a valid text arrives, the phone enters recovery mode. Create a separate six-digit Owner PIN that stops the alarm when the phone is safely back with you.")
        key = codeField("6-digit Owner PIN")
        confirmKey = codeField("Repeat Owner PIN")
        owner.addView(key); owner.addView(confirmKey)

        safeguardStartIndex = pages.childCount
        listOf(
            Triple("PHONE PERMISSIONS", "Allow recovery essentials.", "Allow SMS reception, camera for the torch, and notifications where requested. These let the app receive your command and alert you."),
            Triple("SCREEN LOCK", "Allow screen locking.", "Activate device administrator access so Stolen Guard can lock the phone during a stolen-phone response."),
            Triple("SOUND ACCESS", "Allow Do Not Disturb access.", "Allow the alarm to sound when Do Not Disturb is active."),
            Triple("FULL-SCREEN ALERT", "Show recovery when needed.", "Allow full-screen alerts where Android supports this setting."),
            Triple("BACKGROUND RELIABILITY", "Keep recovery available.", "Allow Stolen Guard to run without battery optimization so Android is less likely to interrupt recovery."),
        ).forEach { (label, title, body) -> guidedPage(label, title, body) }
        stepIds += listOf("permissions", "screen_lock", "sound", "full_screen", "battery")
        safeguardEndIndex = pages.childCount - 1

        rehearsalPageIndex = pages.childCount
        stepIds += "missing_rehearsal"
        val rehearsal = guidedPage("READY FOR A REAL PRACTICE", "Now prove your Owner PIN works.", "Missing mode will begin after a five-second countdown. Find the Owner PIN box on the recovery screen and enter the six digits you just created.")
        rehearsal.addView(storyNote("The ringtone and torch are part of this safe practice. They stop as soon as your Owner PIN is accepted."))
        addAdaptiveRecoveryPage()
        manufacturerProtection = ManufacturerPowerProtection.detect(this)
            ?.takeUnless { ProtectionRepository(this).manufacturerPowerStatus == ManufacturerPowerStatus.UNAVAILABLE_ON_DEVICE }
        manufacturerProtection?.let { capability ->
            manufacturerPageIndex = pages.childCount
            stepIds += "manufacturer_power"
            val protectionPage = guidedPage("POWER-OFF PROTECTION", "Protect the phone before an SMS arrives.", "${capability.manufacturer} may provide ${capability.featureName}. Android protects this setting, so you will enable it personally and verify it with one safe lock-screen test.")
            protectionPage.addView(TextView(this).apply { text = capability.directions; textSize = 15f; setTextColor(getColor(R.color.paper)); setPadding(0, 8, 0, 16) })
            protectionPage.addView(Button(this).apply { text = "Open ${capability.manufacturer} security settings"; isAllCaps = false; setOnClickListener { openSafely(capability.settingsIntent, "manufacturer_power") } })
            manufacturerVerified = CheckBox(this).apply {
                text = "I locked the phone and Power off required authentication"
                setTextColor(getColor(R.color.paper))
                isChecked = true
            }
            protectionPage.addView(manufacturerVerified)
            protectionPage.addView(TextView(this).apply {
                text = "This confirmation starts selected. Untick it if you have not completed the lock-screen test."
                textSize = 13f; setTextColor(getColor(R.color.paper_muted)); setPadding(0, 8, 0, 12)
            })
            protectionPage.addView(Button(this).apply {
                text = "This option is not on my phone"; isAllCaps = false
                setOnClickListener {
                    ProtectionRepository(this@OnboardingActivity).saveManufacturerPowerStatus(ManufacturerPowerStatus.UNAVAILABLE_ON_DEVICE)
                    showPage(pages.displayedChild + 1)
                }
            })
        }
        XiaomiRecoveryCapability.detect(this)?.let { capability ->
            xiaomiPageIndex = pages.childCount
            stepIds += "xiaomi_recovery"
            val repository = ProtectionRepository(this)
            val xiaomiPage = guidedPage(
                "XIAOMI OFFLINE RECOVERY",
                "Keep more recovery paths alive.",
                "This Xiaomi does not expose password-before-power-off as a standard app setting. Instead, confirm every recovery service available on this HyperOS device.",
            )
            xiaomiPage.addView(TextView(this).apply {
                text = "Enable Xiaomi Find Device, Google Offline Device Lock, and Find Hub offline finding. These system services can preserve recovery options when Stolen Guard has no internet."
                textSize = 15f; setTextColor(getColor(R.color.paper)); setPadding(0, 8, 0, 16)
            })
            xiaomiPage.addView(Button(this).apply {
                text = if (capability.findDeviceInstalled) "Open Xiaomi account & Find Device" else "Open Xiaomi settings"
                isAllCaps = false; setOnClickListener { openSafely(capability.xiaomiSettingsIntent, "xiaomi_find_device") }
            })
            xiaomiPage.addView(Button(this).apply {
                text = "Open Android theft protection"; isAllCaps = false
                setOnClickListener { openSafely(capability.androidSecurityIntent, "xiaomi_theft_protection") }
            })
            xiaomiChecks = listOf(
                CheckBox(this).apply { text = "Xiaomi Find Device is enabled"; isChecked = !repository.xiaomiRecoveryReviewed || repository.xiaomiFindDeviceVerified },
                CheckBox(this).apply { text = "Offline Device Lock is enabled"; isChecked = !repository.xiaomiRecoveryReviewed || repository.xiaomiOfflineLockVerified },
                CheckBox(this).apply { text = "Find Hub offline finding is enabled"; isChecked = !repository.xiaomiRecoveryReviewed || repository.xiaomiOfflineFindingVerified },
            ).onEach { check -> check.setTextColor(getColor(R.color.paper)); xiaomiPage.addView(check) }
            xiaomiPage.addView(TextView(this).apply {
                text = "These manual confirmations start selected. Untick anything you did not enable or cannot find. Android does not expose these protected switch values to third-party apps."
                textSize = 13f; setTextColor(getColor(R.color.paper_muted)); setPadding(0, 12, 0, 0)
            })
        }
    }

    private fun addAdaptiveRecoveryPage() {
        val repository = ProtectionRepository(this)
        val profile = repository.deviceCapabilityProfileJson
            ?.let(DeviceCapabilityProfile::fromJson)
            ?: DeviceCapabilityScanner.scan(this).also { repository.saveDeviceCapabilityProfile(it.toJson()) }
        val guidance = AdaptiveRecoveryGuidanceFactory.create(this, profile)
        adaptivePageIndex = pages.childCount
        stepIds += "adaptive_recovery"
        val page = guidedPage(guidance.label, guidance.title, guidance.explanation)
        page.addView(TextView(this).apply {
            text = "Detected: ${profile.manufacturer} ${profile.model} · Android API ${profile.androidApi}${if (profile.isLowRamDevice) " · Low-memory device" else ""}"
            textSize = 13f; setTextColor(getColor(R.color.gold)); setPadding(0, 0, 0, 16)
        })
        guidance.actions.forEach { action ->
            page.addView(Button(this).apply {
                text = action.label; isAllCaps = false
                setOnClickListener { openSafely(action.intent, "adaptive_${profile.family.name.lowercase()}") }
            })
        }
        adaptiveChecks = guidance.checklist.map { item ->
            CheckBox(this).apply {
                text = item
                setTextColor(getColor(R.color.paper))
                val batteryConfirmed = item == "Battery exemption is active" &&
                    getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
                isChecked = true
                isEnabled = !batteryConfirmed
                page.addView(this)
            }
        }
        page.addView(TextView(this).apply {
            text = "These manual confirmations start selected. Untick any control you did not enable or could not find; device menus vary by software version."
            textSize = 13f; setTextColor(getColor(R.color.paper_muted)); setPadding(0, 12, 0, 0)
        })
    }

    private fun guidedPage(label: String, title: String, body: String): LinearLayout {
        val scroll = android.widget.ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (36 * resources.displayMetrics.density).toInt(), 0, 20)
        }
        fun line(textValue: String, size: Float, color: Int) = TextView(this).apply {
            text = textValue; textSize = size; setTextColor(getColor(color)); setPadding(0, 0, 0, (18 * resources.displayMetrics.density).toInt())
        }
        content.addView(line(label, 12f, R.color.gold))
        content.addView(line(title, 28f, R.color.paper).apply { typeface = resources.getFont(R.font.fraunces) })
        content.addView(line(body, 16f, R.color.paper_muted))
        scroll.addView(content); pages.addView(scroll)
        return content
    }

    private fun commandExample(value: String) = TextView(this).apply {
        text = value
        textSize = 24f
        typeface = android.graphics.Typeface.MONOSPACE
        setTextColor(getColor(R.color.paper))
        setBackgroundResource(R.drawable.bg_brass_notice)
        gravity = android.view.Gravity.CENTER
        setPadding(16, 20, 16, 20)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (16 * resources.displayMetrics.density).toInt() }
    }

    private fun storyNote(value: String) = TextView(this).apply {
        text = value
        textSize = 16f
        setTextColor(getColor(R.color.paper))
        setLineSpacing(0f, 1.18f)
        setPadding(0, 8, 0, 16)
    }

    private fun codeField(hintText: String) = EditText(this).apply {
        hint = hintText; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        setBackgroundResource(R.drawable.bg_input); setTextColor(getColor(R.color.paper)); setHintTextColor(getColor(R.color.paper_muted))
        val pad = (16 * resources.displayMetrics.density).toInt(); setPadding(pad, 0, pad, 0)
        layoutParams = LinearLayout.LayoutParams(-1, (56 * resources.displayMetrics.density).toInt()).apply { bottomMargin = pad / 2 }
    }

    private fun advance() {
        when (pages.displayedChild) {
            3 -> {
                ProtectionRepository(this).saveAnonymousStatistics(statistics.isChecked)
                FirebaseRuntime.setDiagnosticsConsent(this, statistics.isChecked)
                showPage(recoveryCodePageIndex)
            }
            recoveryCodePageIndex -> {
                val code = trigger.text.toString()
                if (!code.matches(Regex("[0-9]{4}"))) { trigger.error = "Enter exactly four digits"; return }
                if (code != confirmTrigger.text.toString()) { confirmTrigger.error = "Recovery Codes do not match"; return }
                missingExample.text = "MISSING $code"
                stolenExample.text = "STOLEN $code"
                showPage(missingStoryPageIndex)
            }
            missingStoryPageIndex -> showPage(stolenStoryPageIndex)
            stolenStoryPageIndex -> showPage(ownerPinPageIndex)
            ownerPinPageIndex -> {
                val code = trigger.text.toString()
                val ownerPin = key.text.toString()
                if (!code.matches(Regex("[0-9]{4}"))) { showPage(recoveryCodePageIndex); return }
                if (!ownerPin.matches(Regex("[0-9]{6}"))) { key.error = "Enter exactly six digits"; return }
                if (ownerPin != confirmKey.text.toString()) { confirmKey.error = "Owner PINs do not match"; return }
                ProtectionRepository(this).saveConfiguration(code.toCharArray(), ownerPin.toCharArray())
                trigger.text.clear(); confirmTrigger.text.clear(); key.text.clear(); confirmKey.text.clear()
                showPage(safeguardStartIndex)
            }
            in safeguardStartIndex..safeguardEndIndex -> advanceSafeguard()
            rehearsalPageIndex -> startOnboardingDrill(RecoveryMode.MISSING)
            adaptivePageIndex -> {
                if (adaptiveChecks.none(CheckBox::isChecked)) {
                    Toast.makeText(this, "Complete at least one available recovery safeguard before continuing.", Toast.LENGTH_LONG).show()
                    return
                }
                ProtectionRepository(this).saveAdaptiveRecoveryReviewed(true)
                if (pages.displayedChild == pages.childCount - 1) finishOnboarding() else showPage(pages.displayedChild + 1)
            }
            manufacturerPageIndex -> {
                if (manufacturerVerified?.isChecked != true) {
                    Toast.makeText(this, "Complete the lock-screen test, or choose ‘This option is not on my phone’.", Toast.LENGTH_LONG).show()
                    return
                }
                ProtectionRepository(this).saveManufacturerPowerStatus(ManufacturerPowerStatus.VERIFIED_BY_OWNER)
                if (pages.displayedChild == pages.childCount - 1) finishOnboarding() else showPage(pages.displayedChild + 1)
            }
            xiaomiPageIndex -> {
                if (xiaomiChecks.none(CheckBox::isChecked)) {
                    Toast.makeText(this, "Confirm at least one available Xiaomi or Google recovery service.", Toast.LENGTH_LONG).show()
                    return
                }
                ProtectionRepository(this).saveXiaomiRecovery(
                    xiaomiChecks[0].isChecked,
                    xiaomiChecks[1].isChecked,
                    xiaomiChecks[2].isChecked,
                )
                if (pages.displayedChild == pages.childCount - 1) finishOnboarding() else showPage(pages.displayedChild + 1)
            }
            else -> showPage(pages.displayedChild + 1)
        }
    }

    private fun advanceSafeguard() {
        val page = pages.displayedChild
        val ready = when (page) {
            safeguardStartIndex -> listOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.CAMERA).all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } && (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
            safeguardStartIndex + 1 -> getSystemService(DevicePolicyManager::class.java).isAdminActive(ComponentName(this, StolenGuardAdminReceiver::class.java))
            safeguardStartIndex + 2 -> getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
            safeguardStartIndex + 3 -> Build.VERSION.SDK_INT < 34 || getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
            else -> getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        }
        if (ready) {
            showPage(page + 1)
            return
        }
        val directions = when (page) {
            safeguardStartIndex -> "Android will ask for SMS, camera and notification access. Tap Allow for each one. If you see App info, open Permissions and allow them there."
            safeguardStartIndex + 1 -> "On the next screen, tap Activate. This lets Stolen Guard lock your phone when a stolen-phone command arrives."
            safeguardStartIndex + 2 -> "Find Stolen Guard in the list and allow Do Not Disturb access. Then return to this app."
            safeguardStartIndex + 3 -> "Turn on permission for full-screen alerts, then return to Stolen Guard."
            else -> "Choose Allow to let Stolen Guard work in the background, then return to this app."
        }
        AlertDialog.Builder(this)
            .setTitle("One quick step")
            .setMessage(directions)
            .setPositiveButton("I’m ready") { _, _ -> openSafeguard(page) }
            .setNegativeButton("Not yet", null)
            .show()
    }

    private fun openSafeguard(page: Int) {
        val packageUri = Uri.parse("package:$packageName")
        when (page) {
            safeguardStartIndex -> {
                val permissions = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.CAMERA)
                if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
                val missing = permissions.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                if (guided) startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
                else { guided = true; requestPermissions(missing.toTypedArray(), 100) }
            }
            safeguardStartIndex + 1 -> startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(this, StolenGuardAdminReceiver::class.java)))
            safeguardStartIndex + 2 -> startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            safeguardStartIndex + 3 -> if (Build.VERSION.SDK_INT >= 34) startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri))
            safeguardStartIndex + 4 -> startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri))
        }
        Toast.makeText(this, "Return here after allowing access, then tap Continue.", Toast.LENGTH_LONG).show()
    }

    private fun startOnboardingDrill(mode: RecoveryMode) {
        val message = TextView(this).apply {
            setPadding(56, 12, 56, 8)
            textSize = 18f
            text = "Starting in 5…"
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (mode == RecoveryMode.MISSING) "Missing practice" else "Optional Stolen practice")
            .setView(message)
            .setNegativeButton("Cancel", null)
            .create()
        val timer = object : CountDownTimer(5_000, 1_000) {
            override fun onTick(remaining: Long) {
                message.text = "Starting in ${(remaining + 999) / 1_000}…\nRemember your six-digit Owner PIN."
            }
            override fun onFinish() {
                if (!dialog.isShowing) return
                dialog.dismiss()
                getPreferences(MODE_PRIVATE).edit().putString(REHEARSAL_STATE, if (mode == RecoveryMode.MISSING) "missing_running" else "stolen_running").apply()
                ProtectionRepository(this@OnboardingActivity).setRecoveryActive(true, mode, drill = true)
                RecoveryEventStore(this@OnboardingActivity).record(RecoveryEvent(EventClass.DRILL, "${mode.name} drill started", "Started during first setup"))
                startForegroundService(RecoveryService.startIntent(this@OnboardingActivity))
            }
        }
        dialog.setOnShowListener { timer.start() }
        dialog.setOnDismissListener { timer.cancel() }
        dialog.show()
    }

    override fun onResume() {
        super.onResume()
        if (!::pages.isInitialized || ProtectionRepository(this).isRecoveryActive) return
        when (getPreferences(MODE_PRIVATE).getString(REHEARSAL_STATE, null)) {
            "missing_running" -> {
                getPreferences(MODE_PRIVATE).edit().putString(REHEARSAL_STATE, "missing_done").apply()
                AlertDialog.Builder(this)
                    .setTitle("Missing practice complete")
                    .setMessage("Your Owner PIN stopped the recovery response. Would you like to feel the stronger Stolen mode now?")
                    .setPositiveButton("Try Stolen mode") { _, _ -> startOnboardingDrill(RecoveryMode.STOLEN) }
                    .setNegativeButton("Not now") { _, _ -> showPage(rehearsalPageIndex + 1) }
                    .setCancelable(false)
                    .show()
            }
            "stolen_running" -> {
                getPreferences(MODE_PRIVATE).edit().remove(REHEARSAL_STATE).apply()
                AlertDialog.Builder(this)
                    .setTitle("Practice complete")
                    .setMessage("You now know how to start and stop both recovery modes.")
                    .setPositiveButton("Continue setup") { _, _ -> showPage(rehearsalPageIndex + 1) }
                    .setCancelable(false)
                    .show()
            }
        }
    }

    private fun finishOnboarding() {
        ProtectionRepository(this).apply {
            saveAnonymousStatistics(statistics.isChecked)
            completeOnboarding()
        }
        FirebaseRuntime.setDiagnosticsConsent(this, statistics.isChecked)
        getPreferences(MODE_PRIVATE).edit().remove("setup_step_id").remove(REHEARSAL_STATE).apply()
        startActivity(Intent(this, MainActivity::class.java))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("setup_page", pages.displayedChild)
        outState.putString("setup_step_id", stepIds[pages.displayedChild])
        outState.putBoolean("permissions_requested", guided)
        super.onSaveInstanceState(outState)
    }

    companion object {
        private const val REHEARSAL_STATE = "onboarding_rehearsal_state"
    }

}
