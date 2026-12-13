package app.stolenguard.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.ActivityOptions
import android.app.PendingIntent
import android.os.Build
import android.provider.Telephony
import android.util.Log
import androidx.core.content.ContextCompat
import app.stolenguard.data.ProtectionRepository
import app.stolenguard.data.RecoveryMode
import app.stolenguard.data.EventClass
import app.stolenguard.data.RecoveryEvent
import app.stolenguard.data.RecoveryEventStore
import app.stolenguard.recovery.RecoveryService
import app.stolenguard.ui.RecoveryActivity
import app.stolenguard.trigger.TriggerDecision
import app.stolenguard.trigger.TriggerRateLimiter
import app.stolenguard.trigger.TriggerValidator

class SmsTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val repository = ProtectionRepository(context)
        // Diagnostics: decision path only — never the sender number or message body.
        Log.i(TAG, "SMS received armed=${repository.isArmed} recoveryActive=${repository.isRecoveryActive}")

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isEmpty()) return
        val sender = messages.first().originatingAddress ?: return
        val body = messages.filter { it.originatingAddress == sender }
            .joinToString(separator = "") { it.messageBody.orEmpty() }

        // Last-hope rescue: if anything goes wrong with the deactivation
        // screen (bug, OEM quirk, wedged service), a guardian/backup number
        // can stop everything by text — "STOP <Owner PIN>" — with no screen
        // needed. Sender must be a known guardian/contact and the PIN must
        // match; wrong tries are rate-limited like trigger attempts.
        if (repository.isRecoveryActive && handleRescueStop(context, repository, sender, body)) return

        if (!repository.isArmed || repository.isRecoveryActive) {
            Log.i(TAG, "SMS ignored before parsing (not armed or already recovering)")
            return
        }

        val normalizedSender = ProtectionRepository.normalizeSender(sender)
        val limiter = TriggerRateLimiter(context)
        val codedShape = Regex("^\\s*(STOLEN|MISSING)\\s+[0-9]{4}\\s*$", RegexOption.IGNORE_CASE).matches(body)
        val decision = TriggerValidator { code ->
            limiter.mayTry(normalizedSender) && repository.triggerCodeMatches(code)
        }.evaluate(sender, body)

        if (decision == TriggerDecision.Ignore) {
            Log.i(TAG, "SMS ignored codedShape=$codedShape rateLimited=${!limiter.mayTry(normalizedSender)}")
            if (codedShape) {
                // Visible in the Activity tab so an owner can see texts are
                // arriving but not matching — sender/body are never stored.
                val detail = if (limiter.mayTry(normalizedSender))
                    "A text in the right format arrived, but its code did not match."
                else
                    "A text in the right format arrived, but too many wrong tries blocked it for a while."
                RecoveryEventStore(context).record(RecoveryEvent(EventClass.REAL, "Text message ignored", detail))
            }
            if (codedShape && limiter.mayTry(normalizedSender)) limiter.recordFailure(normalizedSender)
            return
        }
        limiter.clear(normalizedSender)
        val mode = if (decision == TriggerDecision.ActivateMissing) RecoveryMode.MISSING else RecoveryMode.STOLEN
        repository.setRecoveryActive(true, mode)
        val source = repository.guardianNameForSender(sender)?.let { "Started by $it" } ?: "Started by an unrecognized sender"
        RecoveryEventStore(context).record(RecoveryEvent(EventClass.REAL, "${mode.name} response started", source))
        runCatching {
            val recoveryIntent = Intent(context, RecoveryActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                )
            context.startActivity(recoveryIntent)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = ActivityOptions.makeBasic().apply {
                    pendingIntentBackgroundActivityStartMode = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                }
                PendingIntent.getActivity(
                    context,
                    7341,
                    recoveryIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ).send(context, 0, null, null, null, null, options.toBundle())
            }
        }
        Log.i(TAG, "SMS trigger accepted mode=$mode")
        ContextCompat.startForegroundService(context, RecoveryService.startIntent(context))
    }

    // Returns true when the text had rescue shape (STOP/RESET + 6 digits),
    // whether or not it was authorized — such texts are never triggers.
    private fun handleRescueStop(
        context: android.content.Context,
        repository: ProtectionRepository,
        sender: String,
        body: String,
    ): Boolean {
        val match = RESCUE_CODE.matchEntire(body.trim()) ?: return false
        val guardian = repository.guardianNameForSender(sender)
        if (guardian == null) {
            Log.i(TAG, "rescue-shaped text from unrecognized sender ignored")
            return true
        }
        val limiter = TriggerRateLimiter(context)
        val key = "rescue:${ProtectionRepository.normalizeSender(sender)}"
        if (!limiter.mayTry(key)) {
            Log.i(TAG, "rescue stop rate-limited")
            return true
        }
        if (repository.stopPinMatches(match.groupValues[2].toCharArray())) {
            limiter.clear(key)
            repository.setRecoveryActive(false)
            runCatching { context.stopService(Intent(context, RecoveryService::class.java)) }
            RecoveryEventStore(context).record(
                RecoveryEvent(EventClass.REAL, "Rescue stop by text", "Stopped by $guardian")
            )
            Log.i(TAG, "rescue stop accepted")
        } else {
            limiter.recordFailure(key)
            RecoveryEventStore(context).record(
                RecoveryEvent(EventClass.REAL, "Rescue stop failed", "Wrong PIN in a rescue text from $guardian")
            )
            Log.i(TAG, "rescue stop wrong PIN")
        }
        return true
    }

    private companion object {
        const val TAG = "SmsTrigger"
        val RESCUE_CODE = Regex("^(STOP|RESET)\\s+([0-9]{6})$", RegexOption.IGNORE_CASE)
    }
}
