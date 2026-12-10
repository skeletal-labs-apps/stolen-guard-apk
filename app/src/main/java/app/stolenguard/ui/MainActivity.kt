package app.stolenguard.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.app.UiModeManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.CountDownTimer
import android.provider.Settings
import android.provider.ContactsContract
import android.media.RingtoneManager
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.Switch
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageButton
import app.stolenguard.BuildConfig
import app.stolenguard.R
import app.stolenguard.admin.StolenGuardAdminReceiver
import app.stolenguard.admin.FortifiedRecovery
import app.stolenguard.admin.FortifiedLockShieldService
import app.stolenguard.admin.ManufacturerPowerProtection
import app.stolenguard.admin.XiaomiRecoveryCapability
import app.stolenguard.data.ProtectionRepository
import app.stolenguard.data.RecoveryContacts
import app.stolenguard.data.RecoveryMode
import app.stolenguard.data.StolenSoundStyle
import app.stolenguard.data.ContactDisclosure
import app.stolenguard.data.Guardian
import app.stolenguard.data.EventClass
import app.stolenguard.data.ManufacturerPowerStatus
import app.stolenguard.data.RecoveryEvent
import app.stolenguard.data.RecoveryEventStore
import app.stolenguard.recovery.RecoveryService
import app.stolenguard.firebase.FirebaseRuntime
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.installations.FirebaseInstallations
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import app.stolenguard.setup.SetupTaskAction
import app.stolenguard.setup.SetupTaskEvaluator
import app.stolenguard.setup.SetupTaskPriority

class MainActivity : Activity() {
    private lateinit var repository: ProtectionRepository
    private lateinit var heroTitle: TextView
    private lateinit var statusPill: TextView
    private lateinit var readinessSummary: TextView
    private lateinit var readinessList: TextView
    private lateinit var armedSwitch: Switch
    private lateinit var setupForm: LinearLayout
    private lateinit var changeCodesButton: Button
    private lateinit var triggerCodeInput: EditText
    private lateinit var stopPinInput: EditText
    private lateinit var contactInputs: List<EditText>
    private lateinit var pages: List<View>
    private lateinit var navItems: List<TextView>
    private var refreshing = false
    private var editingCodes = false
    private var openProtectionStep = -1
    private lateinit var protectionBack: Button
    private lateinit var settingsPage: View
    private var settingsRingtoneName: TextView? = null
    private var activityFilter: EventClass? = null
    private var refreshingStatisticsSwitch = false
    private var safeguardsExpanded = false
    private var promptedForSetup = false
    private var recoveryContactsFlowOpen = false
    private var wizardContactNameInput: EditText? = null
    private var wizardContactPhoneInput: EditText? = null
    private var currentPage = PAGE_HOME

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = ProtectionRepository(this)
        setContentView(R.layout.activity_shell)
        constrainContentOnLargeScreens()
        bindViews()
        bindActions()
        requestRequiredPermissions()
        refreshScreen()
    }

    private fun constrainContentOnLargeScreens() {
        val column = findViewById<View>(R.id.content_column)
        val maxWidth = (720 * resources.displayMetrics.density).toInt()
        if (resources.displayMetrics.widthPixels > maxWidth) {
            column.layoutParams = (column.layoutParams as FrameLayout.LayoutParams).apply {
                width = maxWidth
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::heroTitle.isInitialized) {
            refreshScreen()
            refreshActivity()
            if (!promptedForSetup) {
                promptedForSetup = true
                window.decorView.post {
                    if (!showPostOnboardingContactsIfNeeded()) promptIncompleteSetup()
                }
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshScreen()
    }

    private fun bindViews() {
        heroTitle = findViewById(R.id.hero_title)
        statusPill = findViewById(R.id.status_pill)
        readinessSummary = findViewById(R.id.readiness_summary)
        readinessList = findViewById(R.id.readiness_list)
        armedSwitch = findViewById(R.id.armed_switch)
        setupForm = findViewById(R.id.setup_form)
        changeCodesButton = findViewById(R.id.change_codes_button)
        triggerCodeInput = findViewById(R.id.trigger_code_input)
        stopPinInput = findViewById(R.id.stop_pin_input)
        contactInputs = listOf(
            findViewById(R.id.owner_name_input),
            findViewById(R.id.contact_one_name_input), findViewById(R.id.contact_one_phone_input),
            findViewById(R.id.contact_two_name_input), findViewById(R.id.contact_two_phone_input),
        )
        repository.recoveryContacts.let { contacts ->
            listOf(contacts.ownerName, contacts.contactOneName, contacts.contactOnePhone, contacts.contactTwoName, contacts.contactTwoPhone)
                .forEachIndexed { index, value -> contactInputs[index].setText(value) }
        }
        pages = listOf(findViewById(R.id.home_page), findViewById(R.id.protection_page), findViewById(R.id.activity_page), findViewById(R.id.more_page))
        navItems = listOf(findViewById(R.id.nav_home), findViewById(R.id.nav_protection), findViewById(R.id.nav_activity), findViewById(R.id.nav_more))
        navItems.first().compoundDrawableTintList = ColorStateList.valueOf(getColor(R.color.gold))
        putGuardLevelFirst()
    }

    private fun putGuardLevelFirst() {
        val column = findViewById<LinearLayout>(R.id.content_column)
        val guard = findViewById<View>(R.id.guard_level_card)
        val commands = findViewById<View>(R.id.recovery_commands_card)
        if (column.indexOfChild(commands) < column.indexOfChild(guard)) {
            column.removeView(guard)
            column.addView(guard, column.indexOfChild(commands))
        }
    }

    private fun bindActions() {
        listOf(
            R.id.save_setup_button, R.id.save_helpers_button,
            R.id.open_protection_button, R.id.home_guardians_button, R.id.test_alarm_button,
            R.id.device_admin_button, R.id.dnd_button, R.id.full_screen_button, R.id.battery_button,
            R.id.fortified_mode_button,
            R.id.guard_health_button, R.id.more_guardians_button, R.id.update_centre_button,
            R.id.share_app_button, R.id.about_app_button, R.id.support_button,
            R.id.privacy_policy_button,
            R.id.more_apps_button, R.id.honest_limits_button, R.id.close_app_button,
        ).forEach { id -> findViewById<View>(id)?.enableTactilePress() }

        findViewById<Button>(R.id.save_setup_button).setOnClickListener { saveSetup() }
        findViewById<Button>(R.id.save_helpers_button).setOnClickListener { saveHelpers() }
        changeCodesButton.setOnClickListener { revealSetupForm() }
        navItems.forEachIndexed { index, item -> item.setOnClickListener { showPage(index) } }
        findViewById<Button>(R.id.open_protection_button).setOnClickListener {
            showPage(PAGE_PROTECTION)
            selectProtectionStep(2)
        }
        findViewById<Button>(R.id.home_guardians_button).setOnClickListener {
            showPage(PAGE_PROTECTION)
            selectProtectionStep(1)
        }
        findViewById<TextView>(R.id.safeguard_list_toggle).setOnClickListener { toggleSafeguardList() }
        armedSwitch.setOnCheckedChangeListener { _, checked ->
            if (!refreshing && repository.isConfigured && repository.isArmed != checked) {
                repository.setArmed(checked)
                refreshScreen()
            }
        }
        findViewById<Button>(R.id.device_admin_button).setOnClickListener { requestDeviceAdmin() }
        findViewById<Button>(R.id.permissions_button).setOnClickListener {
            val missing = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) missing += Manifest.permission.POST_NOTIFICATIONS
            if (missing.any { !granted(it) }) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            } else toast("SMS, torch and notifications are ready")
        }
        findViewById<Button>(R.id.dnd_button).setOnClickListener { requestDoNotDisturbAccess() }
        findViewById<Button>(R.id.full_screen_button).apply {
            visibility = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) View.VISIBLE else View.GONE
            setOnClickListener { requestFullScreenAccess() }
        }
        findViewById<Button>(R.id.battery_button).setOnClickListener { requestBatteryExemption() }
        findViewById<Button>(R.id.fortified_mode_button).setOnClickListener { showFortifiedSetup() }
        findViewById<Button>(R.id.test_alarm_button).setOnClickListener { showPracticeChooser() }
        findViewById<Button>(R.id.test_missing_button).setOnClickListener { startRecoveryDrill(RecoveryMode.MISSING) }
        findViewById<Button>(R.id.choose_ringtone_button).setOnClickListener { chooseMissingRingtone() }
        findViewById<Button>(R.id.pick_contact_one_button).setOnClickListener { pickContact(REQUEST_CONTACT_ONE) }
        findViewById<Button>(R.id.pick_contact_two_button).setOnClickListener { pickContact(REQUEST_CONTACT_TWO) }
        refreshRingtoneName()
        bindResponseChoices()
        buildSettingsPage()
        findViewById<Button>(R.id.about_app_button).setOnClickListener { showAboutPage() }
        findViewById<Button>(R.id.about_back_button).setOnClickListener { showPage(PAGE_MORE) }
        findViewById<Button>(R.id.update_centre_button).setOnClickListener { showUpdateCentre() }
        findViewById<Button>(R.id.share_app_button).setOnClickListener { shareApp() }
        bindAnonymousStatistics()
        bindLightMode()
        findViewById<Button>(R.id.support_button).setOnClickListener { showSupportForm() }
        findViewById<Button>(R.id.privacy_policy_button).setOnClickListener {
            startActivity(Intent(this, PrivacyPolicyActivity::class.java))
        }
        findViewById<Button>(R.id.more_apps_button).setOnClickListener { openMoreApps() }
        findViewById<Button>(R.id.add_guardian_button).setOnClickListener { showGuardianEditor() }
        findViewById<Button>(R.id.guard_health_button).setOnClickListener {
            showPage(PAGE_PROTECTION)
            selectProtectionStep(2)
        }
        findViewById<Button>(R.id.more_guardians_button).setOnClickListener {
            showPage(PAGE_PROTECTION)
            selectProtectionStep(1)
        }
        findViewById<Button>(R.id.honest_limits_button).setOnClickListener { showAndroidLimits() }
        findViewById<Button>(R.id.close_app_button).setOnClickListener { confirmClose() }
        findViewById<TextView>(R.id.device_name_text).text = "${Build.MANUFACTURER.replaceFirstChar(Char::titlecase)} ${Build.MODEL}"
        findViewById<TextView>(R.id.device_details_text).text = "Android ${Build.VERSION.RELEASE}  ·  API ${Build.VERSION.SDK_INT}"
        val versionName = packageManager.getPackageInfo(packageName, 0).versionName
        findViewById<TextView>(R.id.version_text).text = "Version $versionName" + if (BuildConfig.INTERNAL_TEST_BUILD) "  ·  Internal Test Only" else ""
        findViewById<TextView>(R.id.release_channel_text).text = "Android 8.0+" + if (BuildConfig.INTERNAL_TEST_BUILD) "  ·  Internal Test Only" else "  ·  Direct release"
        bindProtectionAccordion()
        bindActivityFilters()
        renderGuardians()
        val oldRingtone = findViewById<View>(R.id.ringtone_name)
        (oldRingtone.parent as? LinearLayout)?.let { parent ->
            val index = parent.indexOfChild(oldRingtone)
            for (position in index - 1..index + 4) parent.getChildAt(position)?.visibility = View.GONE
        }
    }

    private fun showAndroidLimits() {
        AlertDialog.Builder(this)
            .setTitle("What Android allows")
            .setMessage("Stolen Guard can react to an authorised SMS while the phone is powered on and Android permits background work. Android does not allow ordinary apps to switch mobile data on, prevent power-off, or guarantee recovery after a factory reset. Wi-Fi control also varies by Android version and manufacturer.")
            .setPositiveButton("Understood", null)
            .show().also(::styleDialog)
    }

    private fun showFortifiedSetup() {
        val enabled = FortifiedRecovery.isAvailable(this)
        if (!enabled) {
            val capability = ManufacturerPowerProtection.detect(this)
            val xiaomi = XiaomiRecoveryCapability.detect(this)
            if (xiaomi != null) {
                AlertDialog.Builder(this)
                    .setTitle("Xiaomi offline recovery")
                    .setMessage("Xiaomi does not provide standard password-before-power-off control on this device. Review Xiaomi Find Device, Google Offline Device Lock, and Find Hub offline finding instead. Stolen Guard records your review but cannot read these protected switches.")
                    .setPositiveButton("Open Xiaomi settings") { _, _ -> startActivity(xiaomi.xiaomiSettingsIntent) }
                    .setNeutralButton("Open theft protection") { _, _ -> startActivity(xiaomi.androidSecurityIntent) }
                    .setNegativeButton("Close", null)
                    .show().also(::styleDialog)
                return
            }
            val builder = AlertDialog.Builder(this)
                .setTitle(if (capability != null) "${capability.manufacturer} power-off protection" else "Fortified setup required")
                .setMessage(
                    if (capability != null) "${capability.directions}\n\nStolen Guard cannot read this protected value. After testing, return here and record the result."
                    else "This installation has standard Device Admin access, not Android Device Owner authority. Fortified Lock Shield requires provisioning Stolen Guard as Device Owner on a freshly reset device, or by ADB during controlled setup before accounts are added.",
                )
            if (capability != null) {
                builder.setPositiveButton("Open settings") { _, _ -> startActivity(capability.settingsIntent) }
                    .setNeutralButton("I verified it") { _, _ ->
                        repository.saveManufacturerPowerStatus(ManufacturerPowerStatus.VERIFIED_BY_OWNER)
                        refreshScreen()
                    }
                    .setNegativeButton("Not on this phone") { _, _ ->
                        repository.saveManufacturerPowerStatus(ManufacturerPowerStatus.UNAVAILABLE_ON_DEVICE)
                        refreshScreen()
                    }
            } else {
                builder.setPositiveButton("Understood", null)
            }
            builder.show().also(::styleDialog)
            return
        }
        val active = repository.fortifiedLockShieldEnabled
        AlertDialog.Builder(this)
            .setTitle(if (active) "Fortified Lock Shield is active" else "Enable Fortified Lock Shield?")
            .setMessage("When enabled, Stolen Guard monitors device locking and restricts the normal power menu before any recovery SMS arrives. Android authentication releases the shield. This is experimental and a manufacturer's hardwired forced restart cannot be disabled.")
            .setPositiveButton(if (active) "Keep enabled" else "Enable shield") { _, _ ->
                if (!active) {
                    repository.saveFortifiedLockShield(true)
                    startForegroundService(Intent(this, FortifiedLockShieldService::class.java))
                    refreshScreen()
                }
            }
            .setNegativeButton(if (active) "Disable shield" else "Not now") { _, _ ->
                if (active) {
                    repository.saveFortifiedLockShield(false)
                    stopService(Intent(this, FortifiedLockShieldService::class.java))
                    refreshScreen()
                }
            }
            .show().also(::styleDialog)
    }

    private fun promptIncompleteSetup() {
        if (isFinishing || repository.isRecoveryActive) return
        val task = SetupTaskEvaluator.next(this, repository) ?: return
        if (task.priority == SetupTaskPriority.IMPORTANT && System.currentTimeMillis() < repository.setupReminderAfter) return
        val builder = AlertDialog.Builder(this)
            .setTitle(task.title)
            .setMessage(task.message)
            .setPositiveButton("Do now") { _, _ ->
                repository.clearSetupReminder()
                promptedForSetup = false
                when (task.action) {
                    SetupTaskAction.RECOVERY_CODES -> { showPage(PAGE_PROTECTION); selectProtectionStep(0) }
                    SetupTaskAction.PERMISSIONS -> { showPage(PAGE_PROTECTION); selectProtectionStep(2) }
                    SetupTaskAction.SCREEN_LOCK -> requestDeviceAdmin()
                    SetupTaskAction.DND -> requestDoNotDisturbAccess()
                    SetupTaskAction.FULL_SCREEN -> requestFullScreenAccess()
                    SetupTaskAction.BATTERY -> requestBatteryExemption()
                    SetupTaskAction.DEVICE_GUIDANCE -> startActivity(Intent(this, OnboardingActivity::class.java))
                }
            }
        if (task.priority == SetupTaskPriority.IMPORTANT) {
            builder.setNegativeButton("Later") { _, _ -> repository.snoozeSetupReminder() }
        }
        builder.setCancelable(task.priority == SetupTaskPriority.IMPORTANT)
        builder.show().also(::styleDialog)
    }

    private fun showPostOnboardingContactsIfNeeded(): Boolean {
        if (isFinishing || repository.isRecoveryActive || recoveryContactsFlowOpen) return recoveryContactsFlowOpen
        val saved = repository.recoveryContacts
        if (listOf(saved.ownerName, saved.contactOneName, saved.contactOnePhone, saved.contactTwoName, saved.contactTwoPhone).none(String::isBlank)) return false
        recoveryContactsFlowOpen = true
        AlertDialog.Builder(this)
            .setTitle("Help your phone get home")
            .setMessage("Setup is nearly complete. During Missing or Stolen mode, your phone can show two trusted contacts a finder can call. Your missing phone's own number will not be shown.")
            .setPositiveButton("Add contacts") { _, _ -> showOwnerNameStep(saved) }
            .setCancelable(false)
            .show().also(::styleDialog)
        return true
    }

    private fun showOwnerNameStep(saved: RecoveryContacts) {
        val owner = recoveryContactField("Your name", saved.ownerName, false)
        val dialog = AlertDialog.Builder(this)
            .setTitle("1 of 3 · Who owns this phone?")
            .setMessage("This name appears on the recovery screen so a finder knows who they are helping.")
            .setView(owner)
            .setPositiveButton("Next", null)
            .setCancelable(false)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = owner.text.toString().trim()
                if (value.isBlank()) owner.error = "Enter the owner's name"
                else { dialog.dismiss(); showTrustedContactStep(1, value, saved, null, null) }
            }
        }
        dialog.show(); styleDialog(dialog)
    }

    private fun showTrustedContactStep(
        number: Int,
        ownerName: String,
        saved: RecoveryContacts,
        firstName: String?,
        firstPhone: String?,
    ) {
        val existingName = if (number == 1) firstName ?: saved.contactOneName else saved.contactTwoName
        val existingPhone = if (number == 1) firstPhone ?: saved.contactOnePhone else saved.contactTwoPhone
        val name = recoveryContactField("Trusted contact $number name", existingName, false)
        val phone = recoveryContactField("Trusted contact $number phone number", existingPhone, true)
        wizardContactNameInput = name
        wizardContactPhoneInput = phone
        val nameRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(name, LinearLayout.LayoutParams(0, (56 * resources.displayMetrics.density).toInt(), 1f).apply {
                marginEnd = (10 * resources.displayMetrics.density).toInt()
            })
            addView(ImageButton(this@MainActivity).apply {
                setImageResource(R.drawable.ic_contact_picker)
                contentDescription = "Choose trusted contact $number from phone contacts"
                setBackgroundResource(R.drawable.bg_secondary_button)
                imageTintList = ColorStateList.valueOf(getColor(R.color.gold))
                setPadding((15 * resources.displayMetrics.density).toInt(), (15 * resources.displayMetrics.density).toInt(), (15 * resources.displayMetrics.density).toInt(), (15 * resources.displayMetrics.density).toInt())
                setOnClickListener { pickContact(if (number == 1) REQUEST_WIZARD_CONTACT_ONE else REQUEST_WIZARD_CONTACT_TWO) }
            }, LinearLayout.LayoutParams((56 * resources.displayMetrics.density).toInt(), (56 * resources.displayMetrics.density).toInt()))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (24 * resources.displayMetrics.density).toInt()
            setPadding(pad, 0, pad, 0)
            addView(nameRow)
            addView(phone)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("${number + 1} of 3 · Trusted contact $number")
            .setMessage(if (number == 1) "Choose someone a finder can call from another phone." else "Add a second person in case the first one cannot answer.")
            .setView(content)
            .setNegativeButton("Back", null)
            .setPositiveButton(if (number == 1) "Next" else "Save contacts", null)
            .setCancelable(false)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                dialog.dismiss()
                if (number == 1) showOwnerNameStep(saved.copy(ownerName = ownerName))
                else showTrustedContactStep(1, ownerName, saved, firstName, firstPhone)
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val enteredName = name.text.toString().trim()
                val enteredPhone = phone.text.toString().trim()
                when {
                    enteredName.isBlank() -> name.error = "Enter this person's name"
                    !enteredPhone.matches(Regex("[+0-9() -]{5,24}")) -> phone.error = "Check the phone number"
                    number == 1 -> {
                        dialog.dismiss()
                        showTrustedContactStep(2, ownerName, saved, enteredName, enteredPhone)
                    }
                    else -> {
                        repository.saveRecoveryContacts(RecoveryContacts(ownerName, "", firstName.orEmpty(), firstPhone.orEmpty(), enteredName, enteredPhone))
                        listOf(ownerName, firstName.orEmpty(), firstPhone.orEmpty(), enteredName, enteredPhone)
                            .forEachIndexed { index, value -> contactInputs[index].setText(value) }
                        recoveryContactsFlowOpen = false
                        dialog.dismiss()
                        toast("Recovery contacts saved")
                        refreshScreen()
                    }
                }
            }
        }
        dialog.show(); styleDialog(dialog)
    }

    private fun recoveryContactField(hintText: String, value: String, phone: Boolean) = EditText(this).apply {
        hint = hintText
        setText(value)
        inputType = if (phone) android.text.InputType.TYPE_CLASS_PHONE else android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PERSON_NAME
        setBackgroundResource(R.drawable.bg_input)
        setTextColor(getColor(R.color.paper))
        setHintTextColor(getColor(R.color.paper_muted))
        gravity = Gravity.CENTER_VERTICAL
        isSingleLine = true
        val horizontal = (16 * resources.displayMetrics.density).toInt()
        setPadding(horizontal, 0, horizontal, 0)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (56 * resources.displayMetrics.density).toInt()).apply {
            bottomMargin = (10 * resources.displayMetrics.density).toInt()
        }
    }

    private fun showPracticeChooser() {
        AlertDialog.Builder(this)
            .setTitle("Choose a practice run")
            .setItems(arrayOf("MISSING · calm nearby search", "STOLEN · full response")) { _, which ->
                startRecoveryDrill(if (which == 0) RecoveryMode.MISSING else RecoveryMode.STOLEN)
            }
            .setNegativeButton("Cancel", null)
            .show().also(::styleDialog)
    }

    private fun toggleSafeguardList() {
        safeguardsExpanded = !safeguardsExpanded
        val toggle = findViewById<TextView>(R.id.safeguard_list_toggle)
        toggle.text = if (safeguardsExpanded) "Hide safeguards  ↑" else "See all safeguards  ↓"
        if (safeguardsExpanded) {
            readinessList.alpha = 0f
            readinessList.translationY = -8f * resources.displayMetrics.density
            readinessList.visibility = View.VISIBLE
            readinessList.animate().alpha(1f).translationY(0f).setDuration(motionDuration(280L))
                .setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f)).start()
        } else {
            readinessList.animate().alpha(0f).translationY(-8f * resources.displayMetrics.density)
                .setDuration(motionDuration(220L)).setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f))
                .withEndAction { readinessList.visibility = View.GONE }.start()
        }
    }

    private fun renderGuardians() {
        val container = findViewById<LinearLayout>(R.id.guardians_container)
        container.removeAllViews()
        repository.guardians.forEachIndexed { index, guardian ->
            container.addView(Button(this).apply {
                setBackgroundResource(R.drawable.bg_secondary_button)
                isAllCaps = false
                text = "${guardian.name} · ${guardian.relationship}\n${guardian.phone} · ${if (guardian.enabled) "Enabled" else "Paused"}"
                setTextColor(getColor(if (guardian.enabled) R.color.paper else R.color.paper_muted))
                setOnClickListener { showGuardianActions(index, guardian) }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (62 * resources.displayMetrics.density).toInt()).apply {
                    bottomMargin = (8 * resources.displayMetrics.density).toInt()
                }
            })
        }
        findViewById<Button>(R.id.add_guardian_button).isEnabled = repository.guardians.size < 5
    }

    private fun showGuardianActions(index: Int, guardian: Guardian) {
        AlertDialog.Builder(this)
            .setTitle(guardian.name)
            .setItems(arrayOf("Edit", if (guardian.enabled) "Pause" else "Enable", "Remove")) { _, which ->
                when (which) {
                    0 -> showGuardianEditor(index, guardian)
                    1 -> updateGuardian(index, guardian.copy(enabled = !guardian.enabled))
                    2 -> repository.saveGuardians(repository.guardians.toMutableList().also { it.removeAt(index) }).also { renderGuardians() }
                }
            }
            .setNegativeButton("Cancel", null)
            .show().also(::styleDialog)
    }

    private fun showGuardianEditor(index: Int? = null, existing: Guardian? = null) {
        if (index == null && repository.guardians.size >= 5) return toast("You can keep up to five Guardians")
        val name = guardianField("Name", existing?.name)
        val phone = guardianField("Phone number", existing?.phone, android.text.InputType.TYPE_CLASS_PHONE)
        val relationship = guardianField("Relationship", existing?.relationship)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (20 * resources.displayMetrics.density).toInt()
            setPadding(padding, 0, padding, 0)
            addView(name); addView(phone); addView(relationship)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Add Guardian" else "Edit Guardian")
            .setView(form)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val candidate = Guardian(name.text.toString().trim(), phone.text.toString().trim(), relationship.text.toString().trim().ifEmpty { "Guardian" }, existing?.enabled ?: true)
                when {
                    candidate.name.isBlank() -> name.error = "Add a name"
                    !candidate.phone.matches(Regex("[+0-9() -]{5,24}")) -> phone.error = "Check the number"
                    repository.guardians.withIndex().any { (i, g) -> i != index && ProtectionRepository.normalizeSender(g.phone) == ProtectionRepository.normalizeSender(candidate.phone) } -> phone.error = "This number is already saved"
                    else -> {
                        if (index == null) repository.saveGuardians(repository.guardians + candidate) else updateGuardian(index, candidate)
                        renderGuardians()
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
        styleDialog(dialog)
    }

    private fun guardianField(hint: String, value: String?, inputType: Int = android.text.InputType.TYPE_CLASS_TEXT) = EditText(this).apply {
        this.hint = hint
        this.inputType = inputType
        setText(value.orEmpty())
        setBackgroundResource(R.drawable.bg_input)
        setTextColor(getColor(R.color.paper))
        setHintTextColor(getColor(R.color.paper_muted))
        val horizontal = (16 * resources.displayMetrics.density).toInt()
        setPadding(horizontal, 0, horizontal, 0)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (56 * resources.displayMetrics.density).toInt()).apply {
            bottomMargin = (8 * resources.displayMetrics.density).toInt()
        }
    }

    private fun updateGuardian(index: Int, guardian: Guardian) {
        repository.saveGuardians(repository.guardians.toMutableList().also { it[index] = guardian })
        renderGuardians()
    }

    private fun bindProtectionAccordion() {
        val protectionColumn = findViewById<View>(R.id.codes_section).parent as LinearLayout
        protectionBack = Button(this).apply {
            text = "←  Back to Protection"
            isAllCaps = false
            setTextColor(getColor(R.color.paper))
            setBackgroundResource(R.drawable.bg_secondary_button)
            visibility = View.GONE
            setOnClickListener { openProtectionStep = -1; applyProtectionAccordion() }
        }
        protectionColumn.addView(protectionBack, protectionColumn.indexOfChild(findViewById(R.id.codes_section)))
        val headers = listOf(
            findViewById<TextView>(R.id.codes_section_header) to "Codes and alarm settings  →",
            findViewById<TextView>(R.id.contacts_section_header) to "Recovery contacts and Guardians  →",
            findViewById<TextView>(R.id.safeguards_section_header) to "Android safeguards  →",
        )
        headers.forEachIndexed { index, (header, label) ->
            header.text = label
            header.setOnClickListener { selectProtectionStep(index) }
            (header.parent as View).setOnClickListener { if (openProtectionStep == -1) selectProtectionStep(index) }
        }
        applyProtectionAccordion()
    }

    private fun buildSettingsPage() {
        val more = (findViewById<View>(R.id.more_page) as android.widget.ScrollView).getChildAt(0) as LinearLayout
        val container = findViewById<FrameLayout>(R.id.page_container)
        val scroll = android.widget.ScrollView(this).apply { isFillViewport = true; visibility = View.GONE }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (24 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        val backButton = Button(this).apply {
            text = "← Back to More"; isAllCaps = false
            setBackgroundResource(R.drawable.bg_secondary_button); setTextColor(getColor(R.color.paper))
            setOnClickListener { showPage(PAGE_MORE) }
        }
        column.addView(backButton)
        column.addView(TextView(this).apply {
            text = "Settings"; textSize = 30f; typeface = resources.getFont(R.font.fraunces)
            setTextColor(getColor(R.color.paper)); setPadding(0, 30, 0, 20)
        })
        fun heading(value: String) = TextView(this).apply {
            text = value; textSize = 12f; setTextColor(getColor(R.color.gold)); letterSpacing = 0.08f
            setPadding(0, 24, 0, 8)
        }
        column.addView(heading("ALARM & RECOVERY SOUND"))
        settingsRingtoneName = TextView(this).apply {
            textSize = 17f; setTextColor(getColor(R.color.paper)); setPadding(0, 6, 0, 8)
        }.also(column::addView)
        column.addView(TextView(this).apply {
            text = "The chosen ringtone is used for MISSING. STOLEN keeps the built-in siren and spoken finder message."
            textSize = 14f; setTextColor(getColor(R.color.paper_muted)); setPadding(0, 0, 0, 12)
        })
        column.addView(Button(this).apply {
            text = "Choose missing-phone ringtone"; isAllCaps = false
            setBackgroundResource(R.drawable.bg_secondary_button); setTextColor(getColor(R.color.paper))
            setOnClickListener { chooseMissingRingtone() }
        })
        column.addView(heading("APPEARANCE"))
        column.addView(Switch(this).apply {
            text = "Use light appearance"; setTextColor(getColor(R.color.paper)); isChecked = repository.lightModeEnabled
            setOnCheckedChangeListener { _, enabled -> applyLightMode(enabled) }
        })
        column.addView(heading("POWER BUTTON LIMIT"))
        column.addView(TextView(this).apply {
            text = "Android reserves shutdown controls for the operating system and device maker. Stolen Guard can lock the screen and keep recovery visible, but a normal app cannot truthfully guarantee that power-off is blocked."
            textSize = 14f; setTextColor(getColor(R.color.paper_muted)); setPadding(0, 6, 0, 18)
        })
        scroll.addView(column); container.addView(scroll)
        settingsPage = scroll
        val entry = Button(this).apply {
            text = "Settings  →"; isAllCaps = false
            setBackgroundResource(R.drawable.bg_secondary_button); setTextColor(getColor(R.color.paper))
            setOnClickListener { pages.forEach { it.visibility = View.GONE }; findViewById<View>(R.id.about_page).visibility = View.GONE; settingsPage.visibility = View.VISIBLE; currentPage = PAGE_SETTINGS; settingsPage.animateSmoothReveal(260L) }
        }
        more.addView(entry, 3)
        val disclosure = findViewById<RadioGroup>(R.id.contact_disclosure_group)
        val parent = disclosure.parent as LinearLayout
        val label = parent.getChildAt(parent.indexOfChild(disclosure) - 1)
        label.visibility = View.GONE
        disclosure.visibility = View.GONE
        refreshRingtoneName()
    }

    private fun selectProtectionStep(step: Int) {
        openProtectionStep = step
        applyProtectionAccordion(animate = true)
    }

    private fun applyProtectionAccordion(animate: Boolean = false) {
        if (!::pages.isInitialized) return
        val sections = listOf(
            findViewById<LinearLayout>(R.id.codes_section),
            findViewById<LinearLayout>(R.id.contacts_section),
            findViewById<LinearLayout>(R.id.safeguards_section),
        )
        sections.forEachIndexed { index, section ->
            val expanded = index == openProtectionStep
            section.visibility = if (openProtectionStep == -1 || expanded) View.VISIBLE else View.GONE
            for (childIndex in 2 until section.childCount) {
                val child = section.getChildAt(childIndex)
                if (child.id == R.id.contact_disclosure_group || (index == 1 && childIndex == section.indexOfChild(findViewById(R.id.contact_disclosure_group)) - 1)) { child.visibility = View.GONE; continue }
                if (index == 0 && (child.id == R.id.setup_form || child.id == R.id.change_codes_button)) {
                    child.visibility = if (!expanded) View.GONE else if (child.id == R.id.setup_form && repository.isConfigured && !editingCodes) View.GONE else if (child.id == R.id.change_codes_button && (!repository.isConfigured || editingCodes)) View.GONE else View.VISIBLE
                } else child.visibility = if (expanded && (child.id != R.id.full_screen_button || Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)) View.VISIBLE else View.GONE
            }
            if (expanded && animate) {
                section.alpha = 0.7f
                section.animate().alpha(1f).setDuration(motionDuration(260L)).setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f)).start()
            }
        }
        protectionBack.visibility = if (openProtectionStep == -1) View.GONE else View.VISIBLE
    }

    private fun bindActivityFilters() {
        findViewById<RadioGroup>(R.id.activity_filter_group).apply {
            check(R.id.filter_all)
            setOnCheckedChangeListener { _, id ->
                activityFilter = when (id) {
                    R.id.filter_real -> EventClass.REAL
                    R.id.filter_drill -> EventClass.DRILL
                    R.id.filter_safeguard -> EventClass.SAFEGUARD
                    else -> null
                }
                refreshActivity()
            }
        }
    }

    private fun bindResponseChoices() {
        val soundGroup = findViewById<RadioGroup>(R.id.stolen_sound_group)
        soundGroup.check(if (repository.stolenSoundStyle == StolenSoundStyle.ALARM) R.id.stolen_sound_alarm else R.id.stolen_sound_spoken)
        soundGroup.setOnCheckedChangeListener { _, checked ->
            repository.saveStolenSoundStyle(if (checked == R.id.stolen_sound_spoken) StolenSoundStyle.SPOKEN else StolenSoundStyle.ALARM)
        }
        val disclosureGroup = findViewById<RadioGroup>(R.id.contact_disclosure_group)
        disclosureGroup.check(
            when (repository.contactDisclosure) {
                ContactDisclosure.FULL -> R.id.disclosure_full
                ContactDisclosure.ALTERNATIVES_ONLY -> R.id.disclosure_alternatives
                ContactDisclosure.TAP_TO_REVEAL -> R.id.disclosure_tap
            },
        )
        disclosureGroup.setOnCheckedChangeListener { _, checked ->
            repository.saveContactDisclosure(
                when (checked) {
                    R.id.disclosure_alternatives -> ContactDisclosure.ALTERNATIVES_ONLY
                    R.id.disclosure_tap -> ContactDisclosure.TAP_TO_REVEAL
                    else -> ContactDisclosure.FULL
                },
            )
        }
    }

    private fun showPage(index: Int) {
        if (index == PAGE_PROTECTION && ::protectionBack.isInitialized) {
            openProtectionStep = -1
            applyProtectionAccordion()
        }
        currentPage = index
        if (::settingsPage.isInitialized) settingsPage.visibility = View.GONE
        findViewById<View>(R.id.about_page).visibility = View.GONE
        pages.forEachIndexed { pageIndex, page -> page.visibility = if (pageIndex == index) View.VISIBLE else View.GONE }
        navItems.forEachIndexed { itemIndex, item ->
            val color = getColor(if (itemIndex == index) R.color.gold else R.color.paper_muted)
            item.setTextColor(color)
            item.compoundDrawableTintList = ColorStateList.valueOf(color)
        }
        pages[index].animateSmoothReveal(260L)
        if (index == PAGE_ACTIVITY) refreshActivity()
    }

    private fun refreshActivity() {
        if (!::pages.isInitialized) return
        val events = RecoveryEventStore(this).events().filter { activityFilter == null || it.eventClass == activityFilter }
        val empty = findViewById<View>(R.id.activity_message).parent as View
        empty.visibility = if (events.isEmpty()) View.VISIBLE else View.GONE
        val container = findViewById<LinearLayout>(R.id.activity_events_container)
        container.removeAllViews()
        val formatter = SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault())
        events.forEach { event ->
            container.addView(TextView(this).apply {
                setBackgroundResource(R.drawable.bg_card)
                val padding = (18 * resources.displayMetrics.density).toInt()
                setPadding(padding, padding, padding, padding)
                setTextColor(getColor(R.color.paper))
                textSize = 14f
                text = "${event.eventClass.name}  ·  ${event.title}\n${event.detail}  ·  ${formatter.format(Date(event.timestamp))}"
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = (10 * resources.displayMetrics.density).toInt()
                }
            })
        }
    }

    private fun saveHelpers() {
        val values = contactInputs.map { it.text.toString().trim() }
        val numbers = listOf(values[2], values[4])
        when {
            values.any(String::isEmpty) -> toast("Add your name and both alternative contacts")
            numbers.any { !it.matches(Regex("[+0-9() -]{5,24}")) } -> toast("Check each phone number format")
            else -> {
                repository.saveRecoveryContacts(RecoveryContacts(values[0], "", values[1], values[2], values[3], values[4]))
                toast("Recovery contacts saved")
            }
        }
    }

    private fun showAboutPage() {
        pages.forEach { it.visibility = View.GONE }
        findViewById<View>(R.id.about_page).apply {
            visibility = View.VISIBLE
            animateSmoothReveal(300L)
        }
        currentPage = PAGE_ABOUT
    }

    private fun openMoreApps() {
        val uri = Uri.parse("https://play.google.com/store/search?q=Skeletal%20Labs%20Limited&c=apps")
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            .onFailure { toast("No browser or app store is available") }
    }

    private fun showSupportForm() {
        val categories = arrayOf("Suggestion", "Issue", "Question")
        var selectedCategory = categories.first()
        val category = Button(this).apply {
            text = "Message type: $selectedCategory"
            isAllCaps = false
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setTextColor(getColor(R.color.paper))
            setBackgroundResource(R.drawable.bg_input)
            setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0)
            compoundDrawablePadding = (12 * resources.displayMetrics.density).toInt()
            setPadding((12 * resources.displayMetrics.density).toInt(), 0, (12 * resources.displayMetrics.density).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (56 * resources.displayMetrics.density).toInt()).apply {
                bottomMargin = (8 * resources.displayMetrics.density).toInt()
            }
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("What can we help with?")
                    .setSingleChoiceItems(categories, categories.indexOf(selectedCategory)) { dialog, which ->
                        selectedCategory = categories[which]
                        text = "Message type: $selectedCategory"
                        dialog.dismiss()
                    }
                    .show().also(::styleDialog)
            }
        }
        val contact = guardianField("Email or phone (optional)", null)
        val message = guardianField("Tell us what happened or what you recommend", null).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 4
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            val horizontal = (16 * resources.displayMetrics.density).toInt()
            val vertical = (14 * resources.displayMetrics.density).toInt()
            setPadding(horizontal, vertical, horizontal, vertical)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (124 * resources.displayMetrics.density).toInt()).apply {
                bottomMargin = (8 * resources.displayMetrics.density).toInt()
            }
        }
        val note = TextView(this).apply {
            text = "This submission is sent to Skeletal Labs through Firebase. Do not include your security codes, SMS contents or sensitive contact details."
            setTextColor(getColor(R.color.paper_muted))
            textSize = 13f
            setPadding(4, 8, 4, 12)
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (20 * resources.displayMetrics.density).toInt()
            setPadding(padding, 0, padding, 0)
            addView(note); addView(category); addView(contact); addView(message)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Contact support")
            .setView(form)
            .setPositiveButton("Submit", null)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            val submit = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            submit.setOnClickListener {
                val categoryValue = selectedCategory.lowercase(Locale.ROOT)
                val contactValue = contact.text.toString().trim()
                val messageValue = message.text.toString().trim()
                when {
                    contactValue.length > 160 -> contact.error = "Keep this under 160 characters"
                    messageValue.length !in 10..2000 -> message.error = "Use 10 to 2,000 characters"
                    else -> {
                        submit.isEnabled = false
                        submit.text = "Sending…"
                        submitSupport(categoryValue, contactValue, messageValue) { success ->
                            if (success) {
                                dialog.dismiss()
                                toast("Thank you. Your message was submitted")
                            } else {
                                submit.isEnabled = true
                                submit.text = "Submit"
                                toast("Could not submit. Check your internet and try again")
                            }
                        }
                    }
                }
            }
        }
        dialog.show()
        styleDialog(dialog)
    }

    private fun submitSupport(category: String, contact: String, message: String, complete: (Boolean) -> Unit) {
        FirebaseInstallations.getInstance().id.addOnCompleteListener { installationTask ->
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            val payload = hashMapOf<String, Any>(
                "category" to category,
                "contact" to contact,
                "message" to message,
                "install_id" to (installationTask.result ?: "unavailable"),
                "app_version" to (packageInfo.versionName ?: "unknown"),
                "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
                "created_at" to FieldValue.serverTimestamp(),
            )
            FirebaseFirestore.getInstance().collection("support_submissions").add(payload)
                .addOnSuccessListener { complete(true) }
                .addOnFailureListener { complete(false) }
        }
    }

    private fun bindAnonymousStatistics() {
        val control = findViewById<Switch>(R.id.anonymous_statistics_switch)
        refreshingStatisticsSwitch = true
        control.isChecked = repository.anonymousStatisticsEnabled
        refreshingStatisticsSwitch = false
        control.setOnCheckedChangeListener { _, enabled ->
            if (refreshingStatisticsSwitch) return@setOnCheckedChangeListener
            if (enabled) {
                refreshingStatisticsSwitch = true
                control.isChecked = false
                refreshingStatisticsSwitch = false
                AlertDialog.Builder(this)
                    .setTitle("Share diagnostics and usage statistics?")
                    .setMessage("Stolen Guard will report app opens, app version, general device model and crash diagnostics when internet is available. It never uploads SMS content, security codes, contacts or location. You can turn this off at any time.")
                    .setPositiveButton("Allow") { _, _ -> setAnonymousStatistics(control, true) }
                    .setNegativeButton("Not now", null)
                    .show().also(::styleDialog)
            } else setAnonymousStatistics(control, false)
        }
    }

    private fun setAnonymousStatistics(control: Switch, enabled: Boolean) {
        repository.saveAnonymousStatistics(enabled)
        FirebaseRuntime.setDiagnosticsConsent(this, enabled)
        refreshingStatisticsSwitch = true
        control.isChecked = enabled
        refreshingStatisticsSwitch = false
        toast(if (enabled) "Diagnostics and statistics enabled" else "Diagnostics and statistics disabled")
    }

    private fun showUpdateCentre() {
        val remote = FirebaseRemoteConfig.getInstance()
        remote.fetchAndActivate().addOnCompleteListener {
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            val installedCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) packageInfo.longVersionCode.toInt() else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode
            }
            val installedName = packageInfo.versionName ?: installedCode.toString()
            val latest = remote.getLong("latest_version_code").toInt()
            val message = remote.getString("update_message").ifBlank { "Stolen Guard is up to date." }
            val url = approvedDownloadUrl(remote.getString("update_download_url"))
            val sha256 = approvedSha256(remote.getString("update_sha256"))
            val updateAvailable = latest > installedCode
            val publishedUpdateReady = updateAvailable && url != null && sha256 != null
            AlertDialog.Builder(this)
                .setTitle(if (updateAvailable) "Update available" else "You are up to date")
                .setMessage(
                    "Installed: $installedName\n\n" + when {
                        publishedUpdateReady -> "$message\n\nPublished SHA-256:\n$sha256"
                        updateAvailable -> "An update was announced, but its official URL and SHA-256 are not both published. Try again later."
                        else -> "This device has the latest published version."
                    },
                )
                .apply {
                    if (publishedUpdateReady) setPositiveButton("Open download page") { _, _ -> openDownloadPage(url) }
                    else setPositiveButton("Done", null)
                }
                .setNegativeButton(if (publishedUpdateReady) "Later" else null, null)
                .show().also(::styleDialog)
        }
    }

    private fun shareApp() {
        val url = approvedDownloadUrl(FirebaseRemoteConfig.getInstance().getString("update_download_url"))
            ?: return toast("The official download link has not been published yet")
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Stolen Guard by Skeletal Labs Limited")
            putExtra(Intent.EXTRA_TEXT, "Protect your Android phone with Stolen Guard by Skeletal Labs Limited. Download only from the official page: $url")
        }, "Share Stolen Guard"))
    }

    private fun approvedDownloadUrl(value: String): Uri? = runCatching { Uri.parse(value) }.getOrNull()
        ?.takeIf { it.scheme.equals("https", ignoreCase = true) && it.host?.lowercase() in OFFICIAL_DOWNLOAD_HOSTS }

    private fun approvedSha256(value: String): String? = value.trim().uppercase()
        .takeIf { it.matches(Regex("[0-9A-F]{64}")) }

    private fun openDownloadPage(uri: Uri) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            .onFailure { toast("No browser is available") }
    }

    private fun saveSetup() {
        if (editingCodes && codeChangeWaitMillis() > 0) return toast("Codes can be changed once every 3 days")
        val trigger = triggerCodeInput.text.toString()
        val stopPin = stopPinInput.text.toString()
        val currentPinInput = findViewById<EditText>(R.id.current_pin_input)
        when {
            !trigger.matches(Regex("[0-9]{4}")) -> toast("Use exactly four digits for the trigger code")
            !stopPin.matches(Regex("[0-9]{6}")) -> toast("Use exactly six digits for the Owner PIN")
            editingCodes && !repository.stopPinMatches(currentPinInput.text.toString().toCharArray()) -> currentPinInput.error = "Enter your current Owner PIN"
            else -> {
                AlertDialog.Builder(this)
                    .setTitle(if (editingCodes) "Replace both recovery codes?" else "Save recovery codes?")
                    .setMessage("Your commands will use $trigger from now on. Keep your Owner PIN private; it is the only code that stops an active response.")
                    .setPositiveButton("Confirm and arm") { _, _ ->
                        if (editingCodes && codeChangeWaitMillis() > 0) {
                            toast("Codes can be changed once every 3 days")
                            return@setPositiveButton
                        }
                        repository.saveConfiguration(trigger.toCharArray(), stopPin.toCharArray())
                        triggerCodeInput.text.clear()
                        stopPinInput.text.clear()
                        currentPinInput.text.clear()
                        editingCodes = false
                        setupForm.visibility = View.GONE
                        toast("Recovery codes updated and protection armed")
                        refreshScreen()
                    }
                    .setNegativeButton("Review", null)
                    .show().also(::styleDialog)
            }
        }
    }

    private fun revealSetupForm() {
        val wait = codeChangeWaitMillis()
        if (wait > 0) {
            val date = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(repository.codesChangedAt + 3 * 24 * 60 * 60 * 1000L))
            return toast("You can change your codes again after $date")
        }
        editingCodes = true
        findViewById<View>(R.id.current_pin_input).visibility = View.VISIBLE
        findViewById<TextView>(R.id.code_change_note).apply {
            visibility = View.VISIBLE
            text = if (repository.codesChangedAt == 0L) "Confirm the new Recovery Code carefully."
            else "Last changed ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(repository.codesChangedAt))}. Changing it replaces the commands you previously shared."
        }
        changeCodesButton.visibility = View.GONE
        setupForm.visibility = View.VISIBLE
        setupForm.alpha = 0f
        setupForm.translationY = -18f
        setupForm.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(motionDuration(320L))
            .setInterpolator(PathInterpolator(0.16f, 1f, 0.3f, 1f))
            .start()
        triggerCodeInput.requestFocus()
    }

    private fun codeChangeWaitMillis(): Long {
        val changed = repository.codesChangedAt
        if (changed <= 0L) return 0L
        return (changed + 3 * 24 * 60 * 60 * 1000L - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    private fun bindLightMode() {
        findViewById<Switch>(R.id.light_mode_switch).apply {
            isChecked = repository.lightModeEnabled
            setOnCheckedChangeListener { _, enabled -> applyLightMode(enabled) }
        }
    }

    private fun applyLightMode(enabled: Boolean) {
        repository.saveLightMode(enabled)
        val manager = getSystemService(UiModeManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.setApplicationNightMode(if (enabled) UiModeManager.MODE_NIGHT_NO else UiModeManager.MODE_NIGHT_AUTO)
        } else {
            @Suppress("DEPRECATION")
            resources.updateConfiguration(Configuration(resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (enabled) Configuration.UI_MODE_NIGHT_NO else Configuration.UI_MODE_NIGHT_UNDEFINED
            }, resources.displayMetrics)
            recreate()
        }
    }

    private fun confirmClose() {
        AlertDialog.Builder(this)
            .setTitle("Close Stolen Guard?")
            .setMessage("Protection continues in the background after the screen closes.")
            .setPositiveButton("Close app") { _, _ -> finishAffinity() }
            .setNegativeButton("Return", null)
            .show().also(::styleDialog)
    }

    @Deprecated("Maintains Android 8 back-navigation compatibility")
    override fun onBackPressed() {
        when (currentPage) {
            PAGE_ABOUT -> showPage(PAGE_MORE)
            PAGE_SETTINGS -> showPage(PAGE_MORE)
            PAGE_PROTECTION -> if (openProtectionStep != -1) { openProtectionStep = -1; applyProtectionAccordion() } else showPage(PAGE_HOME)
            PAGE_HOME -> confirmClose()
            else -> showPage(PAGE_HOME)
        }
    }

    private fun refreshScreen() {
        refreshing = true
        when {
            repository.isRecoveryActive -> setStatus("Recovery is active.", "●  RECOVERY", R.color.danger, R.drawable.bg_status_off)
            repository.isArmed -> setStatus("Your guard is on.", "●  ACTIVE", R.color.safe, R.drawable.bg_status_ready)
            repository.isConfigured -> setStatus("Your guard is paused.", "●  PAUSED", R.color.gold, R.drawable.bg_status_off)
            else -> setStatus("Let’s get you ready.", "●  SETUP", R.color.gold, R.drawable.bg_status_off)
        }
        findViewById<TextView>(R.id.hero_subtitle).text = when {
            repository.isRecoveryActive -> "The recovery response is running on this phone."
            repository.isArmed -> "Your recovery commands are ready. Check your safeguards below."
            repository.isConfigured -> "Turn protection on to receive recovery commands."
            else -> "Complete setup to prepare your phone for recovery."
        }
        armedSwitch.isEnabled = repository.isConfigured
        armedSwitch.isChecked = repository.isArmed
        if (repository.isConfigured && !editingCodes) {
            setupForm.visibility = View.GONE
            changeCodesButton.visibility = View.VISIBLE
        } else {
            setupForm.visibility = View.VISIBLE
            changeCodesButton.visibility = View.GONE
        }
        refreshReadiness()
        applyProtectionAccordion()
        refreshing = false
    }

    private fun setStatus(title: String, pill: String, color: Int, background: Int) {
        heroTitle.text = title
        statusPill.text = pill
        statusPill.setTextColor(getColor(color))
        statusPill.setBackgroundResource(background)
    }

    private fun refreshReadiness() {
        val notifications = getSystemService(NotificationManager::class.java)
        val devicePolicy = getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(this, StolenGuardAdminReceiver::class.java)
        val power = getSystemService(PowerManager::class.java)
        val checks = listOf(
            "SMS reception" to granted(Manifest.permission.RECEIVE_SMS),
            "Torch access" to granted(Manifest.permission.CAMERA),
            "Notifications" to (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS)),
            "Immediate screen lock" to devicePolicy.isAdminActive(admin),
            "Full-screen alert" to (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || notifications.canUseFullScreenIntent()),
            "Do Not Disturb override" to notifications.isNotificationPolicyAccessGranted,
            "Background recovery" to power.isIgnoringBatteryOptimizations(packageName),
        )
        val readyCount = checks.count { it.second }
        val permissionReady = checks.take(3).all { it.second }
        listOf(
            Triple(R.id.permissions_button, "SMS, torch and notifications", permissionReady),
            Triple(R.id.device_admin_button, "Screen locking", checks[3].second),
            Triple(R.id.dnd_button, "Do Not Disturb override", checks[5].second),
            Triple(R.id.full_screen_button, "Full-screen alert", checks[4].second),
            Triple(R.id.battery_button, "Background reliability", checks[6].second),
        ).forEach { (id, label, ready) ->
            findViewById<Button>(id).apply {
                text = "${if (ready) "✓ Ready" else "Set up →"}  ·  $label"
                setBackgroundResource(if (ready) R.drawable.bg_secondary_button else R.drawable.bg_brass_notice)
                setTextColor(getColor(if (ready) R.color.safe else R.color.paper))
                minHeight = (58 * resources.displayMetrics.density).toInt()
            }
        }
        findViewById<Button>(R.id.fortified_mode_button).apply {
            val available = FortifiedRecovery.isAvailable(this@MainActivity)
            val active = available && repository.fortifiedLockShieldEnabled
            text = when {
                active -> "✓ Active  ·  Fortified Lock Shield"
                available -> "Ready to enable  →  ·  Fortified Lock Shield"
                repository.manufacturerPowerStatus == ManufacturerPowerStatus.VERIFIED_BY_OWNER -> "✓ Owner verified  ·  Power-off authentication"
                ManufacturerPowerProtection.detect(this@MainActivity) != null -> "Set up  →  ·  Manufacturer power-off protection"
                XiaomiRecoveryCapability.detect(this@MainActivity) != null && repository.xiaomiRecoveryReviewed -> "✓ Reviewed  ·  Xiaomi offline recovery"
                XiaomiRecoveryCapability.detect(this@MainActivity) != null -> "Set up  →  ·  Xiaomi offline recovery"
                else -> "Advanced setup  →  ·  Fortified Lock Shield"
            }
            val verified = active || repository.manufacturerPowerStatus == ManufacturerPowerStatus.VERIFIED_BY_OWNER ||
                (XiaomiRecoveryCapability.detect(this@MainActivity) != null && repository.xiaomiRecoveryReviewed)
            setBackgroundResource(if (verified) R.drawable.bg_secondary_button else R.drawable.bg_brass_notice)
            setTextColor(getColor(if (verified) R.color.safe else R.color.paper))
        }
        val signature = checks.joinToString("") { if (it.second) "1" else "0" }
        if (repository.guardHealthSignature.isNotEmpty() && repository.guardHealthSignature != signature) {
            RecoveryEventStore(this).record(RecoveryEvent(EventClass.SAFEGUARD, "Guard Health changed", "$readyCount of ${checks.size} safeguards ready"))
        }
        repository.saveGuardHealthSignature(signature)
        findViewById<GuardRingView>(R.id.guard_ring).readyCount = readyCount
        val level = when {
            readyCount == checks.size -> "Fortress"
            readyCount >= 4 -> "Strong"
            else -> "Basic"
        }
        readinessSummary.text = "$level · $readyCount of ${checks.size} ready"
        readinessList.text = checks.joinToString("\n") { (label, ready) -> "${if (ready) "✓" else "○"}  $label" }
        readinessSummary.text = "$level · $readyCount of ${checks.size} ready"
        findViewById<TextView>(R.id.guard_tiers).text = when (level) {
            "Fortress" -> "Basic ✓  ·  Strong ✓  ·  Fortress ✓"
            "Strong" -> "Basic ✓  ·  Strong ✓  ·  Fortress"
            else -> "Basic ✓  ·  Strong  ·  Fortress"
        }
        readinessList.text = checks.joinToString("\n") { (label, ready) -> "${if (ready) "✓" else "○"}  $label" }
        val nextCard = findViewById<View>(R.id.next_action_card)
        if (readyCount == checks.size) {
            nextCard.visibility = View.GONE
        } else {
            nextCard.visibility = View.VISIBLE
            findViewById<TextView>(R.id.next_action_label).text = "NEXT · ABOUT 20 SECONDS"
            findViewById<TextView>(R.id.next_action_detail).text = "Enable ${checks.first { !it.second }.first}"
        }
    }

    private fun requestDeviceAdmin() {
        val manager = getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(this, StolenGuardAdminReceiver::class.java)
        if (manager.isAdminActive(admin)) return toast("Immediate screen locking is ready")
        startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Used only to lock the screen after an authorized recovery SMS.")
        })
    }

    private fun requestDoNotDisturbAccess() {
        if (getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted) toast("Do Not Disturb override is ready")
        else startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }

    private fun requestFullScreenAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.canUseFullScreenIntent()) toast("Full-screen recovery alerts are ready")
        else startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
    }

    private fun requestBatteryExemption() {
        val power = getSystemService(PowerManager::class.java)
        if (power.isIgnoringBatteryOptimizations(packageName)) toast("Background recovery is ready")
        else startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
    }

    private fun startRecoveryDrill(mode: RecoveryMode = RecoveryMode.STOLEN) {
        if (!repository.isConfigured) return toast("Save your recovery codes first")
        val message = TextView(this).apply {
            setPadding(56, 12, 56, 8)
            textSize = 17f
            text = "Starting in 5 seconds. Remember your Owner PIN."
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Practice ${mode.name}")
            .setView(message)
            .setNegativeButton("Cancel", null)
            .create()
        val timer = object : CountDownTimer(5_000, 1_000) {
            override fun onTick(remaining: Long) {
                message.text = "Starting in ${(remaining + 999) / 1_000} seconds. Remember your Owner PIN."
            }
            override fun onFinish() {
                if (!dialog.isShowing) return
                dialog.dismiss()
                repository.setRecoveryActive(true, mode, drill = true)
                RecoveryEventStore(this@MainActivity).record(RecoveryEvent(EventClass.DRILL, "${mode.name} drill started", "Started from this device"))
                startForegroundService(RecoveryService.startIntent(this@MainActivity))
            }
        }
        dialog.setOnShowListener { timer.start() }
        dialog.setOnDismissListener { timer.cancel() }
        dialog.show()
        styleDialog(dialog)
    }

    private fun chooseMissingRingtone() {
        startActivityForResult(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            repository.missingRingtoneUri?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
        }, REQUEST_RINGTONE)
    }

    @Deprecated("Uses the platform ringtone picker for Android 8 compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if (requestCode == REQUEST_CONTACT_ONE || requestCode == REQUEST_CONTACT_TWO || requestCode == REQUEST_WIZARD_CONTACT_ONE || requestCode == REQUEST_WIZARD_CONTACT_TWO) {
            val uri = data?.data ?: return
            contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val selectedName = cursor.getString(0).orEmpty()
                    val selectedPhone = cursor.getString(1).orEmpty()
                    if (requestCode == REQUEST_WIZARD_CONTACT_ONE || requestCode == REQUEST_WIZARD_CONTACT_TWO) {
                        wizardContactNameInput?.setText(selectedName)
                        wizardContactPhoneInput?.setText(selectedPhone)
                    } else {
                        val target = if (requestCode == REQUEST_CONTACT_ONE) 1 else 3
                        contactInputs[target].setText(selectedName)
                        contactInputs[target + 1].setText(selectedPhone)
                    }
                }
            }
            return
        }
        if (requestCode != REQUEST_RINGTONE) return
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        repository.saveMissingRingtone(uri?.toString())
        refreshRingtoneName()
    }

    private fun refreshRingtoneName() {
        val uri = repository.missingRingtoneUri?.let(Uri::parse)
        val name = if (uri == null) "Device default ringtone"
        else runCatching { RingtoneManager.getRingtone(this, uri)?.getTitle(this) }.getOrNull() ?: "Selected ringtone"
        findViewById<TextView>(R.id.ringtone_name).text = name
        settingsRingtoneName?.text = name
    }

    private fun pickContact(requestCode: Int) {
        startActivityForResult(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI), requestCode)
    }

    private fun requestRequiredPermissions() {
        val permissions = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permissions += Manifest.permission.POST_NOTIFICATIONS
        val missing = permissions.filterNot(::granted)
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQUEST_PERMISSIONS)
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun styleDialog(dialog: AlertDialog) {
        dialog.window?.decorView?.post { applyDialogTypeface(dialog.window?.decorView) }
    }

    private fun applyDialogTypeface(view: View?) {
        if (view == null) return
        if (view is TextView) {
            val titleId = resources.getIdentifier("alertTitle", "id", "android")
            view.typeface = resources.getFont(if (view.id == titleId) R.font.fraunces else R.font.manrope)
        }
        if (view is ViewGroup) for (index in 0 until view.childCount) applyDialogTypeface(view.getChildAt(index))
    }

    private companion object {
        val OFFICIAL_DOWNLOAD_HOSTS = setOf(
            "stolen-guard.web.app",
            "stolen-guard.firebaseapp.com",
            "firebasestorage.googleapis.com",
            "storage.googleapis.com",
            "stolen-guard-hosting.vercel.app",
        )
        const val REQUEST_PERMISSIONS = 1001
        const val REQUEST_RINGTONE = 1002
        const val REQUEST_CONTACT_ONE = 1003
        const val REQUEST_CONTACT_TWO = 1004
        const val REQUEST_WIZARD_CONTACT_ONE = 1005
        const val REQUEST_WIZARD_CONTACT_TWO = 1006
        const val PAGE_HOME = 0
        const val PAGE_PROTECTION = 1
        const val PAGE_ACTIVITY = 2
        const val PAGE_MORE = 3
        const val PAGE_ABOUT = 4
        const val PAGE_SETTINGS = 5
    }
}
