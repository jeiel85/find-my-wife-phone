package io.github.jeiel85.findmywifephone.ring

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.ServiceCompat
import io.github.jeiel85.findmywifephone.R
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.core.Msg
import io.github.jeiel85.findmywifephone.core.RingState
import io.github.jeiel85.findmywifephone.data.Direction
import io.github.jeiel85.findmywifephone.data.Settings
import io.github.jeiel85.findmywifephone.nearby.BeaconAdvertiser
import io.github.jeiel85.findmywifephone.ui.Notifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the alert screen shows while a ring request is in progress. */
data class RingUi(
    val reqId: String, val peerName: String, val ringing: Boolean, val secondsLeft: Int, val test: Boolean = false,
    /** Before the sound: what the phone does meanwhile, and how long that takes altogether ([Lead]). */
    val step: LeadStep = LeadStep.QUIET, val leadSec: Int = RingService.COUNTDOWN_SEC,
)

/**
 * Receiver side of "찾아줘": at least [COUNTDOWN_SEC] seconds without sound in which the owner can
 * decline, while the flash blinks and then the phone vibrates as chosen in settings ([Lead]); then it
 * rings on the alarm stream for the chosen length or until "찾았어요".
 * [test] goes through the same steps without a requester, [TEST_STEP_SEC] seconds each and [TEST_SEC]
 * of sound (설정 → 내 폰 울려 보기).
 */
class RingService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private var peerId = ""
    private var player: MediaPlayer? = null
    /** The system alarm sound, used only when our own sound cannot be played. */
    private var fallbackTone: Ringtone? = null
    private var maxVolume = 0
    private var ticks = 0
    private var lead = Lead(0, 0, COUNTDOWN_SEC)
    private var flash: Flash? = null
    private var awake: PowerManager.WakeLock? = null
    private var beacon: BeaconAdvertiser? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Hub.init(this)
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> begin(intent)
            ACTION_TEST -> beginTest()
            ACTION_DECLINE -> finish(RingState.DECLINED)
            ACTION_FOUND -> finish(RingState.FOUND)
            else -> if (_ui.value == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun begin(intent: Intent) {
        val reqId = intent.getStringExtra(EXTRA_REQ) ?: return stopSelf()
        val from = intent.getStringExtra(EXTRA_PEER) ?: return stopSelf()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
        if (Hub.store.wasCancelled(reqId)) {
            // The cancel was handled after Hub let this ring through but before it got here.
            Log.i(TAG, "ring $reqId skipped: cancelled before the countdown started")
            Hub.history.update(reqId, Direction.IN, RingState.STOPPED.wire)
            if (_ui.value == null) {
                // startForegroundService() must be answered by startForeground() even when nothing rings.
                runCatching {
                    ServiceCompat.startForeground(this, Notifier.ID_RING, Notifier.ringSkipped(this),
                        if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)
                }
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            return
        }
        if (_ui.value != null) {
            // Already handling one; the second requester learns it is busy.
            Hub.reply(from, Msg.RingUpdate(reqId, RingState.BUSY, Hub.myStatus()))
            Hub.history.update(reqId, Direction.IN, RingState.BUSY.wire)
            return
        }
        peerId = from
        lead = leadOf(this, Hub.store.settings.value)
        val ui = RingUi(reqId, name, ringing = false, secondsLeft = lead.total, step = lead.step(lead.total), leadSec = lead.total)
        _ui.value = ui
        val notification = Notifier.ringCountdown(this, ui)
        try {
            ServiceCompat.startForeground(this, Notifier.ID_RING, notification,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)
        } catch (e: Exception) {
            // Background start refused (e.g. FCM delivered as normal priority): ring is impossible.
            Log.e(TAG, "cannot start foreground", e)
            _ui.value = null
            Hub.reply(from, Msg.RingUpdate(reqId, RingState.ERROR, Hub.myStatus()))
            Hub.history.update(reqId, Direction.IN, RingState.ERROR.wire)
            stopSelf()
            return
        }
        Hub.reply(from, Msg.RingUpdate(reqId, RingState.COUNTDOWN, Hub.myStatus()))
        Hub.history.update(reqId, Direction.IN, RingState.COUNTDOWN.wire)
        startCountdown(ui)
    }

    private fun startCountdown(ui: RingUi) {
        // Nothing plays yet, so nothing else keeps the phone awake once the screen goes dark again.
        awake = runCatching {
            getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ponerdi:lead")
                .apply { acquire((lead.total + 10) * 1000L) }
        }.onFailure { Log.w(TAG, "no wake lock; the sound may come late", it) }.getOrNull()
        if (lead.flashes) flash = Flash(this).also { it.blink() }
        if (ui.step == LeadStep.VIBRATE) vibrate(LEAD_BUZZ)
        main.postDelayed(::countdownTick, 1000)
    }

    private fun beginTest() {
        if (_ui.value != null) return
        peerId = ""
        // The chosen steps in short, then the sound.
        lead = leadOf(this, Hub.store.settings.value).let { real ->
            Lead(if (real.flashes) TEST_STEP_SEC else 0, if (real.vibrates) TEST_STEP_SEC else 0, least = 0)
        }
        val silent = lead.total > 0
        val ui = RingUi(TEST_REQ, "", ringing = !silent, secondsLeft = if (silent) lead.total else TEST_SEC, test = true,
            step = lead.step(lead.total), leadSec = lead.total)
        _ui.value = ui
        try {
            ServiceCompat.startForeground(this, Notifier.ID_RING, if (silent) Notifier.ringCountdown(this, ui) else Notifier.ringing(this, ui),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)
        } catch (e: Exception) {
            Log.e(TAG, "cannot start foreground for test", e)
            _ui.value = null
            stopSelf()
            return
        }
        if (silent) startCountdown(ui) else startRinging()
    }

    /** The Bluetooth stack refused the beacon after it started: say so, so the requester's gauge stops waiting. */
    private fun onBeaconFailed() {
        if (beacon == null || peerId.isEmpty()) return
        beaconState = false
        Hub.reply(peerId, Msg.Status(Hub.myStatus()), ttlSec = 120)
    }

    private fun countdownTick() {
        val ui = _ui.value ?: return
        if (ui.ringing) return
        val left = ui.secondsLeft - 1
        if (left <= 0) {
            startRinging()
        } else {
            val step = lead.step(left)
            if (step == LeadStep.VIBRATE && ui.step != step) vibrate(LEAD_BUZZ)
            _ui.value = ui.copy(secondsLeft = left, step = step)
            Notifier.update(this, Notifier.ID_RING, Notifier.ringCountdown(this, _ui.value!!))
            main.postDelayed(::countdownTick, 1000)
        }
    }

    private fun startRinging() {
        val ui = _ui.value ?: return
        val settings = Hub.store.settings.value
        _ui.value = ui.copy(ringing = true, secondsLeft = if (ui.test) TEST_SEC else settings.ringSeconds, step = LeadStep.QUIET)
        maxVolume = SoundState.raise(this)
        SoundState.setAlarmVolume(this, (maxVolume * 0.6f).toInt().coerceAtLeast(1))
        player = playOwnSound()
        if (player == null && !playFallbackTone()) return soundFailed()
        // From here on only what was chosen to go with the sound goes on.
        if (settings.ringVibrate) vibrate(RING_BUZZ) else vibrator(this)?.cancel()
        if (settings.ringFlash) (flash ?: Flash(this).also { flash = it }).hold()
        else { flash?.stop(); flash = null }
        letSleep()
        if (!ui.test) {
            // Lets the requester's phone show how close this one is (nearby gauge).
            beaconState = Hub.store.peer(peerId)?.let { p ->
                BeaconAdvertiser(this, p.pairKey, onFailed = ::onBeaconFailed).also { beacon = it }.start()
            } ?: false
        }
        Notifier.update(this, Notifier.ID_RING, Notifier.ringing(this, _ui.value!!))
        if (!ui.test) {
            Hub.reply(peerId, Msg.RingUpdate(ui.reqId, RingState.RINGING, Hub.myStatus()))
            Hub.history.update(ui.reqId, Direction.IN, RingState.RINGING.wire)
        }
        ticks = 0
        main.postDelayed(::ringTick, 1000)
    }

    private fun ringTick() {
        val ui = _ui.value ?: return
        ticks++
        // Gentle start, then full volume after a few seconds.
        if (ticks <= 4) SoundState.setAlarmVolume(this, (maxVolume * (0.6f + 0.1f * ticks)).toInt().coerceAtMost(maxVolume))
        val left = ui.secondsLeft - 1
        if (left <= 0) return finish(RingState.TIMEOUT)
        _ui.value = ui.copy(secondsLeft = left)
        main.postDelayed(::ringTick, 1000)
    }

    private val alarmAudio: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** Our own looping sound; null when it cannot be played. Errors during playback switch to [playFallbackTone]. */
    private fun playOwnSound(): MediaPlayer? {
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(alarmAudio)
            resources.openRawResourceFd(R.raw.findme).use { afd -> mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length) }
            mp.isLooping = true
            mp.setOnErrorListener { _, what, extra ->
                Log.e(TAG, "playback error $what/$extra")
                main.post(::onPlaybackError)
                true
            }
            mp.prepare()
            mp.start()
            mp
        } catch (e: Exception) {
            Log.e(TAG, "playback failed", e)
            mp.release()
            null
        }
    }

    /**
     * The phone's own alarm (or ringtone/notification) sound on the alarm stream; false when none is set.
     * A sound set to "없음" has no URI, and play() can still return without playing anything, so
     * [checkFallbackPlaying] confirms it a moment later and ends the ring as an error if it is silent.
     */
    private fun playFallbackTone(): Boolean {
        val tone = try {
            val uri = listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION)
                .firstNotNullOfOrNull { RingtoneManager.getActualDefaultRingtoneUri(this, it) }
                ?: return false.also { Log.e(TAG, "no system sound to fall back to") }
            RingtoneManager.getRingtone(this, uri)?.apply {
                audioAttributes = alarmAudio
                isLooping = true
                play()
            }
        } catch (e: Exception) {
            Log.e(TAG, "fallback alarm sound failed", e)
            null
        }
        fallbackTone = tone
        if (tone == null) return false
        Log.w(TAG, "ringing with the system sound instead of our own")
        main.postDelayed(::checkFallbackPlaying, FALLBACK_CHECK_MS)
        return true
    }

    private fun checkFallbackPlaying() {
        val tone = fallbackTone ?: return
        if (_ui.value?.ringing != true || player != null) return
        if (!tone.isPlaying) soundFailed()
    }

    private fun onPlaybackError() {
        if (_ui.value?.ringing != true) return
        player?.runCatching { release() }
        player = null
        if (fallbackTone == null && !playFallbackTone()) soundFailed()
    }

    /** No sound at all: say so instead of reporting "울리는 중" for a silent phone. */
    private fun soundFailed() {
        Log.e(TAG, "no sound could be played; ending the ring")
        Notifier.ringSoundFailed(this)
        finish(RingState.ERROR)
    }

    private fun letSleep() {
        awake?.runCatching { if (isHeld) release() }
        awake = null
    }

    private fun vibrate(pattern: LongArray) {
        val v = vibrator(this) ?: return
        val effect = VibrationEffect.createWaveform(pattern, 0)
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private fun finish(state: RingState) {
        val ui = _ui.value ?: return stopSelf()
        main.removeCallbacksAndMessages(null)
        player?.runCatching { stop(); release() }
        player = null
        fallbackTone?.runCatching { stop() }
        fallbackTone = null
        vibrator(this)?.cancel()
        flash?.stop()
        flash = null
        letSleep()
        beacon?.stop()
        beacon = null
        beaconState = null
        SoundState.restore(this)
        _ui.value = null
        if (!ui.test) {
            if (state != RingState.STOPPED) Hub.reply(peerId, Msg.RingUpdate(ui.reqId, state, Hub.myStatus()))
            Hub.history.update(ui.reqId, Direction.IN, state.wire)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (_ui.value != null) finish(RingState.ERROR)
        instance = null
        super.onDestroy()
    }

    @RequiresApi(31)
    private object VibratorS {
        fun default(context: Context): Vibrator? = context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    }

    companion object {
        private const val TAG = "RingService"
        const val COUNTDOWN_SEC = 10
        const val TEST_SEC = 5
        /** In the test, each step before the sound. */
        const val TEST_STEP_SEC = 3
        /** With the sound: one long buzz after another. */
        private val RING_BUZZ = longArrayOf(0, 600, 400)
        /** Before it: two short ones and a rest, like the flash. */
        private val LEAD_BUZZ = longArrayOf(0, 300, 150, 300, 1_250)
        /** How long the system sound gets to start (it may play through a remote player) before we call it silent. */
        private const val FALLBACK_CHECK_MS = 1500L
        private const val TEST_REQ = "local-test"
        const val ACTION_START = "fmwp.ring.START"
        const val ACTION_TEST = "fmwp.ring.TEST"
        const val ACTION_DECLINE = "fmwp.ring.DECLINE"
        const val ACTION_FOUND = "fmwp.ring.FOUND"
        private const val EXTRA_REQ = "req"
        private const val EXTRA_PEER = "peer"
        private const val EXTRA_NAME = "name"

        /** VibratorManager exists from Android 12; on 10–11 merely referencing it throws NoClassDefFoundError. */
        private fun vibrator(context: Context): Vibrator? =
            if (Build.VERSION.SDK_INT >= 31) VibratorS.default(context) else context.getSystemService(Vibrator::class.java)

        fun canVibrate(context: Context) = vibrator(context)?.hasVibrator() == true

        /** The steps before the sound on this phone: what it has no light or motor for is left out. */
        fun leadOf(context: Context, s: Settings) = Lead(
            flash = if (Flash.exists(context)) s.leadFlashSec else 0,
            vibrate = if (canVibrate(context)) s.leadVibrateSec else 0,
            least = COUNTDOWN_SEC,
        )

        private val _ui = MutableStateFlow<RingUi?>(null)
        val ui: StateFlow<RingUi?> = _ui.asStateFlow()
        private var instance: RingService? = null
        val isActive get() = _ui.value != null

        /** Reported in [io.github.jeiel85.findmywifephone.core.PeerStatus.beacon] while ringing. */
        @Volatile var beaconState: Boolean? = null
            private set

        fun start(context: Context, peerId: String, peerName: String, reqId: String) {
            val intent = Intent(context, RingService::class.java).setAction(ACTION_START)
                .putExtra(EXTRA_REQ, reqId).putExtra(EXTRA_PEER, peerId).putExtra(EXTRA_NAME, peerName)
            try {
                context.startForegroundService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "startForegroundService refused", e)
                Hub.reply(peerId, Msg.RingUpdate(reqId, RingState.ERROR, Hub.myStatus()))
                Hub.history.update(reqId, Direction.IN, RingState.ERROR.wire)
            }
        }

        /** 설정 → 내 폰 울려 보기: same path as a real ring (alarm stream, DND, restore), 5 seconds. */
        fun test(context: Context) {
            if (isActive) return
            runCatching { context.startForegroundService(Intent(context, RingService::class.java).setAction(ACTION_TEST)) }
                .onFailure { Log.e(TAG, "test ring refused", it) }
        }

        /** Requester pressed "그만 울리기". */
        fun cancel(context: Context, reqId: String) {
            Handler(Looper.getMainLooper()).post {
                val svc = instance ?: return@post
                if (_ui.value?.reqId == reqId) svc.finish(RingState.STOPPED)
            }
        }

        /** Debug builds only: shows the alert screen without a real request (no sound, no service). */
        fun debugPreview(ui: RingUi?) {
            if (io.github.jeiel85.findmywifephone.BuildConfig.DEBUG) _ui.value = ui
        }

        fun decline() = instance?.let { svc -> svc.main.post { svc.finish(RingState.DECLINED) } }
        fun found() = instance?.let { svc -> svc.main.post { svc.finish(RingState.FOUND) } }

        fun intent(context: Context, action: String) = Intent(context, RingService::class.java).setAction(action)
    }
}
