package app.stolenguard.data

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import org.json.JSONArray
import org.json.JSONObject

data class RecoveryContacts(
    val ownerName: String,
    val ownerPhone: String,
    val contactOneName: String,
    val contactOnePhone: String,
    val contactTwoName: String,
    val contactTwoPhone: String,
)

data class Guardian(val name: String, val phone: String, val relationship: String, val enabled: Boolean = true)

enum class RecoveryMode { MISSING, STOLEN }
enum class StolenSoundStyle { ALARM, SPOKEN }
enum class ContactDisclosure { FULL, ALTERNATIVES_ONLY, TAP_TO_REVEAL }
enum class ManufacturerPowerStatus { UNKNOWN, VERIFIED_BY_OWNER, UNAVAILABLE_ON_DEVICE }

class ProtectionRepository(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    // Device-protected mirror of just the recovery-active flag and mode.
    // Credential-protected storage is unavailable between reboot and first
    // unlock, so without this mirror the boot receiver cannot know an alarm
    // was active and the siren would wait silently until someone unlocks.
    // Mirrored on every setRecoveryActive() write, so the two never diverge
    // once storage is unlocked.
    private val dpPreferences by lazy {
        runCatching {
            appContext.createDeviceProtectedStorageContext()
                .getSharedPreferences(DP_PREFS, Context.MODE_PRIVATE)
        }.getOrNull()
    }
    val isConfigured get() = preferences.contains(KEY_TRIGGER_HASH) && preferences.contains(KEY_STOP_HASH)
    val isArmed get() = isConfigured && preferences.getBoolean(KEY_ARMED, false)
    val isRecoveryActive get() =
        preferences.getBoolean(KEY_RECOVERY_ACTIVE, false) ||
            (dpPreferences?.getBoolean(KEY_RECOVERY_ACTIVE, false) ?: false)
    val recoveryMode get() = runCatching {
        val raw = if (preferences.contains(KEY_RECOVERY_MODE)) {
            preferences.getString(KEY_RECOVERY_MODE, null)
        } else {
            dpPreferences?.getString(KEY_RECOVERY_MODE, null)
        }
        RecoveryMode.valueOf(raw ?: RecoveryMode.STOLEN.name)
    }.getOrDefault(RecoveryMode.STOLEN)
    val isRecoveryDrill get() = preferences.getBoolean(KEY_RECOVERY_DRILL, false)
    // Reboot persistence (alarm resumes after power-off) is OFF by default
    // until the owner confirms on their own phone that unlock + PIN stop
    // work peacefully. Mirrored to device-protected storage like the
    // recovery-active flag so locked-boot reads can honour it.
    val bootPersistenceEnabled get() =
        preferences.getBoolean(KEY_BOOT_PERSISTENCE, false) ||
            (dpPreferences?.getBoolean(KEY_BOOT_PERSISTENCE, false) ?: false)
    fun saveBootPersistenceEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_BOOT_PERSISTENCE, enabled).apply()
        dpPreferences?.edit()?.putBoolean(KEY_BOOT_PERSISTENCE, enabled)?.apply()
    }
    val missingRingtoneUri get() = preferences.getString(KEY_MISSING_RINGTONE, null)
    val stolenSoundStyle get() = runCatching { StolenSoundStyle.valueOf(preferences.getString(KEY_STOLEN_SOUND, StolenSoundStyle.ALARM.name).orEmpty()) }.getOrDefault(StolenSoundStyle.ALARM)
    val contactDisclosure get() = ContactDisclosure.FULL
    val guardHealthSignature get() = preferences.getString(KEY_GUARD_HEALTH, "").orEmpty()
    val guardians: List<Guardian> get() {
        val raw = preferences.getString(KEY_GUARDIANS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(Guardian(item.getString("name"), item.getString("phone"), item.optString("relationship", "Guardian"), item.optBoolean("enabled", true)))
                }
            }
        }.getOrDefault(emptyList())
    }
    val hasCompletedOnboarding get() = preferences.getBoolean(KEY_ONBOARDING_COMPLETE, false)
    val hasChosenAnonymousStatistics get() = preferences.contains(KEY_ANONYMOUS_STATISTICS)
    val anonymousStatisticsEnabled get() = preferences.getBoolean(KEY_ANONYMOUS_STATISTICS, false)
    val deviceCapabilityProfileJson get() = preferences.getString(KEY_DEVICE_CAPABILITY_PROFILE, null)
    val adaptiveRecoveryReviewed get() = preferences.getBoolean(KEY_ADAPTIVE_RECOVERY_REVIEWED, false)
    val setupReminderAfter get() = preferences.getLong(KEY_SETUP_REMINDER_AFTER, 0L)
    val lightModeEnabled get() = preferences.getBoolean(KEY_LIGHT_MODE, false)
    val contactsPromptSkipped get() = preferences.getBoolean(KEY_CONTACTS_PROMPT_SKIPPED, false)
    val codesChangedAt get() = preferences.getLong(KEY_CODES_CHANGED_AT, 0L)
    val trustedHelpers get() = preferences.getString(KEY_TRUSTED_HELPERS, "").orEmpty()
    val recoveryContacts get() = RecoveryContacts(
        ownerName = preferences.getString(KEY_OWNER_NAME, "").orEmpty(),
        ownerPhone = preferences.getString(KEY_OWNER_PHONE, "").orEmpty(),
        contactOneName = preferences.getString(KEY_CONTACT_ONE_NAME, "").orEmpty(),
        contactOnePhone = preferences.getString(KEY_CONTACT_ONE_PHONE, "").orEmpty(),
        contactTwoName = preferences.getString(KEY_CONTACT_TWO_NAME, "").orEmpty(),
        contactTwoPhone = preferences.getString(KEY_CONTACT_TWO_PHONE, "").orEmpty(),
    )

    fun completeOnboarding() = preferences.edit().putBoolean(KEY_ONBOARDING_COMPLETE, true).apply()
    val fortifiedLockShieldEnabled get() = preferences.getBoolean(KEY_FORTIFIED_LOCK_SHIELD, false)
    val manufacturerPowerStatus get() = runCatching {
        ManufacturerPowerStatus.valueOf(preferences.getString(KEY_MANUFACTURER_POWER_STATUS, ManufacturerPowerStatus.UNKNOWN.name).orEmpty())
    }.getOrDefault(ManufacturerPowerStatus.UNKNOWN)
    val xiaomiFindDeviceVerified get() = preferences.getBoolean(KEY_XIAOMI_FIND_DEVICE, false)
    val xiaomiOfflineLockVerified get() = preferences.getBoolean(KEY_XIAOMI_OFFLINE_LOCK, false)
    val xiaomiOfflineFindingVerified get() = preferences.getBoolean(KEY_XIAOMI_OFFLINE_FINDING, false)
    val xiaomiRecoveryReviewed get() = preferences.getBoolean(KEY_XIAOMI_RECOVERY_REVIEWED, false)
    fun saveFortifiedLockShield(enabled: Boolean) = preferences.edit().putBoolean(KEY_FORTIFIED_LOCK_SHIELD, enabled).apply()
    fun saveManufacturerPowerStatus(status: ManufacturerPowerStatus) = preferences.edit().putString(KEY_MANUFACTURER_POWER_STATUS, status.name).apply()
    fun saveXiaomiRecovery(findDevice: Boolean, offlineLock: Boolean, offlineFinding: Boolean) = preferences.edit()
        .putBoolean(KEY_XIAOMI_FIND_DEVICE, findDevice)
        .putBoolean(KEY_XIAOMI_OFFLINE_LOCK, offlineLock)
        .putBoolean(KEY_XIAOMI_OFFLINE_FINDING, offlineFinding)
        .putBoolean(KEY_XIAOMI_RECOVERY_REVIEWED, true)
        .apply()
    fun saveAnonymousStatistics(enabled: Boolean) = preferences.edit().putBoolean(KEY_ANONYMOUS_STATISTICS, enabled).apply()
    fun saveDeviceCapabilityProfile(profileJson: String) = preferences.edit().putString(KEY_DEVICE_CAPABILITY_PROFILE, profileJson).apply()
    fun saveAdaptiveRecoveryReviewed(reviewed: Boolean) = preferences.edit().putBoolean(KEY_ADAPTIVE_RECOVERY_REVIEWED, reviewed).apply()
    fun snoozeSetupReminder() = preferences.edit().putLong(KEY_SETUP_REMINDER_AFTER, System.currentTimeMillis() + 24 * 60 * 60 * 1000L).apply()
    fun clearSetupReminder() = preferences.edit().remove(KEY_SETUP_REMINDER_AFTER).apply()
    fun saveLightMode(enabled: Boolean) = preferences.edit().putBoolean(KEY_LIGHT_MODE, enabled).apply()
    fun saveContactsPromptSkipped(skipped: Boolean) = preferences.edit().putBoolean(KEY_CONTACTS_PROMPT_SKIPPED, skipped).apply()
    fun saveTrustedHelpers(numbers: String) = preferences.edit().putString(KEY_TRUSTED_HELPERS, numbers.trim()).apply()
    fun saveRecoveryContacts(contacts: RecoveryContacts) {
        preferences.edit()
            .putString(KEY_OWNER_NAME, contacts.ownerName.trim())
            .putString(KEY_OWNER_PHONE, contacts.ownerPhone.trim())
            .putString(KEY_CONTACT_ONE_NAME, contacts.contactOneName.trim())
            .putString(KEY_CONTACT_ONE_PHONE, contacts.contactOnePhone.trim())
            .putString(KEY_CONTACT_TWO_NAME, contacts.contactTwoName.trim())
            .putString(KEY_CONTACT_TWO_PHONE, contacts.contactTwoPhone.trim())
            .apply()
    }
    fun saveMissingRingtone(uri: String?) = preferences.edit().putString(KEY_MISSING_RINGTONE, uri).apply()
    fun saveStolenSoundStyle(style: StolenSoundStyle) = preferences.edit().putString(KEY_STOLEN_SOUND, style.name).apply()
    fun saveContactDisclosure(disclosure: ContactDisclosure) = preferences.edit().putString(KEY_CONTACT_DISCLOSURE, disclosure.name).apply()
    fun saveGuardHealthSignature(signature: String) = preferences.edit().putString(KEY_GUARD_HEALTH, signature).apply()
    fun saveGuardians(guardians: List<Guardian>) {
        require(guardians.size <= 5)
        val array = JSONArray()
        guardians.forEach { guardian ->
            array.put(JSONObject().put("name", guardian.name.trim()).put("phone", guardian.phone.trim()).put("relationship", guardian.relationship.trim()).put("enabled", guardian.enabled))
        }
        preferences.edit().putString(KEY_GUARDIANS, array.toString()).apply()
    }

    fun guardianNameForSender(sender: String): String? {
        val normalized = normalizeSender(sender)
        val contacts = recoveryContacts
        return (guardians.filter(Guardian::enabled).map { it.name to it.phone } + listOf(
            contacts.ownerName to contacts.ownerPhone,
            contacts.contactOneName to contacts.contactOnePhone,
            contacts.contactTwoName to contacts.contactTwoPhone,
        )).firstOrNull { (_, number) -> normalizeSender(number).takeLast(8) == normalized.takeLast(8) }?.first?.takeIf(String::isNotBlank)
    }

    fun saveConfiguration(triggerCode: CharArray, stopPin: CharArray) {
        require(triggerCode.size == 4 && triggerCode.all(Char::isDigit))
        require(stopPin.size == 6 && stopPin.all(Char::isDigit))
        val triggerSalt = randomSalt()
        val stopSalt = randomSalt()
        preferences.edit()
            .remove(KEY_TRUSTED_SENDERS)
            .putString(KEY_TRIGGER_SALT, encode(triggerSalt))
            .putString(KEY_TRIGGER_HASH, encode(derive(triggerCode, triggerSalt)))
            .putString(KEY_STOP_SALT, encode(stopSalt))
            .putString(KEY_STOP_HASH, encode(derive(stopPin, stopSalt)))
            .putBoolean(KEY_ARMED, true)
            .putLong(KEY_CODES_CHANGED_AT, System.currentTimeMillis())
            .apply()
        triggerCode.fill('\u0000')
        stopPin.fill('\u0000')
    }

    fun setArmed(armed: Boolean) {
        check(isConfigured)
        preferences.edit().putBoolean(KEY_ARMED, armed).apply()
    }

    fun triggerCodeMatches(candidate: String) = verify(candidate.toCharArray(), KEY_TRIGGER_SALT, KEY_TRIGGER_HASH)
    fun stopPinMatches(candidate: CharArray) = verify(candidate, KEY_STOP_SALT, KEY_STOP_HASH)
    fun setRecoveryActive(active: Boolean, mode: RecoveryMode = recoveryMode, drill: Boolean = false) {
        preferences.edit()
            .putBoolean(KEY_RECOVERY_ACTIVE, active)
            .putString(KEY_RECOVERY_MODE, mode.name)
            .putBoolean(KEY_RECOVERY_DRILL, if (active) drill else false)
            .apply()
        // Mirror for direct boot: readable between power-off and first unlock.
        dpPreferences?.edit()
            ?.putBoolean(KEY_RECOVERY_ACTIVE, active)
            ?.putString(KEY_RECOVERY_MODE, mode.name)
            ?.putBoolean(KEY_RECOVERY_DRILL, if (active) drill else false)
            ?.apply()
    }

    private fun verify(candidate: CharArray, saltKey: String, hashKey: String): Boolean {
        return try {
            val salt = preferences.getString(saltKey, null)?.let(::decode) ?: return false
            val expected = preferences.getString(hashKey, null)?.let(::decode) ?: return false
            MessageDigest.isEqual(expected, derive(candidate, salt))
        } finally {
            candidate.fill('\u0000')
        }
    }

    private fun derive(value: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(value, salt, 120_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    private fun randomSalt() = ByteArray(16).also(SecureRandom()::nextBytes)
    private fun encode(value: ByteArray) = Base64.encodeToString(value, Base64.NO_WRAP)
    private fun decode(value: String) = Base64.decode(value, Base64.NO_WRAP)

    companion object {
        fun normalizeSender(sender: String) = sender.filter(Char::isDigit)
        private const val PREFS = "protection"
        private const val DP_PREFS = "protection_direct_boot"
        private const val KEY_TRUSTED_SENDERS = "trusted_senders"
        private const val KEY_TRIGGER_SALT = "trigger_salt"
        private const val KEY_TRIGGER_HASH = "trigger_hash"
        private const val KEY_STOP_SALT = "stop_salt"
        private const val KEY_STOP_HASH = "stop_hash"
        private const val KEY_ARMED = "armed"
        private const val KEY_RECOVERY_ACTIVE = "recovery_active"
        private const val KEY_RECOVERY_MODE = "recovery_mode"
        private const val KEY_RECOVERY_DRILL = "recovery_drill"
        private const val KEY_BOOT_PERSISTENCE = "boot_persistence"
        private const val KEY_MISSING_RINGTONE = "missing_ringtone"
        private const val KEY_STOLEN_SOUND = "stolen_sound"
        private const val KEY_CONTACT_DISCLOSURE = "contact_disclosure"
        private const val KEY_GUARD_HEALTH = "guard_health_signature"
        private const val KEY_GUARDIANS = "guardians"
        private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
        private const val KEY_FORTIFIED_LOCK_SHIELD = "fortified_lock_shield"
        private const val KEY_MANUFACTURER_POWER_STATUS = "manufacturer_power_status"
        private const val KEY_XIAOMI_FIND_DEVICE = "xiaomi_find_device"
        private const val KEY_XIAOMI_OFFLINE_LOCK = "xiaomi_offline_lock"
        private const val KEY_XIAOMI_OFFLINE_FINDING = "xiaomi_offline_finding"
        private const val KEY_XIAOMI_RECOVERY_REVIEWED = "xiaomi_recovery_reviewed"
        private const val KEY_TRUSTED_HELPERS = "trusted_helpers"
        private const val KEY_ANONYMOUS_STATISTICS = "anonymous_statistics"
        private const val KEY_DEVICE_CAPABILITY_PROFILE = "device_capability_profile"
        private const val KEY_ADAPTIVE_RECOVERY_REVIEWED = "adaptive_recovery_reviewed"
        private const val KEY_SETUP_REMINDER_AFTER = "setup_reminder_after"
        private const val KEY_LIGHT_MODE = "light_mode"
    private const val KEY_CONTACTS_PROMPT_SKIPPED = "contacts_prompt_skipped"
        private const val KEY_CODES_CHANGED_AT = "codes_changed_at"
        private const val KEY_OWNER_NAME = "owner_name"
        private const val KEY_OWNER_PHONE = "owner_phone"
        private const val KEY_CONTACT_ONE_NAME = "contact_one_name"
        private const val KEY_CONTACT_ONE_PHONE = "contact_one_phone"
        private const val KEY_CONTACT_TWO_NAME = "contact_two_name"
        private const val KEY_CONTACT_TWO_PHONE = "contact_two_phone"
    }
}
