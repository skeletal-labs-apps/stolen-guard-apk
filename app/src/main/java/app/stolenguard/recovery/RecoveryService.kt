package app.stolenguard.recovery

import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.ActivityOptions
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.AudioDeviceInfo
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.stolenguard.R
import app.stolenguard.admin.StolenGuardAdminReceiver
import app.stolenguard.data.ProtectionRepository
import app.stolenguard.data.RecoveryMode
import app.stolenguard.ui.RecoveryActivity
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin
import java.util.Locale

class RecoveryService : Service() {
    private lateinit var repository: ProtectionRepository
    private lateinit var audioManager: AudioManager
    private var audioTrack: AudioTrack? = null
    private var missingPlayer: MediaPlayer? = null
    private var textToSpeech: TextToSpeech? = null
    private var speechThread: Thread? = null
    private var previousAlarmVolume: Int? = null
    private var previousInterruptionFilter: Int? = null
    private var torchThread: Thread? = null
    private var volumeGuardThread: Thread? = null
    private val recoveryLaunchHandler = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    @Volatile private var lastRelockMs = 0L
    // True once the device was unlocked with a real credential (PIN/password/
    // pattern/biometric) during this recovery. A successful credential
    // unlock proves the owner — re-locking after it only strands them (they
    // unlock, we instantly lock again, and they can never reach the PIN pad
    // or the notification). After that point the guard still fights to bring
    // the recovery screen forward, but never locks the screen again. On
    // swipe-only (insecure) devices this stays false: anyone can "unlock",
    // so the re-lock stays armed against a thief.
    @Volatile private var ownerUnlocked = false
    private lateinit var wakeLock: PowerManager.WakeLock

    // While the alarm is active the recovery screen must stay triggered to the
    // front: any screen-on / unlock brings it up immediately (covers deep
    // battery-saver states where the screen was off), and the guard loop
    // relaunches it within seconds if the user navigates away. Both stop the
    // moment the Owner PIN deactivates recovery (running/repository flag).
    private val screenOnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_SCREEN_ON && intent?.action != Intent.ACTION_USER_PRESENT) return
            if (intent.action == Intent.ACTION_USER_PRESENT) {
                val secure = runCatching {
                    getSystemService(KeyguardManager::class.java).isDeviceSecure
                }.getOrDefault(false)
                if (secure) ownerUnlocked = true
            }
            if (running && repository.isRecoveryActive && RecoveryActivity.shouldRelaunchToFront()) {
                runCatching(::bringRecoveryToFront)
            }
        }
    }
    private val frontGuard = object : Runnable {
        override fun run() {
            if (running && repository.isRecoveryActive && RecoveryActivity.shouldRelaunchToFront()) {
                // STOLEN escape recovery: this branch only runs while the
                // recovery screen is NOT in the foreground. Re-lock the
                // device so the showWhenLocked recovery screen is what
                // displays over the keyguard — but at most once per cool-down,
                // only while the screen is on, and never after the owner has
                // unlocked with their credential (see ownerUnlocked). Locking
                // every 2 seconds blinked the screen on/off and stranded the
                // owner; locking right after their own unlock strands them
                // just as completely. The one-time lock at trigger time plus
                // this cool-down re-lock keeps a thief out without fighting
                // the owner.
                if (repository.recoveryMode == RecoveryMode.STOLEN && !ownerUnlocked) {
                    val now = SystemClock.uptimeMillis()
                    val screenOn = getSystemService(PowerManager::class.java).isInteractive
                    if (screenOn && now - lastRelockMs >= RELOCK_COOLDOWN_MS) {
                        lastRelockMs = now
                        runCatching(::lockScreenIfAuthorized)
                    }
                }
                runCatching(::bringRecoveryToFront)
            }
            if (running) recoveryLaunchHandler.postDelayed(this, FRONT_GUARD_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = ProtectionRepository(this)
        audioManager = getSystemService(AudioManager::class.java)
        val power = getSystemService(PowerManager::class.java) as PowerManager
        wakeLock = power.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "$packageName:recovery-cpu",
        )
        createNotificationChannel()
        requestBatteryExemption()
        runCatching {
            ContextCompat.registerReceiver(
                this, screenOnReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopRecovery()
            return START_NOT_STICKY
        }
        if (!repository.isRecoveryActive) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) startRecovery()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOnReceiver) }
        stopOutputs()
        super.onDestroy()
    }

    private fun startRecovery() {
        running = true
        ownerUnlocked = false
        lastRelockMs = 0L
        runCatching { wakeLock.acquire() }
        startForeground(NOTIFICATION_ID, buildNotification())
        runCatching {
            previousAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        }
        startVolumeGuard()
        overrideDoNotDisturbIfAuthorized()
        when (repository.recoveryMode) {
            RecoveryMode.MISSING -> runCatching(::startMissingRingtone)
            RecoveryMode.STOLEN -> {
                runCatching(::startSiren)
                runCatching(::startSpokenRecovery)
            }
        }
        runCatching { vibrator().vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 250, 700, 500), 0)) }
        runCatching(::startTorchFlashing)
        runCatching { RecoveryConnectivity(this).attempt() }
        scheduleRecoveryScreenLaunches()
        recoveryLaunchHandler.removeCallbacks(frontGuard)
        recoveryLaunchHandler.postDelayed(frontGuard, FRONT_GUARD_INTERVAL_MS)
        if (repository.recoveryMode == RecoveryMode.STOLEN) {
            Handler(Looper.getMainLooper()).postDelayed({ runCatching(::lockScreenIfAuthorized) }, 1_200)
        }
    }

    private fun stopRecovery() {
        repository.setRecoveryActive(false)
        stopOutputs()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopOutputs() {
        running = false
        runCatching { if (wakeLock.isHeld) wakeLock.release() }
        recoveryLaunchHandler.removeCallbacksAndMessages(null)
        audioTrack?.runCatching { stop() }
        audioTrack?.release()
        audioTrack = null
        missingPlayer?.runCatching { stop() }
        missingPlayer?.release()
        missingPlayer = null
        speechThread?.interrupt()
        speechThread = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        runCatching { vibrator().cancel() }
        torchThread?.interrupt()
        torchThread = null
        volumeGuardThread?.interrupt()
        volumeGuardThread = null
        setTorch(false)
        previousAlarmVolume?.let { previous -> runCatching { audioManager.setStreamVolume(AudioManager.STREAM_ALARM, previous, 0) } }
        previousAlarmVolume = null
        previousInterruptionFilter?.let { previous ->
            runCatching { getSystemService(NotificationManager::class.java).setInterruptionFilter(previous) }
        }
        previousInterruptionFilter = null
    }

    private fun startVolumeGuard() {
        volumeGuardThread = thread(name = "recovery-volume-guard") {
            while (running && !Thread.currentThread().isInterrupted) {
                runCatching {
                    audioManager.setStreamVolume(
                        AudioManager.STREAM_ALARM,
                        audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM),
                        0,
                    )
                }
                try { Thread.sleep(200) } catch (_: InterruptedException) { break }
            }
        }
    }

    private fun startSiren() {
        val sampleRate = 22_050
        val samples = ShortArray(sampleRate * 2) { index ->
            val second = index.toDouble() / sampleRate
            val frequency = if ((index / (sampleRate / 2)) % 2 == 0) 880.0 else 660.0
            (sin(2.0 * PI * frequency * second) * Short.MAX_VALUE * 0.72).toInt().toShort()
        }
        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build().also {
                builtInSpeaker()?.let(it::setPreferredDevice)
                it.write(samples, 0, samples.size)
                it.setLoopPoints(0, samples.size, -1)
                it.play()
            }
    }

    private fun startMissingRingtone() {
        val selected = repository.missingRingtoneUri?.let(Uri::parse)
        val uri = selected
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        missingPlayer = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            setDataSource(this@RecoveryService, uri)
            isLooping = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) builtInSpeaker()?.let(::setPreferredDevice)
            prepare()
            start()
        }
    }

    private fun startSpokenRecovery() {
        textToSpeech = TextToSpeech(this) { status ->
            if (status != TextToSpeech.SUCCESS || !running) return@TextToSpeech
            textToSpeech?.language = Locale.getDefault()
            textToSpeech?.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            speechThread = thread(name = "recovery-spoken-message") {
                while (running && !Thread.currentThread().isInterrupted) {
                    textToSpeech?.speak(
                        "This phone is lost. Please contact the owner shown on screen.",
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        "stolen-guard-recovery",
                    )
                    try { Thread.sleep(7_000) } catch (_: InterruptedException) { break }
                }
            }
        }
    }

    private fun startTorchFlashing() {
        torchThread = thread(name = "recovery-torch") {
            var enabled = false
            while (running && !Thread.currentThread().isInterrupted) {
                enabled = !enabled
                setTorch(enabled)
                val pulse = if (repository.recoveryMode == RecoveryMode.MISSING) 900L else 450L
                try { Thread.sleep(pulse) } catch (_: InterruptedException) { break }
            }
            setTorch(false)
        }
    }

    private fun lockScreenIfAuthorized() {
        val manager = getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(this, StolenGuardAdminReceiver::class.java)
        if (manager.isAdminActive(admin)) runCatching { manager.lockNow() }
    }

    private fun bringRecoveryToFront() {
        // Move the existing recovery task forward first (no new activity
        // start, so no background-activity-start restriction applies). The
        // app owns several tasks (main shell, recovery); moving the wrong
        // one forward leaves the launcher/main screen up and the owner
        // stranded after repeated Home presses — so pick the task whose
        // base activity actually is RecoveryActivity. Then the wake +
        // full-screen-intent path covers a missing/finished task and a
        // locked or dark screen.
        runCatching {
            val tasks = getSystemService(ActivityManager::class.java)?.appTasks.orEmpty()
            val recoveryTask = tasks.firstOrNull { task ->
                runCatching { task.taskInfo.baseActivity?.className?.endsWith(".RecoveryActivity") == true }
                    .getOrDefault(false)
            } ?: tasks.firstOrNull()
            recoveryTask?.moveToFront()
        }
        wakeAndShowRecovery()
    }

    @Suppress("DEPRECATION")
    private fun wakeAndShowRecovery() {
        val power = getSystemService(PowerManager::class.java)
        power.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "$packageName:recovery-screen",
        ).acquire(5_000)
        runCatching { startActivity(recoveryActivityIntent()) }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = ActivityOptions.makeBasic().apply {
                    pendingIntentBackgroundActivityStartMode = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                }
                recoveryPendingIntent().send(this, 0, null, null, null, null, options.toBundle())
            } else {
                recoveryPendingIntent().send()
            }
        }
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    private fun scheduleRecoveryScreenLaunches() {
        listOf(0L, 700L, 1_800L, 4_000L, 8_000L).forEach { delay ->
            recoveryLaunchHandler.postDelayed({
                if (running && repository.isRecoveryActive) runCatching(::bringRecoveryToFront)
            }, delay)
        }
    }

    private fun overrideDoNotDisturbIfAuthorized() {
        val manager = getSystemService(NotificationManager::class.java)
        if (!manager.isNotificationPolicyAccessGranted) return
        previousInterruptionFilter = manager.currentInterruptionFilter
        runCatching { manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL) }
    }

    private fun setTorch(enabled: Boolean) {
        runCatching {
            val manager = getSystemService(CameraManager::class.java)
            val cameraId = manager.cameraIdList.firstOrNull() ?: return
            manager.setTorchMode(cameraId, enabled)
        }
                runCatching {
                    builtInSpeaker()?.let { speaker ->
                        audioTrack?.setPreferredDevice(speaker)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) missingPlayer?.setPreferredDevice(speaker)
                    }
                }
    }

    private fun builtInSpeaker(): AudioDeviceInfo? = audioManager
        .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }

    private fun vibrator(): Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(VIBRATOR_SERVICE) as Vibrator
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle(if (repository.recoveryMode == RecoveryMode.MISSING) "Missing-phone search active" else "Stolen-phone recovery active")
        .setContentText("Open Stolen Guard and enter your Owner PIN")
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setOngoing(true)
        .setFullScreenIntent(recoveryPendingIntent(), true)
        .setContentIntent(recoveryPendingIntent())
        .build()

    private fun recoveryPendingIntent() = PendingIntent.getActivity(
        this, 0,
        recoveryActivityIntent(),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun recoveryActivityIntent() = Intent(this, RecoveryActivity::class.java).addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
    )

    private fun createNotificationChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.recovery_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Shown only while stolen-phone recovery is active"
                setSound(null, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
    }

    private fun requestBatteryExemption() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(PowerManager::class.java) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                runCatching { startActivity(intent) }
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "active_recovery"
        private const val NOTIFICATION_ID = 7341
        private const val ACTION_START = "app.stolenguard.action.START_RECOVERY"
        private const val ACTION_STOP = "app.stolenguard.action.STOP_RECOVERY"
        private const val FRONT_GUARD_INTERVAL_MS = 2_000L
        private const val RELOCK_COOLDOWN_MS = 8_000L
        fun startIntent(context: Context) = Intent(context, RecoveryService::class.java).setAction(ACTION_START)
        fun stopIntent(context: Context) = Intent(context, RecoveryService::class.java).setAction(ACTION_STOP)
    }
}
