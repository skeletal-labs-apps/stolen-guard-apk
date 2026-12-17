package app.stolenguard.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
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
    private lateinit var readinessSummary: TextView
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
    private var promptedForSetup = false
    private var recoveryContactsFlowOpen = false
    private var contactsPromptSkipped = false
    private var wizardContactNameInput: EditText? = null
    private var wizardContactPhoneInput: EditText? = null
    private var currentPage = PAGE_HOME

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = ProtectionRepository(this)
        contactsPromptSkipped = repository.contactsPromptSkipped
        setContentView(R.layout.activity_shell)
        constrainContentOnLargeScreens()
        bindViews()
        bindActions()
        // No automatic permission dialogs on first launch: permissions are
        // requested from Protection (and the onboarding extras page) only.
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
        readinessSummary = findViewById(R.id.readiness_summary)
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
            R.id.open_protection_button, R.id.test_alarm_button,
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
        armedSwitch.setOnCheckedChangeListener { _, checked ->
            if (!refreshing && repository.isConfigured && repository.isArmed != checked) {
                repository.setArmed(checked)
                refreshScreen()
            }
        }
        findViewById<Button>(R.id.device_admin_button).setOnClickListener { requestDeviceAdmin() }
        findViewById<Button>(R.id.permissions_button).setOnClickListener { requestCorePermissions() }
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
        findViewById<Button>(R.id.more_back_button).setOnClickListener { showPage(PAGE_HOME) }
        findViewById<Button>(R.id.update_centre_button).setOnClickListener { showUpdateCentre() }
        findViewById<Button>(R.id.share_app_button).setOnClickListener { shareApp() }
        bindAnonymousStatistics()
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
        val country = java.util.Locale.getDefault().displayCountry.takeIf { it.isNotBlank() }
        findViewById<TextView>(R.id.release_channel_text).text =
            listOfNotNull("Android 8.0+", country, if (BuildConfig.INTERNAL_TEST_BUILD) "Internal Test Only" else null).joinToString("  ·  ")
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
            .setTitle("What your phone allows")
            .setMessage("Stolen Guard can hear a text message while the phone is on, even in the background. Your phone does not let normal apps turn mobile data on by themselves, stop the phone from turning off, or bring back a phone that was reset to factory settings. Wi-Fi controls also change between phone brands.\n\nIf the alarm screen ever fails to appear or traps you, there is a last-resort exit: a guardian or recovery contact can text STOP followed by your 6-digit deactivation code (for example: STOP 123456) from their phone, and the alarm stops — no screen needed. Unlocking your phone is never blocked; only silencing the alarm is.")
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
                    .setTitle("Xiaomi: finding your phone offline")
                    .setMessage("Xiaomi phones like this one do not offer that power-button setting. Instead, look at Xiaomi Find Device, Google’s offline phone lock, and Find Hub offline finding. Stolen Guard can note that you checked, but it cannot read those protected settings.")
                    .setPositiveButton("Open auto-start settings") { _, _ -> openSafely(autostartIntent(), "autostart_settings") }
                    .setNeutralButton("Open Xiaomi settings") { _, _ -> openSafely(xiaomi.xiaomiSettingsIntent, "xiaomi_settings") }
                    .setNegativeButton("Close", null)
                    .show().also(::styleDialog)
                return
            }
            if (Build.MANUFACTURER.lowercase() in setOf("tecno", "infinix", "itel")) {
                AlertDialog.Builder(this)
                    .setTitle("Keep Stolen Guard awake")
                    .setMessage("HiOS phones can close background apps to save battery. In the auto-start list, find Stolen Guard and turn it on, then also allow it in battery settings. When a friend’s text arrives, Stolen Guard can then wake up right away.")
                    .setPositiveButton("Open auto-start settings") { _, _ -> openSafely(autostartIntent(), "autostart_settings") }
                    .setNeutralButton("Battery settings") { _, _ -> requestBatteryExemption() }
                    .setNegativeButton("Close", null)
                    .show().also(::styleDialog)
                return
            }
            val builder = AlertDialog.Builder(this)
                .setTitle(if (capability != null) "${capability.manufacturer} power-button protection" else "Extra lock needs special setup")
                .setMessage(
                    if (capability != null) "${capability.directions}\n\nStolen Guard can’t read this protected setting. After you check it, come back and tell us what you found."
                    else "This phone gives Stolen Guard the normal permission to lock the screen, not full control of the phone. The extra power-button lock only works when a phone is set up specially for it: on a brand-new, just-reset phone, or set up by computer before any accounts are added.",
                )
            if (capability != null) {
                builder.setPositiveButton("Open settings") { _, _ -> openSafely(capability.settingsIntent, "manufacturer_power") }
                    .setNeutralButton("Yes, I checked it") { _, _ ->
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
            .setTitle(if (active) "Extra power-button lock is on" else "Turn on the extra power-button lock?")
            .setMessage("When this is on, Stolen Guard watches your phone locking and makes the normal power-off menu harder to use — even before a STOLEN text arrives. Unlocking your phone normally turns it off. This is still experimental, and holding the power button for a long time (a forced restart by the phone maker) can’t be stopped.")
            .setPositiveButton(if (active) "Keep it on" else "Turn it on") { _, _ ->
                if (!active) {
                    repository.saveFortifiedLockShield(true)
                    startForegroundService(Intent(this, FortifiedLockShieldService::class.java))
                    refreshScreen()
                }
            }
            .setNegativeButton(if (active) "Turn it off" else "Not now") { _, _ ->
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
        showAppDialog(
            title = task.title,
            message = task.message,
            positiveText = "Do now",
            onPositive = {
                repository.clearSetupReminder()
                promptedForSetup = false
                when (task.action) {
                    SetupTaskAction.RECOVERY_CODES -> { showPage(PAGE_PROTECTION); selectProtectionStep(0) }
                    SetupTaskAction.CONTACTS -> showPostOnboardingContactsIfNeeded()
                    SetupTaskAction.PERMISSIONS -> requestCorePermissions()
                    SetupTaskAction.SCREEN_LOCK -> requestDeviceAdmin()
                    SetupTaskAction.DND -> requestDoNotDisturbAccess()
                    SetupTaskAction.FULL_SCREEN -> requestFullScreenAccess()
                    SetupTaskAction.BATTERY -> requestBatteryExemption()
                    SetupTaskAction.DEVICE_GUIDANCE -> startActivity(Intent(this, OnboardingActivity::class.java))
                }
            },
            negativeText = if (task.priority == SetupTaskPriority.IMPORTANT) "Later" else null,
            cancelable = task.priority == SetupTaskPriority.IMPORTANT,
        ) { repository.snoozeSetupReminder() }
    }

    private fun showPostOnboardingContactsIfNeeded(): Boolean {
        if (isFinishing || repository.isRecoveryActive || recoveryContactsFlowOpen) return recoveryContactsFlowOpen
        val saved = repository.recoveryContacts
        if (listOf(saved.ownerName, saved.contactOneName, saved.contactOnePhone, saved.contactTwoName, saved.contactTwoPhone).none(String::isBlank)) return false
        recoveryContactsFlowOpen = true
        // Mandatory: the finder screen, the spoken numbers and the rescue-text
        // stop all depend on these two contacts. No "Later" — the wizard
        // steps themselves are non-cancelable until both contacts are in.
        showAppDialog(
            title = "Help your phone get home",
            message = "Add two trusted contacts a finder can call. Your number stays hidden.",
            positiveText = "Add contacts",
            onPositive = {
                recoveryContactsFlowOpen = false
                showOwnerNameStep(saved)
            },
            negativeText = null,
            cancelable = false,
        ) {
            recoveryContactsFlowOpen = false
        }
        return true
    }

    private fun showOwnerNameStep(saved: RecoveryContacts) {
        val owner = recoveryContactField("Your name", saved.ownerName, false)
        val dialog = AlertDialog.Builder(this)
            .setTitle("1 of 3 · Who owns this phone?")
            .setMessage("Shown on the recovery screen.")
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
            .setMessage(if (number == 1) "Someone a finder can call." else "A second person, just in case.")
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
            .setTitle("Choose a practice test")
            .setItems(arrayOf("Phone nearby · soft ringing", "Phone stolen · loud alarm")) { _, which ->
                startRecoveryDrill(if (which == 0) RecoveryMode.MISSING else RecoveryMode.STOLEN)
            }
            .setNegativeButton("Cancel", null)
            .show().also(::styleDialog)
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
        if (index == null && repository.guardians.size >= 5) return toast("You can add up to five people you trust")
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
            .setTitle(if (existing == null) "Add a person you trust" else "Edit person")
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
        val headers = listOf(R.id.codes_section_header, R.id.contacts_section_header, R.id.safeguards_section_header)
        headers.forEachIndexed { index, id ->
            val header = findViewById<TextView>(id)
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
            fontVariationSettings = "'opsz' 100, 'wght' 600, 'SOFT' 0, 'WONK' 0"
            setTextColor(getColor(R.color.paper)); setPadding(0, 30, 0, 20)
        })
        fun heading(value: String) = TextView(this).apply {
            text = value; textSize = 12f; setTextColor(getColor(R.color.gold)); letterSpacing = 0.08f
            setPadding(0, 24, 0, 8)
        }
        column.addView(heading("ALARM SOUND"))
        settingsRingtoneName = TextView(this).apply {
            textSize = 17f; setTextColor(getColor(R.color.paper)); setPadding(0, 6, 0, 8)
        }.also(column::addView)
        column.addView(TextView(this).apply {
            text = "The ringtone you pick is used when a phone is nearby-lost (MISSING). When the phone is stolen (STOLEN), the loud siren and spoken message play instead."
            textSize = 14f; setTextColor(getColor(R.color.paper_muted)); setPadding(0, 0, 0, 12)
        })
        column.addView(Button(this).apply {
            text = "Choose missing-phone ringtone"; isAllCaps = false
            setBackgroundResource(R.drawable.bg_secondary_button); setTextColor(getColor(R.color.paper))
            setOnClickListener { chooseMissingRingtone() }
        })
        column.addView(heading("ABOUT THE POWER BUTTON"))
        column.addView(TextView(this).apply {
            text = "Android gives control of the power button to the phone maker. Stolen Guard can lock the screen and keep the alarm screen showing, but a normal app can’t honestly promise to stop the phone from turning off."
            textSize = 14f; setTextColor(getColor(R.color.paper_muted)); setPadding(0, 6, 0, 18)
        })
        scroll.addView(column); container.addView(scroll)
        settingsPage = scroll
        val entry = Button(this).apply {
            text = "Settings  →"; isAllCaps = false
            setCompoundDrawablesWithIntrinsicBounds(R.drawable.sg_icon_settings, 0, 0, 0)
            compoundDrawablePadding = (16 * resources.displayMetrics.density).toInt()
            setBackgroundResource(R.drawable.bg_showcase_card); setTextColor(getColor(R.color.paper))
            minHeight = (64 * resources.displayMetrics.density).toInt()
            setOnClickListener { pages.forEach { it.visibility = View.GONE }; findViewById<View>(R.id.about_page)?.visibility = View.GONE; settingsPage.visibility = View.VISIBLE; currentPage = PAGE_SETTINGS; settingsPage.animateSmoothReveal(260L) }
        }
        more.addView(entry, 3)
        findViewById<View>(R.id.more_settings_icon).setOnClickListener { entry.performClick() }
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
        findViewById<android.widget.ScrollView>(R.id.protection_page).scrollTo(0, 0)
    }

    private fun applyProtectionAccordion(animate: Boolean = false) {
        if (!::pages.isInitialized) return
        val sections = listOf(
            findViewById<LinearLayout>(R.id.codes_section),
            findViewById<LinearLayout>(R.id.contacts_section),
            findViewById<LinearLayout>(R.id.safeguards_section),
        )
        val overview = openProtectionStep == -1
        val column = sections.first().parent as LinearLayout
        findViewById<TextView>(R.id.protection_status_text).text = when {
            repository.isRecoveryActive -> "Alarm is active"
            repository.isArmed -> "Protection active"
            else -> "Protection is off"
        }
        for (i in 0 until column.indexOfChild(protectionBack)) {
            column.getChildAt(i).visibility = if (overview) View.VISIBLE else View.GONE
        }
        val contacts = repository.recoveryContacts
        val count = listOf(contacts.contactOnePhone, contacts.contactTwoPhone).count { it.isNotBlank() }
        val summaries = listOf(
            if (repository.isConfigured) "ALARM READY" else "SET UP YOUR CODES",
            if (count == 1) "1 RECOVERY CONTACT" else "$count RECOVERY CONTACTS",
            "PHONE SAFETY"
        )
        val titles = listOf("Codes and alarm sounds", "People a finder can call", "Phone safety settings")
        sections.forEachIndexed { index, section ->
            val expanded = index == openProtectionStep
            val header = section.getChildAt(1) as TextView
            header.text = titles[index] + if (overview) "   ›" else ""
            header.isClickable = overview
            header.isFocusable = overview
            section.isClickable = overview
            (section.getChildAt(0) as TextView).text = if (overview) summaries[index] else "PROTECTION"
            section.minimumHeight = if (overview) (132 * resources.displayMetrics.density).toInt() else 0
            section.visibility = if (openProtectionStep == -1 || expanded) View.VISIBLE else View.GONE
            for (childIndex in 2 until section.childCount) {
                val child = section.getChildAt(childIndex)
                if (child.id == R.id.contact_disclosure_group || (index == 1 && childIndex == section.indexOfChild(findViewById(R.id.contact_disclosure_group)) - 1)) { child.visibility = View.GONE; continue }
                if (index == 0 && (child.id == R.id.setup_form || child.id == R.id.change_codes_button)) {
                    child.visibility = if (!expanded) View.GONE else if (child.id == R.id.setup_form && repository.isConfigured && !editingCodes) View.GONE else if (child.id == R.id.change_codes_button && (!repository.isConfigured || editingCodes)) View.GONE else View.VISIBLE
                } else child.visibility = if ((expanded || childIndex == 2) && (child.id != R.id.full_screen_button || Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)) View.VISIBLE else View.GONE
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
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                val padding = (14 * resources.displayMetrics.density).toInt()
                setPadding(padding, padding, padding, padding)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = (10 * resources.displayMetrics.density).toInt()
                }
            }
            val icon = TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 18f
                text = when (event.eventClass) {
                    EventClass.REAL -> "!"
                    EventClass.DRILL -> "≋"
                    EventClass.SAFEGUARD -> "✓"
                }
                setTextColor(getColor(if (event.eventClass == EventClass.SAFEGUARD) R.color.safe else R.color.gold))
                setBackgroundResource(if (event.eventClass == EventClass.SAFEGUARD) R.drawable.bg_status_ready else R.drawable.bg_brass_notice)
                layoutParams = LinearLayout.LayoutParams((42 * resources.displayMetrics.density).toInt(), (42 * resources.displayMetrics.density).toInt())
            }
            val copy = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((12 * resources.displayMetrics.density).toInt(), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val type = TextView(this).apply {
                text = "${event.eventClass.name}  ·  ${event.title}"
                setTextColor(getColor(if (event.eventClass == EventClass.SAFEGUARD) R.color.safe else R.color.gold))
                textSize = 12f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            val detail = TextView(this).apply {
                text = "${event.detail}  ·  ${formatter.format(Date(event.timestamp))}"
                setTextColor(getColor(R.color.paper_muted))
                textSize = 12f
                setPadding(0, (4 * resources.displayMetrics.density).toInt(), 0, 0)
            }
            copy.addView(type)
            copy.addView(detail)
            card.addView(icon)
            card.addView(copy)
            container.addView(card)
        }
    }

    private fun saveHelpers() {
        val values = contactInputs.map { it.text.toString().trim() }
        val numbers = listOf(values[2], values[4])
        when {
            values.any(String::isEmpty) -> toast("Type your name and both people’s phone numbers")
            numbers.any { !it.matches(Regex("[+0-9() -]{5,24}")) } -> toast("Check each phone number looks right")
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
            text = "This message goes to Skeletal Labs through Firebase. Please don’t include your secret codes, text messages, or anyone’s private phone numbers."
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
                    .setTitle("Send small help reports?")
                    .setMessage("If you say yes, Stolen Guard sends things like when the app is opened, which phone you have, and reports when it crashes — only when the internet is on. It never sends your text messages, secret codes, contacts, or where you are. You can turn this off anytime.")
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
        toast(if (enabled) "Help reports are now on" else "Help reports are now off")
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
                        publishedUpdateReady -> "$message\n\nSafety fingerprint (SHA-256) — this proves it’s the real update:\n$sha256"
                        updateAvailable -> "An update was announced, but we haven’t posted both the download link and its safety fingerprint yet. Try again later."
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
            ?: return toast("We haven’t posted the official download link yet")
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
            !trigger.matches(Regex("[0-9]{4}")) -> toast("Type exactly 4 numbers for your secret code")
            !stopPin.matches(Regex("[0-9]{6}")) -> toast("Use exactly six digits for the deactivation code")
            editingCodes && !repository.stopPinMatches(currentPinInput.text.toString().toCharArray()) -> currentPinInput.error = "Enter your current deactivation code"
            else -> {
                AlertDialog.Builder(this)
                    .setTitle(if (editingCodes) "Change both codes?" else "Save your codes?")
                    .setMessage("From now on, the text must end with $trigger. Keep your 6-digit deactivation code secret — it is the only thing that stops the alarm.")
                    .setPositiveButton("Yes, save them") { _, _ ->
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
                        toast("Codes saved — your phone is protected")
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
            text = if (repository.codesChangedAt == 0L) "Please double-check your new 4-digit trigger code."
            else "Last changed ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(repository.codesChangedAt))}. Changing it means the old code your friends know will stop working."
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

    private fun confirmClose() {
        AlertDialog.Builder(this)
            .setTitle("Close the app?")
            .setMessage("Your phone stays protected in the background, even after you close this screen.")
            .setPositiveButton("Yes, close it") { _, _ -> finishAffinity() }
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
            repository.isRecoveryActive -> setStatus("The alarm is ringing.")
            repository.isArmed -> setStatus("Protection is on")
            repository.isConfigured -> setStatus("Stolen Guard is off right now.")
            else -> setStatus("Let’s get you ready.")
        }
        findViewById<TextView>(R.id.hero_subtitle).text = when {
            repository.isRecoveryActive -> "The alarm is on."
            repository.isArmed -> "Send MISSING or STOLEN with your trigger code from another phone."
            repository.isConfigured -> "Tap below to turn protection on."
            else -> "Finish setting up — open Protection below."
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

    private fun setStatus(title: String) {
        val text = android.text.SpannableString(title)
        if (title == "Protection is on") {
            text.setSpan(android.text.style.ForegroundColorSpan(getColor(R.color.gold)), 14, title.length, 0)
        }
        heroTitle.text = text
        findViewById<View>(R.id.home_status_chip).visibility =
            if (repository.isArmed && !repository.isRecoveryActive) View.VISIBLE else View.GONE
    }

    private fun refreshReadiness() {
        val notifications = getSystemService(NotificationManager::class.java)
        val devicePolicy = getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(this, StolenGuardAdminReceiver::class.java)
        val power = getSystemService(PowerManager::class.java)
        val checks = listOf(
            "Can hear your text messages" to granted(Manifest.permission.RECEIVE_SMS),
            "Torch light" to granted(Manifest.permission.CAMERA),
            "Notifications" to (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS)),
            "Lock the screen right away" to devicePolicy.isAdminActive(admin),
            "Show over the lock screen" to (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || notifications.canUseFullScreenIntent()),
            "Sound even on silent" to notifications.isNotificationPolicyAccessGranted,
            "Works in the background" to power.isIgnoringBatteryOptimizations(packageName),
        )
        val readyCount = checks.count { it.second }
        val permissionReady = checks.take(3).all { it.second }
        listOf(
            Triple(R.id.permissions_button, "Texts, torch and alerts", permissionReady),
            Triple(R.id.device_admin_button, "Lock the screen", checks[3].second),
            Triple(R.id.dnd_button, "Sound even on silent", checks[5].second),
            Triple(R.id.full_screen_button, "Show over the lock screen", checks[4].second),
            Triple(R.id.battery_button, "Run in the background", checks[6].second),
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
                active -> "✓ On  ·  Extra power-button lock"
                available -> "Ready to turn on  →  ·  Extra power-button lock"
                repository.manufacturerPowerStatus == ManufacturerPowerStatus.VERIFIED_BY_OWNER -> "✓ You checked this  ·  Power-button setting"
                ManufacturerPowerProtection.detect(this@MainActivity) != null -> "Set up  →  ·  Power-button protection"
                XiaomiRecoveryCapability.detect(this@MainActivity) != null && repository.xiaomiRecoveryReviewed -> "✓ Reviewed  ·  Xiaomi: finding your phone offline"
                XiaomiRecoveryCapability.detect(this@MainActivity) != null -> "Set up  →  ·  Xiaomi: finding your phone offline"
                else -> "Needs special phone setup  →  ·  Extra power-button lock"
            }
            val verified = active || repository.manufacturerPowerStatus == ManufacturerPowerStatus.VERIFIED_BY_OWNER ||
                (XiaomiRecoveryCapability.detect(this@MainActivity) != null && repository.xiaomiRecoveryReviewed)
            setBackgroundResource(if (verified) R.drawable.bg_secondary_button else R.drawable.bg_brass_notice)
            setTextColor(getColor(if (verified) R.color.safe else R.color.paper))
        }
        val signature = checks.joinToString("") { if (it.second) "1" else "0" }
        if (repository.guardHealthSignature.isNotEmpty() && repository.guardHealthSignature != signature) {
            RecoveryEventStore(this).record(RecoveryEvent(EventClass.SAFEGUARD, "Phone safety updated", "$readyCount of ${checks.size} safety steps ready"))
        }
        repository.saveGuardHealthSignature(signature)
        readinessSummary.text = "$readyCount of ${checks.size} safety checks ready"
        findViewById<TextView>(R.id.safety_detail_status).apply {
            text = if (readyCount == checks.size) "Ready · all safety checks active" else "$readyCount of ${checks.size} safety checks ready"
            setTextColor(getColor(if (readyCount == checks.size) R.color.safe else R.color.paper))
        }
        val nextCard = findViewById<View>(R.id.next_action_card)
        val missing = checks.indexOfFirst { !it.second }
        val needsRepair = repository.isArmed && !repository.isRecoveryActive && missing >= 0
        findViewById<View>(R.id.home_status_chip).visibility =
            if (repository.isArmed && !repository.isRecoveryActive && missing < 0) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.protection_status_text).text = when {
            repository.isRecoveryActive -> "Alarm active"
            !repository.isArmed -> "Protection off"
            missing < 0 -> "Protection active"
            else -> "Protection needs attention"
        }
        nextCard.visibility = if (needsRepair) View.VISIBLE else View.GONE
        if (needsRepair) {
            val (status, explanation, action) = when (missing) {
                0 -> Triple("Emergency texts are off", "Allow SMS so your phone can receive trigger texts.", "Turn texts back on")
                1 -> Triple("The alert torch is off", "Camera access lets Stolen Guard flash the torch.", "Allow torch access")
                2 -> Triple("Alert notifications are off", "Allow notifications so recovery alerts can appear.", "Allow notifications")
                3 -> Triple("Automatic screen locking is off", "Allow Stolen Guard to lock the screen when a STOLEN text arrives.", "Set up screen locking")
                4 -> Triple("Lock-screen alerts are off", "Allow the recovery screen to appear over the lock screen.", "Allow lock-screen alerts")
                5 -> Triple("Do Not Disturb can silence the alarm", "Allow Stolen Guard to sound the alarm during Do Not Disturb.", "Allow alarm sound")
                else -> Triple("Background protection is limited", "Battery saving may interrupt Stolen Guard.", "Set up battery access")
            }
            setStatus(status)
            findViewById<TextView>(R.id.hero_subtitle).text = explanation
            findViewById<Button>(R.id.open_protection_button).apply {
                text = action
                setOnClickListener {
                    when (missing) {
                        in 0..2 -> requestCorePermissions()
                        3 -> requestDeviceAdmin()
                        4 -> requestFullScreenAccess()
                        5 -> requestDoNotDisturbAccess()
                        else -> requestBatteryExemption()
                    }
                }
            }
        }
    }

    // The three runtime permissions recovery silently depends on. Requested
    // directly (system dialogs) from the setup prompt and the Protection
    // button. If the user has permanently denied one, Android shows no
    // dialog at all — after the first request we detect that (no rationale
    // flag) and send them to this app's settings page instead of looping.
    private fun requestCorePermissions() {
        val permissions = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permissions += Manifest.permission.POST_NOTIFICATIONS
        val missing = permissions.filterNot(::granted)
        if (missing.isEmpty()) return toast("Texts, torch and alerts are ready")
        val prefs = getPreferences(MODE_PRIVATE)
        val askedBefore = prefs.getBoolean("core_permissions_asked", false)
        val permanentlyDenied = askedBefore && missing.none { shouldShowRequestPermissionRationale(it) }
        if (permanentlyDenied) {
            toast("Allow texts, torch and alerts in Stolen Guard settings")
            openSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")), "core_permissions_settings")
        } else {
            prefs.edit().putBoolean("core_permissions_asked", true).apply()
            requestPermissions(missing.toTypedArray(), REQUEST_PERMISSIONS)
        }
    }

    // Direct entry to the maker's auto-start manager (Xiaomi/HyperOS,
    // Transsion/HiOS). Component names change between versions, so try the
    // known ones and common variants; resolve-check protects every guess,
    // and the fallback lands on this app's settings page.
    private fun autostartIntent(): Intent {
        val candidates = listOf(
            Intent().setComponent(android.content.ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            Intent().setComponent(android.content.ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartActivity")),
            Intent().setComponent(android.content.ComponentName("com.transsion.phonemanager", "com.transsion.phonemanager.autostart.AutoStartActivity")),
            Intent().setComponent(android.content.ComponentName("com.transsion.phonemanager", "com.transsion.autostart.AutoStartActivity")),
            Intent().setComponent(android.content.ComponentName("com.transsion.hilauncher", "com.transsion.hilauncher.autostart.AutoStartActivity")),
        )
        return candidates.firstOrNull { it.resolveActivity(packageManager) != null }
            ?: Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
    }

    private fun requestDeviceAdmin() {
        val manager = getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(this, StolenGuardAdminReceiver::class.java)
        if (manager.isAdminActive(admin)) return toast("Locking right away is ready")
        openSafely(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Only used to lock the screen when a STOLEN text arrives.")
        }, "device_admin")
    }

    private fun requestDoNotDisturbAccess() {
        if (getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted) toast("Sounding through silent mode is ready")
        else openSafely(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "dnd_access")
    }

    private fun requestFullScreenAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.canUseFullScreenIntent()) toast("Showing over the lock screen is ready")
        else openSafely(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")), "full_screen_access")
    }

    private fun requestBatteryExemption() {
        val power = getSystemService(PowerManager::class.java)
        if (power.isIgnoringBatteryOptimizations(packageName)) toast("Working in the background is ready")
        else openSafely(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")), "battery_exemption")
    }

    private fun startRecoveryDrill(mode: RecoveryMode = RecoveryMode.STOLEN) {
        if (!repository.isConfigured) return toast("Save your secret codes first")
        val message = TextView(this).apply {
            setPadding(56, 12, 56, 8)
            textSize = 17f
            text = "Starting in 5 seconds. Remember your 6-digit deactivation code."
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Practice ${mode.name}")
            .setView(message)
            .setNegativeButton("Cancel", null)
            .create()
        val timer = object : CountDownTimer(5_000, 1_000) {
            override fun onTick(remaining: Long) {
                message.text = "Starting in ${(remaining + 999) / 1_000} seconds. Remember your 6-digit deactivation code."
            }
            override fun onFinish() {
                if (!dialog.isShowing) return
                dialog.dismiss()
                repository.setRecoveryActive(true, mode, drill = true)
                RecoveryEventStore(this@MainActivity).record(RecoveryEvent(EventClass.DRILL, "Practice test started", "Started from this phone"))
                startForegroundService(RecoveryService.startIntent(this@MainActivity))
            }
        }
        dialog.setOnShowListener { timer.start() }
        dialog.setOnDismissListener { timer.cancel() }
        dialog.show()
        styleDialog(dialog)
    }

    private fun chooseMissingRingtone() {
        // Some phone brands (HiOS included) have no ringtone picker activity —
        // launching it raw crashes the app with ActivityNotFoundException.
        runCatching {
            startActivityForResult(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                repository.missingRingtoneUri?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
            }, REQUEST_RINGTONE)
        }.onFailure { toast("Your phone’s ringtone list is not available here") }
    }

    @Deprecated("Pick a ringtone from your phone’s list")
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

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun styleDialog(dialog: AlertDialog) {
        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_modal)
        dialog.window?.decorView?.post { applyDialogTypeface(dialog.window?.decorView) }
    }

    /** Custom modal (dialog_app layout) used instead of stock platform dialogs. */
    private fun showAppDialog(
        title: String,
        message: String,
        positiveText: String,
        onPositive: (() -> Unit)? = null,
        negativeText: String? = null,
        cancelable: Boolean = true,
        onNegative: (() -> Unit)? = null,
    ) {
        val dialog = android.app.Dialog(this)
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
        dialog.setCancelable(cancelable)
        dialog.setCanceledOnTouchOutside(cancelable)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        dialog.window?.attributes = dialog.window?.attributes?.apply {
            width = (resources.displayMetrics.widthPixels * 0.88).toInt()
        }
        dialog.show()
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

    private companion object {
        val OFFICIAL_DOWNLOAD_HOSTS = setOf(
            "stolen-guard.web.app",
            "stolen-guard.firebaseapp.com",
            "firebasestorage.googleapis.com",
            "storage.googleapis.com",
            "github.com",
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
