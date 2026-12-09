package app.stolenguard.recovery

import android.content.Context

class StopAttemptLimiter(context: Context) {
    private val preferences = context.getSharedPreferences("stop_attempt_limit", Context.MODE_PRIVATE)

    fun secondsRemaining(now: Long = System.currentTimeMillis()): Long =
        ((preferences.getLong("blocked_until", 0L) - now).coerceAtLeast(0L) + 999L) / 1000L

    fun recordFailure(now: Long = System.currentTimeMillis()) {
        val windowStart = preferences.getLong("window_start", 0L)
        val inWindow = now - windowStart <= 10 * 60 * 1000L
        val failures = if (inWindow) preferences.getInt("failures", 0) + 1 else 1
        val editor = preferences.edit()
            .putLong("window_start", if (inWindow) windowStart else now)
            .putInt("failures", failures)
        if (failures >= 5) editor.putLong("blocked_until", now + 60_000L).putInt("failures", 0)
        editor.apply()
    }

    fun clear() = preferences.edit().clear().apply()
}
