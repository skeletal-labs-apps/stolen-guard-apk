package app.stolenguard.ui

import android.Manifest
import android.content.pm.PackageManager
import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.widget.ViewFlipper
import android.app.NotificationManager
import app.stolenguard.R
import app.stolenguard.admin.StolenGuardAdminReceiver
import app.stolenguard.data.ProtectionRepository
import app.stolenguard.data.RecoveryMode
import app.stolenguard.data.RecoveryContacts
import app.stolenguard.firebase.FirebaseRuntime

class OnboardingActivity : Activity() {
    private lateinit var pages: ViewFlipper
    private lateinit var back: Button
    private lateinit var next: Button
    private lateinit var indicator: TextView
    private lateinit var skip: Button

    private lateinit var ownerName: EditText
    private lateinit var contact1Name: EditText
    private lateinit var contact1Phone: EditText
    private lateinit var contact2Name: EditText
    private lateinit var contact2Phone: EditText
    private lateinit var contact1Pick: Button
    private lateinit var contact2Pick: Button
    private lateinit var hiddenInput: EditText
    private lateinit var triggerBoxes: List<TextView>
    private lateinit var triggerRepeatBoxes: List<TextView>
    private lateinit var pinBoxes: List<TextView>
    private lateinit var pinRepeatBoxes: List<TextView>
    private lateinit var practiceStart: Button
    private lateinit var addContacts: Button
    private lateinit var practiceSkip: TextView
    private lateinit var safetyProgress: TextView
    private lateinit var safetyWarning: TextView
    private var safetyStep = 0
    private var tried = 0
    private data class Guide(val title: String, val reason: String, val instruction: String, val button: String)
    private val guides = listOf(
        Guide("Receive emergency texts", "SMS starts the alarm. Camera access lets the torch flash. Notifications show alerts.", "Tap Allow when asked.", "Allow access"),
        Guide("Lock your phone when it’s stolen", "Without this access, a STOLEN text can’t lock your screen.", "Android calls this Device Administrator. Tap Activate, then return here.", "Set up phone lock"),
        Guide("Sound the alarm on silent", "Do Not Disturb may silence your alarm without this access.", "Select Stolen Guard and allow Do Not Disturb access.", "Set up alarm sound"),
        Guide("Show alerts on the lock screen", "The recovery screen may stay hidden when your phone is locked.", "Allow full-screen alerts for Stolen Guard, then return here.", "Set up lock-screen alerts"),
        Guide("Keep protection running", "Battery saving may stop Stolen Guard from responding.", "Allow Stolen Guard to run in the background, then return here.", "Set up battery access")
    )

    private lateinit var triggerDigits: TextView
    private lateinit var pinDigits: TextView

    private val stepIds = listOf(
        "owner_name", "trusted_contact_1", "backup_contact",
        "trigger_code", "two_modes", "owner_pin", "deactivation",
        "safety_permissions", "practice_test", "armed", "add_contacts"
    )

    private var triggerEntered = ""
    private var triggerRepeatEntered = ""
    private var pinEntered = ""
    private var pinRepeatEntered = ""
    private var triggerActiveBox = 0
    private var pinActiveBox = 0
    private var ownerNameValue = ""
    private var contact1NameValue = ""
    private var contact1PhoneValue = ""
    private var contact2NameValue = ""
    private var contact2PhoneValue = ""
    private var practiceStarted = false
    private var practiceCompleted = false

    private val contactOneRequest = 2101
    private val contactTwoRequest = 2102
    private val manualContact = booleanArrayOf(false, false)

    private val TRIGGER_PAGE = 3
    private val PIN_PAGE = 5

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)

        pages = findViewById(R.id.onboarding_pages)
        back = findViewById(R.id.onboarding_back)
        next = findViewById(R.id.onboarding_next)
        indicator = findViewById(R.id.onboarding_indicator)
        skip = findViewById(R.id.onboarding_skip)

        ownerName = findViewById(R.id.onboarding_owner_name)
        contact1Name = findViewById(R.id.onboarding_contact1_name)
        contact1Phone = findViewById(R.id.onboarding_contact1_phone)
        contact2Name = findViewById(R.id.onboarding_contact2_name)
        contact2Phone = findViewById(R.id.onboarding_contact2_phone)
        contact1Pick = findViewById(R.id.onboarding_contact1_pick)
        contact2Pick = findViewById(R.id.onboarding_contact2_pick)
        hiddenInput = findViewById(R.id.hidden_input)
        triggerBoxes = listOf(R.id.trigger_box_1, R.id.trigger_box_2, R.id.trigger_box_3, R.id.trigger_box_4).map { findViewById(it) }
        triggerRepeatBoxes = listOf(R.id.trigger_repeat_box_1, R.id.trigger_repeat_box_2, R.id.trigger_repeat_box_3, R.id.trigger_repeat_box_4).map { findViewById(it) }
        pinBoxes = listOf(R.id.pin_box_1, R.id.pin_box_2, R.id.pin_box_3, R.id.pin_box_4, R.id.pin_box_5, R.id.pin_box_6).map { findViewById(it) }
        pinRepeatBoxes = listOf(R.id.pin_repeat_box_1, R.id.pin_repeat_box_2, R.id.pin_repeat_box_3, R.id.pin_repeat_box_4, R.id.pin_repeat_box_5, R.id.pin_repeat_box_6).map { findViewById(it) }
        practiceStart = findViewById(R.id.onboarding_practice_start)
        addContacts = findViewById(R.id.onboarding_add_contacts)
        practiceSkip = findViewById(R.id.onboarding_practice_skip)
        safetyProgress = findViewById(R.id.safety_progress)
        safetyWarning = findViewById(R.id.safety_warning)

        triggerDigits = findViewById(R.id.trigger_digits)
        pinDigits = findViewById(R.id.pin_digits)

        skip.visibility = View.GONE
        pages.inAnimation = android.view.animation.AnimationUtils.loadAnimation(this, R.anim.page_in)
        pages.outAnimation = android.view.animation.AnimationUtils.loadAnimation(this, R.anim.page_out)

        back.setOnClickListener { showPage(pages.displayedChild - 1) }
        next.setOnClickListener { advance() }
        findViewById<android.widget.CheckBox>(R.id.show_deactivation_code)
            .setOnCheckedChangeListener { _, _ -> updateBoxRows() }

        // Box click listeners for trigger code
        triggerBoxes.forEachIndexed { index, box ->
            box.setOnClickListener { triggerActiveBox = index; requestHiddenInputFocus() }
        }
        triggerRepeatBoxes.forEachIndexed { index, box ->
            box.setOnClickListener { triggerActiveBox = 4 + index; requestHiddenInputFocus() }
        }

        // Box click listeners for owner PIN
        pinBoxes.forEachIndexed { index, box ->
            box.setOnClickListener { pinActiveBox = index; requestHiddenInputFocus() }
        }
        pinRepeatBoxes.forEachIndexed { index, box ->
            box.setOnClickListener { pinActiveBox = 6 + index; requestHiddenInputFocus() }
        }

        // Hidden input text watcher
        hiddenInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (count == 1 && s?.length == 1) {
                    val digit = s.last().digitToInt()
                    val page = pages.displayedChild
                    when (page) {
                        TRIGGER_PAGE -> {
                            val target = if (triggerActiveBox < 4) triggerBoxes else triggerRepeatBoxes
                            val value = if (triggerActiveBox < 4) triggerEntered else triggerRepeatEntered
                            val newValue = value.take(triggerActiveBox % 4) + digit + value.drop((triggerActiveBox % 4) + 1)
                            if (triggerActiveBox < 4) triggerEntered = newValue else triggerRepeatEntered = newValue
                            target[triggerActiveBox % 4].text = digit.toString()
                            if (triggerActiveBox < 3) triggerActiveBox++ else if (triggerActiveBox < 7) triggerActiveBox++
                            requestHiddenInputFocus()
                        }
                        PIN_PAGE -> {
                            val target = if (pinActiveBox < 6) pinBoxes else pinRepeatBoxes
                            val value = if (pinActiveBox < 6) pinEntered else pinRepeatEntered
                            val newValue = value.take(pinActiveBox % 6) + digit + value.drop((pinActiveBox % 6) + 1)
                            if (pinActiveBox < 6) pinEntered = newValue else pinRepeatEntered = newValue
                            target[pinActiveBox % 6].text = digit.toString()
                            if (pinActiveBox < 5) pinActiveBox++ else if (pinActiveBox < 11) pinActiveBox++
                            requestHiddenInputFocus()
                        }
                    }
                    updateDigitDisplays()
                }
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        practiceStart.setOnClickListener {
            if (practiceCompleted) showPage(9) else startPracticeDrill()
        }
        practiceSkip.setOnClickListener { showPage(9) }

        addContacts.setOnClickListener {
            saveContactsAndFinish()
        }
        contact1Pick.setOnClickListener { pickContact(contactOneRequest) }
        contact2Pick.setOnClickListener { pickContact(contactTwoRequest) }
        listOf(R.id.contact1_manual, R.id.contact2_manual).forEachIndexed { index, id ->
            findViewById<Button>(id).setOnClickListener {
                manualContact[index] = true
                renderContact(index)
                (if (index == 0) contact1Name else contact2Name).requestFocus()
            }
        }


        if (savedInstanceState != null) {
            manualContact[0] = savedInstanceState.getBoolean("manual_primary")
            manualContact[1] = savedInstanceState.getBoolean("manual_backup")
            safetyStep = savedInstanceState.getInt("safety_step").coerceIn(guides.indices)
            tried = savedInstanceState.getInt("safety_tried")
            val restored = savedInstanceState.getInt("setup_page", 0)
            pages.displayedChild = restored.coerceIn(0, pages.childCount - 1)
            triggerEntered = savedInstanceState.getString("trigger_entered", "")
            triggerRepeatEntered = savedInstanceState.getString("trigger_repeat_entered", "")
            pinEntered = savedInstanceState.getString("pin_entered", "")
            pinRepeatEntered = savedInstanceState.getString("pin_repeat_entered", "")
            ownerNameValue = savedInstanceState.getString("owner_name_value", "")
            contact1NameValue = savedInstanceState.getString("contact1_name_value", "")
            contact1PhoneValue = savedInstanceState.getString("contact1_phone_value", "")
            contact2NameValue = savedInstanceState.getString("contact2_name_value", "")
            contact2PhoneValue = savedInstanceState.getString("contact2_phone_value", "")
            practiceStarted = savedInstanceState.getBoolean("practice_started", false)
            practiceCompleted = savedInstanceState.getBoolean("practice_completed", false)
        }
        updateControls()
        updatePracticeControls()
        updateDigitDisplays()
    }

    private fun showPage(index: Int) {
        if (index !in 0 until pages.childCount) return
        if (index != PIN_PAGE) findViewById<android.widget.CheckBox>(R.id.show_deactivation_code).isChecked = false
        if (index == TRIGGER_PAGE) {
            triggerActiveBox = 0
            requestHiddenInputFocus()
        } else if (index == PIN_PAGE) {
            pinActiveBox = 0
            requestHiddenInputFocus()
        }
        pages.displayedChild = index
        val inputMethodManager = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        inputMethodManager?.hideSoftInputFromWindow(window.decorView.windowToken, 0)
        updateControls()
        updateDigitDisplays()
        // Show keyboard on digit entry pages
        if (index == TRIGGER_PAGE || index == PIN_PAGE) {
            inputMethodManager?.showSoftInput(hiddenInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun requestHiddenInputFocus() {
        updateBoxRows()
        hiddenInput.text.clear()
        hiddenInput.requestFocus()
        hiddenInput.post {
            (getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager)
                ?.showSoftInput(hiddenInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun updateControls() {
        val page = pages.displayedChild
        back.visibility = if (page == 0 || page == pages.childCount - 1) View.INVISIBLE else View.VISIBLE
        skip.visibility = View.GONE
        next.text = when {
            page == 4 -> "Got it"
            page == 8 || page == pages.childCount - 1 -> ""
            page == TRIGGER_PAGE -> "Continue"
            page == PIN_PAGE -> "Continue"
            else -> "Continue"
        }
        next.visibility = if (page == 8 || page == pages.childCount - 1) View.INVISIBLE else View.VISIBLE
        indicator.text = (0 until pages.childCount).joinToString("  ") { if (it == page) "●" else "○" }
        if (page == 7) updateSafetyControls()
        if (page == 1 || page == 2) renderContact(page - 1)
        if (page == 8) updatePracticeControls()
    }

    private fun updateDigitDisplays() {
        val triggerDots = triggerEntered.map { "•" }.joinToString(" ")
        val pinDots = pinEntered.map { "•" }.joinToString(" ")
        triggerDigits.text = triggerDots
        pinDigits.text = pinDots
        val example = triggerEntered.ifEmpty { "1234" }
        findViewById<TextView>(R.id.trigger_missing_example)?.text = "MISSING $example"
        findViewById<TextView>(R.id.trigger_stolen_example)?.text = "STOLEN $example"
        updateBoxRows()
    }

    private fun updateBoxRows() {
        val mask = !findViewById<android.widget.CheckBox>(R.id.show_deactivation_code).isChecked
        fun render(boxes: List<TextView>, value: String, active: Int, hidden: Boolean = false) {
            boxes.forEachIndexed { index, box ->
                box.text = if (hidden && index < value.length) "•" else value.getOrNull(index)?.toString() ?: "_"
                box.setBackgroundResource(if (index == active) R.drawable.bg_code_box else R.drawable.bg_input)
            }
        }
        render(triggerBoxes, triggerEntered, triggerActiveBox)
        render(triggerRepeatBoxes, triggerRepeatEntered, triggerActiveBox - 4)
        render(pinBoxes, pinEntered, pinActiveBox, mask)
        render(pinRepeatBoxes, pinRepeatEntered, pinActiveBox - 6, mask)
    }

    private fun advance() {
        val page = pages.displayedChild

        when (page) {
            0 -> {
                ownerNameValue = ownerName.text.toString().trim()
                if (ownerNameValue.isEmpty()) {
                    ownerName.error = "Please enter your name"
                    return
                }
                showPage(1)
            }
            1 -> {
                contact1NameValue = contact1Name.text.toString().trim()
                contact1PhoneValue = contact1Phone.text.toString().trim()
                if (contact1NameValue.isEmpty() || contact1PhoneValue.isEmpty()) {
                    manualContact[0] = true
                    renderContact(0)
                    if (contact1NameValue.isEmpty()) contact1Name.error = "Required"
                    if (contact1PhoneValue.isEmpty()) contact1Phone.error = "Required"
                    return
                }
                showPage(2)
            }
            2 -> {
                contact2NameValue = contact2Name.text.toString().trim()
                contact2PhoneValue = contact2Phone.text.toString().trim()
                if (contact2NameValue.isEmpty() || contact2PhoneValue.isEmpty()) {
                    manualContact[1] = true
                    renderContact(1)
                    if (contact2NameValue.isEmpty()) contact2Name.error = "Required"
                    if (contact2PhoneValue.isEmpty()) contact2Phone.error = "Required"
                    return
                }
                showPage(TRIGGER_PAGE)
            }
            TRIGGER_PAGE, PIN_PAGE -> {
                val trigger = page == TRIGGER_PAGE
                val size = if (trigger) 4 else 6
                val first = if (trigger) triggerEntered else pinEntered
                val repeat = if (trigger) triggerRepeatEntered else pinRepeatEntered
                val message = when {
                    first.length < size -> "Enter all $size digits in the first row."
                    repeat.length < size -> "Enter the same $size digits in the second row."
                    repeat != first -> "The rows don’t match. Enter the second row again."
                    else -> ""
                }
                if (message.isNotEmpty()) {
                    val position = when {
                        first.length < size -> first.length
                        repeat.length < size -> size + repeat.length
                        else -> {
                            if (trigger) triggerRepeatEntered = "" else pinRepeatEntered = ""
                            size
                        }
                    }
                    if (trigger) triggerActiveBox = position else pinActiveBox = position
                    val error = findViewById<TextView>(if (trigger) R.id.trigger_error else R.id.pin_error)
                    error.text = message
                    error.visibility = View.VISIBLE
                    updateBoxRows()
                    requestHiddenInputFocus()
                    return
                }
                findViewById<TextView>(if (trigger) R.id.trigger_error else R.id.pin_error).visibility = View.GONE
                showPage(page + 1)
            }
            4 -> showPage(PIN_PAGE)
            6 -> {
                safetyStep = guides.indices.firstOrNull { !safeguardReady(it) } ?: guides.lastIndex
                showPage(7)
            }
            7 -> {
                if (safeguardReady(safetyStep)) {
                    val missing = guides.indices.firstOrNull { !safeguardReady(it) }
                    if (missing == null) showPage(8) else {
                        safetyStep = missing
                        updateSafetyControls()
                    }
                } else {
                    doOpenSafeguard(safetyStep)
                    tried = tried or (1 shl safetyStep)
                    updateSafetyControls()
                }
            }
            8 -> showPage(9)
            9 -> showPage(10)
            pages.childCount - 1 -> finishOnboarding()
            else -> showPage(page + 1)
        }
    }

    private fun saveContactsAndFinish() {
        val repo = ProtectionRepository(this)
        repo.apply {
            saveRecoveryContacts(RecoveryContacts(
                ownerName = ownerNameValue,
                ownerPhone = "", // optional
                contactOneName = contact1NameValue,
                contactOnePhone = contact1PhoneValue,
                contactTwoName = contact2NameValue,
                contactTwoPhone = contact2PhoneValue,
            ))
            saveConfiguration(triggerEntered.toCharArray(), pinEntered.toCharArray())
        }
        if (!repo.hasChosenAnonymousStatistics) {
            showDiagnosticsConsent(repo)
        } else {
            finishOnboarding(repo, repo.anonymousStatisticsEnabled)
        }
    }

    private fun showDiagnosticsConsent(repo: ProtectionRepository) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 0, 8, 0)
        }
        content.addView(TextView(this).apply {
            text = "Stolen Guard can send anonymous crash reports and device setup information to help improve reliability. This never includes your messages, codes, contacts, exact location, or files."
            setTextColor(getColor(R.color.paper_muted))
            textSize = 15f
            setPadding(0, 8, 0, 12)
        })
        val reports = Switch(this).apply {
            text = "Send anonymous help reports"
            isChecked = true
            setTextColor(getColor(R.color.paper))
            textSize = 15f
        }
        content.addView(reports)
        content.addView(Button(this).apply {
            text = "Read the privacy policy"
            isAllCaps = false
            setTextColor(getColor(R.color.gold))
            setBackgroundResource(R.drawable.bg_row_item)
            setOnClickListener { startActivity(Intent(this@OnboardingActivity, PrivacyPolicyActivity::class.java)) }
        })
        AlertDialog.Builder(this)
            .setTitle("Help improve Stolen Guard")
            .setView(content)
            .setNegativeButton("Not now") { _, _ -> finishOnboarding(repo, false) }
            .setPositiveButton("Save choice") { _, _ -> finishOnboarding(repo, reports.isChecked) }
            .show()
    }

    private fun finishOnboarding(repo: ProtectionRepository, diagnosticsEnabled: Boolean) {
        repo.saveAnonymousStatistics(diagnosticsEnabled)
        repo.completeOnboarding()
        FirebaseRuntime.setDiagnosticsConsent(this, diagnosticsEnabled)
        startActivity(Intent(this, MainActivity::class.java))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    private fun finishOnboarding() {
        saveContactsAndFinish()
    }

    private fun startPracticeDrill() {
        val repo = ProtectionRepository(this)
        repo.saveConfiguration(triggerEntered.toCharArray(), pinEntered.toCharArray(), armed = false)
        practiceStarted = true
        repo.setRecoveryActive(true, RecoveryMode.MISSING, drill = true)
        val intent = android.content.Intent(this, app.stolenguard.recovery.RecoveryService::class.java)
        intent.putExtra("DRILL", true)
        intent.putExtra("MODE", "MISSING")
        startForegroundService(intent)
        updatePracticeControls()
        Toast.makeText(this, "Practice test started — type your 6-digit deactivation code to stop", Toast.LENGTH_LONG).show()
    }

    private fun updatePracticeControls() {
        practiceStart.text = when {
            practiceCompleted -> "Continue"
            practiceStarted -> "Practice running…"
            else -> "Start practice test"
        }
        practiceSkip.visibility = if (practiceStarted) View.GONE else View.VISIBLE
        practiceStart.isEnabled = !practiceStarted || practiceCompleted
        practiceStart.alpha = if (practiceStarted && !practiceCompleted) 0.6f else 1f
    }

    private fun updateSafetyControls() {
        if (pages.displayedChild != 7) return
        val step = guides[safetyStep]
        val ready = safeguardReady(safetyStep)
        val attempted = (tried and (1 shl safetyStep)) != 0
        findViewById<TextView>(R.id.safety_title).text = step.title
        safetyProgress.text = "Step ${safetyStep + 1} of ${guides.size}"
        safetyWarning.text = when {
            ready -> "✓ Ready. This access is enabled."
            attempted -> "Access is still off. " + step.reason
            else -> step.reason
        }
        findViewById<TextView>(R.id.safety_directions).text = when {
            ready -> "Tap Continue for the next step."
            safetyStep == 0 -> (if (attempted) "Open Permissions and allow " else "Allow ") + missingAlerts().values.joinToString(", ") + "."
            else -> step.instruction
        }
        next.text = when {
            ready -> "Continue"
            attempted -> "Open settings again"
            else -> step.button
        }
    }

    private fun missingAlerts(): Map<String, String> {
        val permissions = mutableMapOf(Manifest.permission.RECEIVE_SMS to "SMS for emergency texts", Manifest.permission.CAMERA to "Camera for the torch")
        if (Build.VERSION.SDK_INT >= 33) permissions[Manifest.permission.POST_NOTIFICATIONS] = "Notifications for alerts"
        return permissions.filterKeys { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    }

    private fun doOpenSafeguard(kind: Int) {
        val packageUri = Uri.parse("package:$packageName")
        when (kind) {
            0 -> {
                if ((tried and 1) == 0) {
                    requestPermissions(missingAlerts().keys.toTypedArray(), 100)
                } else {
                    openSafely(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri), "sms_permissions")
                }
            }
            1 -> openSafely(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(this, StolenGuardAdminReceiver::class.java)), "device_admin")
            2 -> openSafely(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "dnd_access")
            3 -> if (Build.VERSION.SDK_INT >= 34) openSafely(Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri), "full_screen_access")
            else -> openSafely(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri), "battery_exemption")
        }
        Toast.makeText(this, "Come back here after you allow it — you'll see the tick appear.", Toast.LENGTH_LONG).show()
    }

    private fun safeguardReady(kind: Int): Boolean = when (kind) {
        0 -> missingAlerts().isEmpty()
        1 -> getSystemService(DevicePolicyManager::class.java).isAdminActive(ComponentName(this, StolenGuardAdminReceiver::class.java))
        2 -> getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
        3 -> Build.VERSION.SDK_INT < 34 || getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        else -> getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
    }

    private fun openSafely(intent: Intent, tag: String) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Could not open settings: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAppDialog(
        title: String,
        message: String,
        positiveText: String,
        onPositive: (() -> Unit)? = null,
        negativeText: String? = null,
        onNegative: (() -> Unit)? = null,
    ) {
        val dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(positiveText) { _, _ -> onPositive?.invoke() }
            .setNegativeButton(negativeText) { _, _ -> onNegative?.invoke() }
            .create()
        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_modal)
        dialog.show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100) {
            updateSafetyControls()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::pages.isInitialized) return
        updateSafetyControls()
        if (practiceStarted && !practiceCompleted && !ProtectionRepository(this).isRecoveryActive) {
            practiceCompleted = true
        }
        updatePracticeControls()
    }

    private fun renderContact(index: Int) {
        val primary = index == 0
        val name = (if (primary) contact1Name else contact2Name).text.toString()
        val phone = (if (primary) contact1Phone else contact2Phone).text.toString()
        val picked = !manualContact[index] && phone.isNotBlank()
        (if (primary) contact1Pick else contact2Pick).text = if (picked) "Change contact" else "Choose from contacts"
        findViewById<View>(if (primary) R.id.contact1_fields else R.id.contact2_fields).visibility =
            if (manualContact[index]) View.VISIBLE else View.GONE
        findViewById<View>(if (primary) R.id.contact1_manual else R.id.contact2_manual).visibility =
            if (manualContact[index]) View.GONE else View.VISIBLE
        findViewById<TextView>(if (primary) R.id.contact1_summary else R.id.contact2_summary).apply {
            text = "$name\n$phone"
            visibility = if (picked) View.VISIBLE else View.GONE
        }
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        updateControls()
    }

    private fun pickContact(requestCode: Int) {
        runCatching {
            startActivityForResult(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI), requestCode)
        }.onFailure {
            Toast.makeText(this, "Contacts are not available on this phone", Toast.LENGTH_SHORT).show()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        contentResolver.query(data.data!!, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return
            val name = cursor.getString(0).orEmpty()
            val phone = cursor.getString(1).orEmpty()
            if (requestCode == contactOneRequest) {
                contact1Name.setText(name)
                contact1Phone.setText(phone)
                contact1NameValue = name
                contact1PhoneValue = phone
            } else if (requestCode == contactTwoRequest) {
                contact2Name.setText(name)
                contact2Phone.setText(phone)
                contact2NameValue = name
                contact2PhoneValue = phone
            }
            val index = if (requestCode == contactOneRequest) 0 else 1
            manualContact[index] = name.isBlank() || phone.isBlank()
            renderContact(index)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("manual_primary", manualContact[0])
        outState.putBoolean("manual_backup", manualContact[1])
        outState.putInt("safety_step", safetyStep)
        outState.putInt("safety_tried", tried)
        outState.putInt("setup_page", pages.displayedChild)
        outState.putString("trigger_entered", triggerEntered)
        outState.putString("trigger_repeat_entered", triggerRepeatEntered)
        outState.putString("pin_entered", pinEntered)
        outState.putString("pin_repeat_entered", pinRepeatEntered)
        outState.putString("owner_name_value", ownerNameValue)
        outState.putString("contact1_name_value", contact1NameValue)
        outState.putString("contact1_phone_value", contact1PhoneValue)
        outState.putString("contact2_name_value", contact2NameValue)
        outState.putString("contact2_phone_value", contact2PhoneValue)
        outState.putBoolean("practice_started", practiceStarted)
        outState.putBoolean("practice_completed", practiceCompleted)
        super.onSaveInstanceState(outState)
    }

    companion object {
        private const val REHEARSAL_STATE = "onboarding_rehearsal_state"
    }
}
