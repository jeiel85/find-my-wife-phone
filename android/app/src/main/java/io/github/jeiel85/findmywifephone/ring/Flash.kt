package io.github.jeiel85.findmywifephone.ring

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log

/**
 * The camera flash, in the two steps of a ring: [blink] while nothing sounds yet, then [hold] so light
 * leaks out from under a cushion.
 *
 * On Samsung phones every torch on/off re-posts the system's flashlight notification, which jumps above
 * ours and makes our button hard to tap. So it blinks only before the sound, twice in a row and then
 * dark for a while ([BLINK]), and stays on without blinking for the minutes the phone rings.
 *
 * If the owner already had the torch on, it is theirs: we neither blink it nor switch it off afterwards.
 * setTorchMode needs no camera permission; when another app holds the camera it just fails.
 * Camera calls can take a while, so they run on [thread] and never hold up the alert screen's buttons.
 * A Flash is used for one ring; [stop] ends it.
 */
class Flash(context: Context, private val thread: HandlerThread? = HandlerThread("flash").apply { start() }) {
    private val cameras = context.getSystemService(CameraManager::class.java)
    private val work = Handler(thread?.looper ?: Looper.getMainLooper())
    private var id: String? = null
    private var on = false
    /** The system tells whether the torch is on already; until then ([asked] false) we wait with [first]. */
    private var asked = false
    private var owners = false
    private var first: Runnable? = null
    private var step = 0

    private val state = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (asked || cameraId != id) return
            owners = enabled
            begin.run()
        }
    }
    private val begin = Runnable {
        if (!asked) { asked = true; first?.run(); first = null }
    }
    private val blinking = object : Runnable {
        override fun run() {
            light(step % 2 == 0)
            work.postDelayed(this, BLINK[step % BLINK.size])
            step++
        }
    }
    private val holding = Runnable { work.removeCallbacks(blinking); light(true) }

    init {
        work.post {
            id = runCatching {
                cameras?.cameraIdList?.firstOrNull {
                    cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
            }.getOrNull()
            if (id == null) return@post
            runCatching { cameras?.registerTorchCallback(state, work) }.onFailure { Log.w(TAG, "torch state unknown", it) }
            work.postDelayed(begin, ASK_MS)
        }
    }

    /** Before the sound: 번쩍번쩍, a pause, and again until [hold] or [stop]. */
    fun blink() = once(blinking)

    /** While ringing: on, without blinking. */
    fun hold() = once(holding)

    fun stop() {
        work.post {
            work.removeCallbacksAndMessages(null)
            runCatching { cameras?.unregisterTorchCallback(state) }
            first = null
            light(false)
        }
        thread?.quitSafely()
    }

    private fun once(what: Runnable) { work.post { if (asked) what.run() else first = what } }

    private fun light(want: Boolean) {
        val cam = id ?: return
        if (owners || on == want) return
        runCatching { cameras?.setTorchMode(cam, want) }
            .onSuccess { on = want }
            .onFailure { Log.w(TAG, "torch unavailable", it) }
    }

    companion object {
        private const val TAG = "Flash"
        /** How long the system gets to say whether the torch is on already; it normally answers at once. */
        private const val ASK_MS = 300L
        /** On, off, on, off (ms). Two flashes in two seconds: well under the three a second that can trigger seizures. */
        internal val BLINK = longArrayOf(150, 150, 150, 1_550)

        fun exists(context: Context) = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
    }
}
