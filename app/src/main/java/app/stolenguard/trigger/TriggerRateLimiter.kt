package app.stolenguard.trigger

import android.content.Context
import java.security.MessageDigest

class TriggerRateLimiter(context: Context) {
    private val preferences = context.getSharedPreferences("trigger_rate_limit", Context.MODE_PRIVATE)
    fun mayTry(sender: String, now: Long = System.currentTimeMillis()) =
        now >= preferences.getLong("${senderKey(sender)}_blocked_until", 0L)

    fun recordFailure(sender: String, now: Long = System.currentTimeMillis()) {
        val key = senderKey(sender)
        val start = preferences.getLong("${key}_window_start", 0L)
        val inWindow = now - start <= 15 * 60 * 1000L
        val failures = if (inWindow) preferences.getInt("${key}_failures", 0) + 1 else 1
        val editor = preferences.edit()
            .putLong("${key}_window_start", if (inWindow) start else now)
            .putInt("${key}_failures", failures)
        if (failures >= 5) editor
            .putLong("${key}_blocked_until", now + 60 * 60 * 1000L)
            .putInt("${key}_failures", 0)
        editor.apply()
    }

    fun clear(sender: String) {
        val key = senderKey(sender)
        preferences.edit()
            .remove("${key}_window_start")
            .remove("${key}_failures")
            .remove("${key}_blocked_until")
            .apply()
    }

    private fun senderKey(sender: String): String = MessageDigest.getInstance("SHA-256")
        .digest(sender.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
        .take(24)
}
