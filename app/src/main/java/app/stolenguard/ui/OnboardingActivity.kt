package app.stolenguard.ui

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.Manifest
import android.app.NotificationManager
import android.os.CountDownTimer
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.ViewFlipper
import android.widget.Switch
import android.widget.Toast
import app.stolenguard.R
import app.stolenguard.admin.StolenGuardAdminReceiver
import app.stolenguard.data.ProtectionRepository
import app.stolenguard.firebase.FirebaseRuntime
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
    private var storiesPageIndex = 5
    private var safeguardStartIndex = 6
    private var safeguardEndIndex = 6
    private var rehearsalPageIndex = 7
    private var savedCode = ""
    private var protectionsBody: TextView? = null
    private var protectionsProgress: ProgressBar? = null
    private val safeguardRows = mutableListOf<Pair<Int, Pair<TextView, Button>>>()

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
        if (index != recoveryCodePageIndex) {
            currentFocus?.clearFocus()
            (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                ?.hideSoftInputFromWindow(window.decorView.windowToken, 0)
        }
        updateControls()
    }

    private fun updateControls() {
        val page = pages.displayedChild
        back.visibility = if (page == 0) View.GONE else View.VISIBLE
        gap.visibility = back.visibility
        next.text = when {
            page == pages.childCount - 1 -> "Finish setup"
            page == rehearsalPageIndex -> "Start the test"
            else -> "Continue"
        }
        indicator.text = (0 until pages.childCount).joinToString("  ") { if (it == page) "●" else "○" }
    }

    private fun addGuidedPages() {
        // One codes page: the 4-digit code that starts recovery and the separate
        // 6-digit Owner PIN that stops it. Fewer pages, one decision at a time.
        recoveryCodePageIndex = pages.childCount
        stepIds += "recovery_code"
        val codes = guidedPage("YOUR TWO CODES", "Choose your codes.", "One starts the alarm. One stops it.")
        codes.addView(subHeading("4-digit code · starts the alarm"))
        codes.addView(hintText("Send this with STOLEN or MISSING to start the alarm."))
        trigger = codeField("4-digit code that starts the alarm")
        confirmTrigger = codeField("Repeat the 4-digit code")
        codes.addView(trigger); codes.addView(confirmTrigger)
        codes.addView(subHeading("6-digit PIN · stops the alarm"))
        codes.addView(hintText("Type this on the recovery screen to turn it all off. Only you know it."))
        key = codeField("6-digit PIN that stops the alarm")
        confirmKey = codeField("Repeat the 6-digit PIN")
        codes.addView(key); codes.addView(confirmKey)

        // Both commands on one page, with the caller's place in each story.
        storiesPageIndex = pages.childCount
        stepIds += "missing_story"
        val stories = guidedPage("WHAT A FRIEND SENDS", "Two different texts, two different helps.", "Anyone can text these. No internet needed.")
        missingExample = commandExample("MISSING 1234")
        stories.addView(missingExample)
        stories.addView(storyNote("Phone nearby? It rings and pulses the torch."))
        stolenExample = commandExample("STOLEN 1234")
        stories.addView(stolenExample)
        stories.addView(storyNote("Phone taken? It locks, alarms and shows who to call."))

        // All protections on ONE optional page. Nothing here blocks setup:
        // every item can be finished later in the Protection tab.
        safeguardStartIndex = pages.childCount
        safeguardEndIndex = safeguardStartIndex
        stepIds += "protections"
        addProtectionsPage()

        rehearsalPageIndex = pages.childCount
        stepIds += "missing_rehearsal"
        val rehearsal = guidedPage("PRACTICE RUN", "Let’s test how it works.", "We’ll pretend your phone is lost. Hear it once — then type your 6-digit PIN to stop it.")
        rehearsal.addView(storyNote("Too loud? Turn the volume down. Your PIN stops it any time."))
        rehearsal.addView(Button(this).apply {
            text = "Skip for now"; isAllCaps = false
            setBackgroundResource(R.drawable.bg_secondary_button); setTextColor(getColor(R.color.paper))
            fontVariationSettings = "'wght' 650"
            setOnClickListener { showPage(rehearsalPageIndex + 1) }
        })
        // Final page. Manufacturer power-off protection, Xiaomi offline
        // recovery and the adaptive per-device checklist all live in the
        // Protection tab after setup — they no longer block first run.
        stepIds += "armed"
        val done = guidedPage("YOU'RE ARMED", "Stolen Guard is quietly ready.", "Text MISSING or STOLEN plus your code, from any phone.")
        done.addView(storyNote("Extra safety steps are in Protection whenever you’re ready. You’re all set now."))
    }

    private fun subHeading(value: String) = TextView(this).apply {
        text = value; textSize = 15f; setTextColor(getColor(R.color.paper)); setPadding(0, 20, 0, 4)
        fontVariationSettings = "'wght' 650"
    }

    private fun hintText(value: String) = TextView(this).apply {
        text = value; textSize = 13.5f; setTextColor(getColor(R.color.paper_muted)); setPadding(0, 0, 0, 10)
        fontVariationSettings = "'wght' 470"
    }

    /**
     * The single, optional protections page. Guidance is adapted to the
     * detected phone family (Samsung, Xiaomi, Transsion, stock Android, …)
     * via [AdaptiveRecoveryGuidanceFactory], but nothing here gates setup.
     */
    private fun addProtectionsPage() {
        val repository = ProtectionRepository(this)
        val profile = repository.deviceCapabilityProfileJson
            ?.let(DeviceCapabilityProfile::fromJson)
            ?: DeviceCapabilityScanner.scan(this).also { repository.saveDeviceCapabilityProfile(it.toJson()) }
        val guidance = AdaptiveRecoveryGuidanceFactory.create(this, profile)
        val page = guidedPage(
            "RECOMMENDED SAFETY STEPS",
            "Finish these safety steps.",
            "Finish these to be fully safe.",
        )
        protectionsBody = page.getChildAt(2) as? TextView
        val kinds = listOf(
            "Android access" to "Receive your text",
            "Lock the screen right away" to "Locks the phone",
            "Loud even on silent" to "Rings loudly even if the phone is silent",
            "Show over the lock screen" to "Appears even on the locked screen",
            "Keep working in battery saver" to "Your phone won’t close it to save battery",
        )
        kinds.forEachIndexed { kind, (title, subtitle) ->
            if (kind == 3 && Build.VERSION.SDK_INT < 34) return@forEachIndexed
            page.addView(safeguardRow(kind, title, subtitle))
        }
        protectionsProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = safeguardRows.size
            progress = 0
            progressDrawable = getDrawable(R.drawable.bg_protection_progress)
            layoutParams = LinearLayout.LayoutParams(-1, (6 * resources.displayMetrics.density).toInt()).apply {
                bottomMargin = (12 * resources.displayMetrics.density).toInt()
            }
        }
        page.addView(protectionsProgress)
        // Detail on demand only: the per-phone guidance used to fill this page.
        page.addView(Button(this).apply {
            text = "Why these matter on this phone"; isAllCaps = false
            setBackgroundResource(R.drawable.bg_secondary_button); setTextColor(getColor(R.color.paper))
            fontVariationSettings = "'wght' 650"
            setOnClickListener {
                this@OnboardingActivity.showAppDialog(
                    "For this ${profile.manufacturer.replaceFirstChar { it.titlecase() }} phone",
                    guidance.explanation + "\n\nAlso check:\n• " + guidance.checklist.joinToString("\n• "),
                    "Got it",
                )
            }
        })
        refreshSafeguardRows()
    }

    private fun safeguardRow(kind: Int, title: String, subtitle: String): LinearLayout {
        val status = TextView(this).apply {
            textSize = 13f; fontVariationSettings = "'wght' 650"
            gravity = android.view.Gravity.CENTER
            setBackgroundResource(R.drawable.bg_status_pending)
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = (6 * resources.displayMetrics.density).toInt() }
        }
        val button = Button(this).apply {
            text = "Open"; isAllCaps = false
            setBackgroundResource(R.drawable.bg_secondary_button); setTextColor(getColor(R.color.paper))
            fontVariationSettings = "'wght' 650"
            setOnClickListener { openSafeguardKind(kind) }
        }
        safeguardRows += kind to (status to button)
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            addView(TextView(this@OnboardingActivity).apply {
                text = title; textSize = 15f; setTextColor(getColor(R.color.paper))
                fontVariationSettings = "'wght' 620"
            })
            addView(TextView(this@OnboardingActivity).apply {
                text = subtitle; textSize = 13f; setTextColor(getColor(R.color.paper_muted))
                fontVariationSettings = "'wght' 470"; setPadding(0, 4, 0, 0)
            })
            addView(status)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            val vertical = (8 * resources.displayMetrics.density).toInt()
            setPadding(0, vertical, 0, vertical)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            addView(texts)
            addView(button)
        }
    }

    private fun refreshSafeguardRows() {
        var readyCount = 0
        safeguardRows.forEach { (kind, views) ->
            val ready = safeguardReady(kind)
            if (ready) readyCount++
            views.first.text = if (ready) "Ready ✓" else "Not yet"
            // Unfinished steps carry the gold attention color; finished ones stay muted.
            views.first.setTextColor(getColor(if (ready) R.color.safe else R.color.gold))
            views.first.setBackgroundResource(if (ready) R.drawable.bg_status_ready else R.drawable.bg_status_pending)
            views.second.text = if (ready) "Ready" else "Open"
            views.second.isEnabled = !ready
            views.second.setBackgroundResource(if (ready) R.drawable.bg_secondary_button else R.drawable.bg_undone_button)
            views.second.setTextColor(getColor(if (ready) R.color.paper_muted else R.color.ink))
        }
        val total = safeguardRows.size
        protectionsProgress?.apply { max = total; progress = readyCount }
        protectionsBody?.text = when {
            total == 0 -> "Finish these to be fully safe."
            readyCount == total -> "All done — fully protected."
            else -> "$readyCount of $total ready. Finish the rest to be fully protected."
        }
    }

    private fun safeguardReady(kind: Int) = when (kind) {
        0 -> listOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.CAMERA).all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } && (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        1 -> getSystemService(DevicePolicyManager::class.java).isAdminActive(ComponentName(this, StolenGuardAdminReceiver::class.java))
        2 -> getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
        3 -> Build.VERSION.SDK_INT < 34 || getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        else -> getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
    }

    private fun styleAppDialog(dialog: AlertDialog) {
        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_modal)
    }

    /** Custom modal (dialog_app layout) used instead of stock platform dialogs. */
    private fun showAppDialog(
        title: String,
        message: String,
        positiveText: String,
        onPositive: (() -> Unit)? = null,
        negativeText: String? = null,
        onNegative: (() -> Unit)? = null,
    ) {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_app)
        dialog.findViewById<TextView>(R.id.dialog_title).text = title
        dialog.findViewById<TextView>(R.id.dialog_message).text = message
        dialog.findViewById<Button>(R.id.dialog_positive).apply {
            text = positiveText
            setOnClickListener { dialog.dismiss(); onPositive?.invoke() }
        }
        val negative = dialog.findViewById<Button>(R.id.dialog_negative)
        if (negativeText == null) {
            negative.visibility = View.GONE
        } else {
            negative.visibility = View.VISIBLE
            negative.text = negativeText
            negative.setOnClickListener { dialog.dismiss(); onNegative?.invoke() }
        }
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        dialog.window?.attributes = dialog.window?.attributes?.apply {
            width = (resources.displayMetrics.widthPixels * 0.88).toInt()
        }
        dialog.show()
    }

    private fun guidedPage(label: String, title: String, body: String): LinearLayout {
        val scroll = android.widget.ScrollView(this).apply { isFillViewport = true }
        // Short phones (height < 720dp, e.g. smaller Tecno screens) get tighter
        // spacing so titles and input boxes stay balanced above the keyboard.
        val compact = resources.displayMetrics.heightPixels / resources.displayMetrics.density < 720f
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, ((if (compact) 18 else 36) * resources.displayMetrics.density).toInt(), 0, 20)
        }
        fun line(textValue: String, size: Float, color: Int) = TextView(this).apply {
            text = textValue; textSize = size; setTextColor(getColor(color)); setPadding(0, 0, 0, ((if (compact) 12 else 18) * resources.displayMetrics.density).toInt())
            fontVariationSettings = when {
                size >= 24f -> "'opsz' 100, 'wght' 600, 'SOFT' 0, 'WONK' 0"
                size <= 13f -> "'wght' 720"
                else -> "'wght' 470"
            }
        }
        content.addView(line(label, 12f, R.color.gold))
        content.addView(line(title, if (compact) 24f else 28f, R.color.paper).apply { typeface = resources.getFont(R.font.fraunces) })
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
        fontVariationSettings = "'wght' 500"
    }

    private fun codeField(hintText: String) = EditText(this).apply {
        hint = hintText; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        setBackgroundResource(R.drawable.bg_input); setTextColor(getColor(R.color.paper)); setHintTextColor(getColor(R.color.paper_muted))
        val pad = (16 * resources.displayMetrics.density).toInt(); setPadding(pad, 0, pad, 0)
        val fieldHeightDp = if (resources.displayMetrics.heightPixels / resources.displayMetrics.density < 720f) 50 else 56
        layoutParams = LinearLayout.LayoutParams(-1, (fieldHeightDp * resources.displayMetrics.density).toInt()).apply { bottomMargin = pad / 2 }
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
                val ownerPin = key.text.toString()
                if (!code.matches(Regex("[0-9]{4}"))) { trigger.error = "Enter exactly four digits"; return }
                if (code != confirmTrigger.text.toString()) { confirmTrigger.error = "Your two codes don’t match — type them again"; return }
                if (!ownerPin.matches(Regex("[0-9]{6}"))) { key.error = "Enter exactly six digits"; return }
                if (ownerPin != confirmKey.text.toString()) { confirmKey.error = "Your two PINs don’t match — type them again"; return }
                savedCode = code
                missingExample.text = "MISSING $code"
                stolenExample.text = "STOLEN $code"
                ProtectionRepository(this).saveConfiguration(code.toCharArray(), ownerPin.toCharArray())
                trigger.text.clear(); confirmTrigger.text.clear(); key.text.clear(); confirmKey.text.clear()
                showPage(storiesPageIndex)
            }
            storiesPageIndex -> showPage(safeguardStartIndex)
            safeguardStartIndex -> {
                ProtectionRepository(this).saveAdaptiveRecoveryReviewed(true)
                showPage(rehearsalPageIndex)
            }
            rehearsalPageIndex -> startOnboardingDrill(RecoveryMode.MISSING)
            pages.childCount - 1 -> finishOnboarding()
            else -> showPage(pages.displayedChild + 1)
        }
    }

    private fun openSafeguardKind(kind: Int) {
        if (safeguardReady(kind)) {
            Toast.makeText(this, "This one is ready.", Toast.LENGTH_SHORT).show()
            return
        }
        val directions = when (kind) {
            0 -> "Your phone will ask for permission to receive texts, use the torch, and show alerts. Tap Allow for each one. If you land on App info, tap Permissions and allow them there for Stolen Guard."
            1 -> "Find Stolen Guard on the list, tap it, then tap Activate. This lets Stolen Guard lock your phone right away when a STOLEN text arrives. Then come back here."
            2 -> "In the list, scroll to Stolen Guard, tap it and turn it on so it can ring even on silent. Then come back here."
            3 -> "Scroll to Stolen Guard and turn on the permission that lets it show over the lock screen. Then come back here."
            else -> "Tap Allow so Stolen Guard can keep working in the background. Then come back here."
        }
        showAppDialog("One quick step", directions, "I’m ready", { doOpenSafeguard(kind) }, "Not yet")
    }

    private fun doOpenSafeguard(kind: Int) {
        val packageUri = Uri.parse("package:$packageName")
        when (kind) {
            0 -> {
                val permissions = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.CAMERA)
                if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
                val missing = permissions.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                if (guided) openSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri), "sms_permissions")
                else { guided = true; requestPermissions(missing.toTypedArray(), 100) }
            }
            1 -> openSafely(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(this, StolenGuardAdminReceiver::class.java)), "device_admin")
            2 -> openSafely(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "dnd_access")
            3 -> if (Build.VERSION.SDK_INT >= 34) openSafely(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri), "full_screen_access")
            else -> openSafely(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri), "battery_exemption")
        }
        Toast.makeText(this, "Come back here after you allow it — you’ll see the tick appear.", Toast.LENGTH_LONG).show()
    }

    private fun startOnboardingDrill(mode: RecoveryMode) {
        val message = TextView(this).apply {
            setPadding(56, 12, 56, 8)
            textSize = 18f
            text = "Starting in 5…"
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (mode == RecoveryMode.MISSING) "Practice test: phone nearby" else "Optional practice test: phone stolen")
            .setView(message)
            .setNegativeButton("Cancel", null)
            .create()
        val timer = object : CountDownTimer(5_000, 1_000) {
            override fun onTick(remaining: Long) {
                message.text = "Starting in ${(remaining + 999) / 1_000}…\nRemember your 6-digit PIN."
            }
            override fun onFinish() {
                if (!dialog.isShowing) return
                dialog.dismiss()
                getPreferences(MODE_PRIVATE).edit().putString(REHEARSAL_STATE, if (mode == RecoveryMode.MISSING) "missing_running" else "stolen_running").apply()
                ProtectionRepository(this@OnboardingActivity).setRecoveryActive(true, mode, drill = true)
                RecoveryEventStore(this@OnboardingActivity).record(RecoveryEvent(EventClass.DRILL, "Practice test started", "Started during first setup"))
                startForegroundService(RecoveryService.startIntent(this@OnboardingActivity))
            }
        }
        styleAppDialog(dialog)
        dialog.setOnShowListener { timer.start() }
        dialog.setOnDismissListener { timer.cancel() }
        dialog.show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshSafeguardRows()
    }

    override fun onResume() {
        super.onResume()
        if (!::pages.isInitialized || ProtectionRepository(this).isRecoveryActive) return
        refreshSafeguardRows()
        when (getPreferences(MODE_PRIVATE).getString(REHEARSAL_STATE, null)) {
            "missing_running" -> {
                getPreferences(MODE_PRIVATE).edit().putString(REHEARSAL_STATE, "missing_done").apply()
                AlertDialog.Builder(this)
                    .setTitle("Test finished")
                    .setMessage("Your PIN stopped it. Want to try the louder Stolen test too?")
                    .setPositiveButton("Try it") { _, _ -> startOnboardingDrill(RecoveryMode.STOLEN) }
                    .setNegativeButton("Not now") { _, _ -> showPage(rehearsalPageIndex + 1) }
                    .setCancelable(false)
                    .show()
            }
            "stolen_running" -> {
                getPreferences(MODE_PRIVATE).edit().remove(REHEARSAL_STATE).apply()
                AlertDialog.Builder(this)
                    .setTitle("All tested")
                    .setMessage("You know how to start it — and stop it.")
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
