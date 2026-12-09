package app.stolenguard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator

val LuxuryEase = PathInterpolator(0.16f, 1f, 0.3f, 1f)

fun Context.motionDuration(normal: Long): Long {
    val scale = runCatching {
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
    return if (scale == 0f) 0L else normal
}

fun View.animateSmoothReveal(durationMs: Long = 280L) {
    val dur = context.motionDuration(durationMs)
    if (dur == 0L) {
        alpha = 1f
        translationY = 0f
        return
    }
    val offset = 14f * resources.displayMetrics.density
    animate().cancel()
    alpha = 0f
    translationY = offset
    animate()
        .alpha(1f)
        .translationY(0f)
        .setDuration(dur)
        .setInterpolator(LuxuryEase)
        .start()
}

@SuppressLint("ClickableViewAccessibility")
fun View.enableTactilePress() {
    setOnTouchListener { v, event ->
        val dur = v.context.motionDuration(120L)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (dur > 0L) {
                    v.animate().scaleX(0.975f).scaleY(0.975f).setDuration(dur).setInterpolator(LuxuryEase).start()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dur > 0L) {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(dur).setInterpolator(LuxuryEase).start()
                } else {
                    v.scaleX = 1f
                    v.scaleY = 1f
                }
            }
        }
        false
    }
}
