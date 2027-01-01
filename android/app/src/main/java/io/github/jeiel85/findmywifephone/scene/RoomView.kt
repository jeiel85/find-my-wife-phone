package io.github.jeiel85.findmywifephone.scene

import io.github.jeiel85.findmywifephone.BuildConfig
import android.os.Build
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Choreographer
import android.view.TextureView

/**
 * 방을 그리는 판. 제 스레드에서 읽고 그리므로 화면의 글자와 단추를 기다리게 하지 않는다.
 * 첫 장면이 나오기 전까지는 투명하고, 무엇이든 실패하면 [onFail]을 부르고 조용히 물러난다:
 * 울리기·거절·멈춤은 이 판과 아무 관계가 없다.
 */
@SuppressLint("ViewConstructor")
internal class RoomView(
    context: Context,
    private val room: String,
    private val firstHide: Int,
    /** GL 스레드에서 불린다: 흐른 시간만큼 연출을 나아가게 하고 장면을 돌려준다. */
    private val step: (Float) -> Frame,
    private val hideNow: () -> Int,
    private val onModel: (RoomModel) -> Unit,
    private val onReady: () -> Unit,
    private val onFail: () -> Unit,
) : TextureView(context), TextureView.SurfaceTextureListener, Choreographer.FrameCallback {

    private val thread = HandlerThread("room-$room")
    private val handler: Handler
    private var display: EGLDisplay? = EGL14.EGL_NO_DISPLAY
    private var egl: EGLContext? = EGL14.EGL_NO_CONTEXT
    private var surface: EGLSurface? = EGL14.EGL_NO_SURFACE
    private var config: EGLConfig? = null
    private val renderer = RoomRenderer(context.assets, room)
    private val latch = RoomLatch(context, room)
    private var w = 0
    private var h = 0
    private var last = 0L
    private var shown = false
    private var broken = false
    private var asleep = true
    @Volatile private var running = false
    // 제때 못 그리는 일이 이어지면 판을 줄인다.
    private var scale = 1f
    private var late = 0f
    private var counted = 0
    private var drawn = 0

    init {
        isOpaque = false
        alpha = 0f
        thread.start()
        handler = Handler(thread.looper)
        surfaceTextureListener = this
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** 화면이 보일 때만 그린다. */
    fun play(on: Boolean) {
        running = on
        if (on) wake()
    }

    /** 연출이 받은 값이 바뀌었다: 멈춰 있었으면 다시 그린다. */
    fun wake() { safely { if (asleep && running && !broken && surface != EGL14.EGL_NO_SURFACE) { asleep = false; last = 0; Choreographer.getInstance().postFrameCallback(this) } } }

    /**
     * GL 스레드에서 할 일. 여기서 빠져나간 오류는 앱 전체를, 곧 울리고 있는 서비스까지 멈추므로
     * 메모리 부족이나 드라이버 오류까지 모두 여기서 받는다.
     */
    private fun safely(what: () -> Unit): Boolean = handler.post { try { what() } catch (e: Throwable) { fail(e) } }

    /** 다 쓰면 반드시 부른다. GL과 스레드를 거둔다. */
    fun release() {
        running = false
        safely { drop(); destroy(); if (!shown) latch.done() }
        thread.quitSafely()
    }

    override fun onSurfaceTextureAvailable(t: SurfaceTexture, width: Int, height: Int) = attach(t, width, height)
    override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, width: Int, height: Int) = attach(t, width, height)
    override fun onSurfaceTextureUpdated(t: SurfaceTexture) = Unit
    override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean {
        // GL 스레드가 손을 뗀 뒤에 판을 놓아 준다.
        if (!safely { try { drop() } finally { t.release() } }) t.release()
        return false
    }

    private fun attach(t: SurfaceTexture, width: Int, height: Int) {
        safely {
            if (broken) return@safely
            if (!shown) check(latch.tryOnce()) { "지난번에 이 방을 그리다 앱이 멈췄다" }
            // 그림이 화면보다 촘촘하지 않으므로 1080보다 넓게 그리지 않는다.
            val k = minOf(1f, 1080f / width) * scale
            w = (width * k).toInt().coerceAtLeast(1)
            h = (height * k).toInt().coerceAtLeast(1)
            drop()
            t.setDefaultBufferSize(w, h)
            if (egl == EGL14.EGL_NO_CONTEXT) create()
            surface = EGL14.eglCreateWindowSurface(display, config, t, intArrayOf(EGL14.EGL_NONE), 0)
            check(surface != EGL14.EGL_NO_SURFACE) { "surface ${EGL14.eglGetError()}" }
            check(EGL14.eglMakeCurrent(display, surface, surface, egl)) { "current ${EGL14.eglGetError()}" }
            if (!shown && counted == 0) { renderer.start(firstHide); val m = renderer.model; post { onModel(m) } }
            counted = 1
            asleep = true
            // 첫 장면은 화면 갱신을 기다리지 않고 바로 그린다.
            paint(0.016f)
            if (running) wake()
        }
    }

    private fun create() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val v = IntArray(2)
        check(EGL14.eglInitialize(display, v, 0, v, 1)) { "display" }
        val found = arrayOfNulls<EGLConfig>(1)
        val n = IntArray(1)
        EGL14.eglChooseConfig(display, intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_NONE), 0, found, 0, 1, n, 0)
        config = checkNotNull(found[0]) { "config" }
        egl = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        check(egl != EGL14.EGL_NO_CONTEXT) { "context ${EGL14.eglGetError()}" }
    }

    override fun doFrame(nanos: Long) {
        if (!running || broken || surface == EGL14.EGL_NO_SURFACE) { asleep = true; return }
        val dt = if (last == 0L) 1 / 60f else ((nanos - last) / 1e9f).coerceIn(0.001f, 1f)
        // 120Hz 화면에서도 1초에 60장이면 충분하다.
        if (last != 0L && nanos - last < 12_000_000L) { Choreographer.getInstance().postFrameCallback(this); return }
        last = nanos
        try {
            if (paint(dt)) Choreographer.getInstance().postFrameCallback(this) else asleep = true
            watch(dt)
        } catch (e: Throwable) { fail(e) }
    }

    private fun paint(dt: Float): Boolean {
        // 그리기가 느린 기기에서도 이야기는 제 속도로 흐른다: 긴 사이는 잘게 나눠 나아간다.
        var left = dt
        var f = step(minOf(left, 0.05f))
        while (left > 0.05f) { left -= 0.05f; f = step(minOf(left, 0.05f)) }
        renderer.draw(w, h, f, hideNow())
        if (!EGL14.eglSwapBuffers(display, surface)) {
            val e = EGL14.eglGetError()
            // 판이 먼저 사라진 것은 실패가 아니다.
            check(e == EGL14.EGL_BAD_SURFACE || e == EGL14.EGL_BAD_NATIVE_WINDOW || e == EGL14.EGL_SUCCESS) { "swap $e" }
            return false
        }
        if (!shown) {
            renderer.check("draw")
            shown = true
            latch.done()
            Log.i(TAG, "$room 첫 장면 ${w}x$h")
            // 정지 그림은 방이 다 나타난 뒤에 치운다. 먼저 치우면 그사이가 어두워진다.
            post { animate().alpha(1f).setDuration(220).withEndAction(onReady).start() }
        }
        if (drawn < PROOF && ++drawn == PROOF) latch.prove()
        return f.moving
    }

    private fun watch(dt: Float) {
        late += dt
        counted++
        if (counted < 120 && (counted < 12 || late < 3f)) return
        val mean = late / counted
        late = 0f
        counted = 1
        if (mean > 1 / 40f && scale > 0.5f) {
            scale *= 0.75f
            Log.i(TAG, "$room ${(mean * 1000).toInt()}ms, 판을 ${(scale * 100).toInt()}%로 줄임")
            post { surfaceTexture?.let { attach(it, width, height) } }
        }
    }

    private fun fail(e: Throwable) {
        if (broken) return
        broken = true
        Log.e(TAG, "이 기기에서 $room 방을 그리지 못함", e)
        runCatching { drop(); destroy() }
        latch.done()
        post { alpha = 0f; onFail() }
    }

    private fun drop() {
        if (surface == EGL14.EGL_NO_SURFACE) return
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, surface)
        surface = EGL14.EGL_NO_SURFACE
        asleep = true
    }

    private fun destroy() {
        if (egl != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, egl)
        if (display != EGL14.EGL_NO_DISPLAY) { EGL14.eglReleaseThread() }
        egl = EGL14.EGL_NO_CONTEXT
        display = EGL14.EGL_NO_DISPLAY
    }

    private companion object {
        const val TAG = "Room"
        /** 이만큼 무사히 그리면 이 폰이 방을 그릴 수 있다고 본다. */
        const val PROOF = 20
    }
}

/**
 * 그래픽 드라이버가 앱째로 죽는 것은 코드로 받을 수 없다. 그래서 방을 처음 그리기 직전에 적어 두고 첫 장면이 나오면 지운다.
 * 다시 켜졌는데 적힌 것이 남아 있으면 그때 죽은 것이므로, 한동안 그 방을 그리지 않고 정지 그림으로 대신한다.
 *
 * 울리는 중에는 그 한 번의 죽음도 안 된다(울림 서비스가 같은 앱 안에서 돈다). 그래서 울림 화면은 이 폰에서
 * 이 판으로 방을 무사히 그린 적이 있을 때만([proven]) 방을 그린다. 시험은 앱을 열어 첫 화면을 볼 때 저절로 끝난다.
 */
internal class RoomLatch(context: Context, private val room: String) {
    private val prefs = context.applicationContext.getSharedPreferences("room", Context.MODE_PRIVATE)
    private var mine = false

    /** 그려 봐도 되면 적어 두고 true. */
    @SuppressLint("ApplySharedPref") // 죽기 전에 반드시 적혀 있어야 한다
    fun tryOnce(now: Long = System.currentTimeMillis()): Boolean {
        if (mine) return true
        if (now - prefs.getLong(room, 0) in 0..KEEP_MS) return false
        prefs.edit().putLong(room, now).commit()
        mine = true
        return true
    }

    fun done() { if (mine) { mine = false; prefs.edit().remove(room).apply() } }

    /** 방을 무사히 그렸다. */
    fun prove() = prefs.edit().putString(DRAWN, stamp).apply()

    companion object {
        const val KEEP_MS = 7 * 86_400_000L
        private const val DRAWN = "drawn"
        /** 앱이나 시스템(드라이버)이 바뀌면 다시 본다. */
        private val stamp get() = "${BuildConfig.VERSION_CODE} ${Build.FINGERPRINT}"
        fun proven(context: Context) = context.applicationContext.getSharedPreferences("room", Context.MODE_PRIVATE).getString(DRAWN, null) == stamp
    }
}
