package app.stolenguard.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class EventClass { REAL, DRILL, SAFEGUARD }

data class RecoveryEvent(
    val eventClass: EventClass,
    val title: String,
    val detail: String,
    val timestamp: Long = System.currentTimeMillis(),
)

class RecoveryEventStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun record(event: RecoveryEvent) {
        val updated = JSONArray()
        updated.put(event.toJson())
        val current = readArray()
        for (index in 0 until minOf(current.length(), MAX_EVENTS - 1)) updated.put(current.getJSONObject(index))
        preferences.edit().putString(KEY_EVENTS, updated.toString()).apply()
    }

    fun events(): List<RecoveryEvent> {
        val array = readArray()
        return buildList {
            for (index in 0 until array.length()) runCatching { add(array.getJSONObject(index).toEvent()) }
        }
    }

    private fun readArray() = runCatching { JSONArray(preferences.getString(KEY_EVENTS, "[]")) }.getOrDefault(JSONArray())
    private fun RecoveryEvent.toJson() = JSONObject()
        .put("class", eventClass.name).put("title", title).put("detail", detail).put("time", timestamp)
    private fun JSONObject.toEvent() = RecoveryEvent(
        EventClass.valueOf(getString("class")), getString("title"), getString("detail"), getLong("time"),
    )

    private companion object {
        const val PREFS = "recovery_events"
        const val KEY_EVENTS = "events"
        const val MAX_EVENTS = 100
    }
}
