package io.github.jeiel85.findmywifephone.scene

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** 구운 빛을 읽어 셰이더로 섞는다. 모든 함수는 GL 스레드에서 부른다. 실패하면 [IllegalStateException]. */
internal class RoomRenderer(private val assets: AssetManager, private val room: String) {
    lateinit var model: RoomModel; private set
    private var program = 0
    private val where = HashMap<String, Int>()
    private val lights = LIGHTS.getValue(room)
    private val textures = IntArray(6)
    private var hide = -1
    private val crop = FloatArray(4)
    private val src = FloatArray(6)
    private var seed = 0f

    fun start(firstHide: Int) {
        model = RoomModel.parse(assets.open("room/room.json").use { it.readBytes().decodeToString() }, room)
        program = link(VERTEX, assets.open("room/room.frag").use { it.readBytes().decodeToString() })
        GLES30.glUseProgram(program)
        // 그림 풀기가 가장 오래 걸린다. 나눠서 풀고, 올리는 일만 여기서 한다.
        val pool = Executors.newFixedThreadPool(3)
        try {
            val names = lights + "fill" + (if (room == "home") listOf(HIDES[firstHide]) else emptyList())
            val pictures = names.map { n -> n to pool.submit(Callable { decode(n) }) }
            val depth = pool.submit(Callable { RoomModel.unpackDepth(assets.open("room/${room}_depth.bin").use { it.readBytes() }, model.depthW, model.depthH) })
            for ((n, f) in pictures) {
                val unit = when { n == "fill" -> 4; n.startsWith("hide_") -> 3; else -> lights.indexOf(n) }
                upload(unit, f.get())
            }
            if (room == "home") hide = firstHide
            uploadDepth(depth.get())
        } catch (e: java.util.concurrent.ExecutionException) {
            throw IllegalStateException("room pictures", e.cause)
        } finally {
            pool.shutdown()
        }
        for ((i, n) in listOf("uL0", "uL1", "uL2", "uL3", "uFill", "uDepth").withIndex()) GLES30.glUniform1i(at(n), i)
        GLES30.glUniform3fv(at("uEye"), 1, model.eye, 0)
        GLES30.glUniform3fv(at("uRight"), 1, model.right, 0)
        GLES30.glUniform3fv(at("uUp"), 1, model.up, 0)
        GLES30.glUniform3fv(at("uFwd"), 1, model.fwd, 0)
        GLES30.glUniform2f(at("uTan"), model.tan * model.aspect, model.tan)
        GLES30.glUniform1f(at("uFillGain"), 1 / model.gain("fill"))
        check("start")
    }

    private fun decode(name: String): Bitmap {
        val o = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inScaled = false }
        return assets.open("room/${room}_$name.webp").use { BitmapFactory.decodeStream(it, null, o) } ?: error("decode $name")
    }

    private fun bind(unit: Int) {
        if (textures[unit] != 0) GLES30.glDeleteTextures(1, textures, unit)
        GLES30.glGenTextures(1, textures, unit)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures[unit])
        for (k in intArrayOf(GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_TEXTURE_MAG_FILTER)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, k, GLES30.GL_LINEAR)
        for (k in intArrayOf(GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_TEXTURE_WRAP_T)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, k, GLES30.GL_CLAMP_TO_EDGE)
    }

    private fun upload(unit: Int, b: Bitmap) {
        bind(unit)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, b, 0)
        b.recycle()
    }

    private fun uploadDepth(d: ShortArray) {
        bind(5)
        val buf = ByteBuffer.allocateDirect(d.size * 2).order(ByteOrder.nativeOrder())
        buf.asShortBuffer().put(d)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 2)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R16F, model.depthW, model.depthH, 0, GLES30.GL_RED, GLES30.GL_HALF_FLOAT, buf)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
    }

    fun draw(w: Int, h: Int, f: Frame, hideNow: Int) {
        // 숨은 자리가 바뀌면 그 자리의 빛만 바꿔 끼운다(작은 그림 하나라 한 장면 안에 끝난다).
        if (room == "home" && hide != hideNow) { upload(3, decode(HIDES[hideNow])); hide = hideNow }
        GLES30.glViewport(0, 0, w, h)
        for (i in 0..3) {
            val g = if (i < lights.size) model.gain(lights[i]) else model.gain(HIDES[hide])
            GLES30.glUniform3f(at(TINT[i]), f.light[i][0] / g, f.light[i][1] / g, f.light[i][2] / g)
        }
        model.crop(w / h.toFloat(), f.zoom, f.focusX, f.focusY, crop)
        GLES30.glUniform4fv(at("uCrop"), 1, crop, 0)
        val from = if (room == "home") model.spot(HIDES[hide]) else model.eye
        for (i in 0..2) { src[i] = model.bell[i]; src[3 + i] = from[i] }
        GLES30.glUniform3fv(at("uSrc"), 2, src, 0)
        GLES30.glUniform3fv(at("uTone"), 2, f.tone, 0)
        GLES30.glUniform4fv(at("uWave"), 8, f.wave, 0)
        GLES30.glUniform4f(at("uVeil"), f.veilTop, f.veilEnd, f.veilLow, 0.80f)
        GLES30.glUniform1f(at("uExpose"), f.expose)
        seed = (seed + 1.618f) % 64f
        GLES30.glUniform1f(at("uSeed"), seed)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    fun check(step: String) { val e = GLES30.glGetError(); check(e == GLES30.GL_NO_ERROR) { "$step: gl $e" } }

    private fun at(n: String) = where.getOrPut(n) { GLES30.glGetUniformLocation(program, n) }

    private fun link(v: String, f: String): Int {
        val p = GLES30.glCreateProgram()
        for ((type, code) in listOf(GLES30.GL_VERTEX_SHADER to v, GLES30.GL_FRAGMENT_SHADER to f)) {
            val s = GLES30.glCreateShader(type)
            GLES30.glShaderSource(s, HEAD + code)
            GLES30.glCompileShader(s)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "shader: " + GLES30.glGetShaderInfoLog(s) }
            GLES30.glAttachShader(p, s)
        }
        GLES30.glLinkProgram(p)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "link: " + GLES30.glGetProgramInfoLog(p) }
        return p
    }

    private companion object {
        val LIGHTS = mapOf("home" to listOf("night", "lamp", "hand"), "den" to listOf("night", "door", "hand", "self"))
        val TINT = listOf("uT0", "uT1", "uT2", "uT3")
        const val HEAD = "#version 300 es\nprecision highp float;precision highp int;precision highp sampler2D;\n"
        const val VERTEX = "out vec2 vAt;void main(){vec2 p=vec2(gl_VertexID&1,gl_VertexID>>1);vAt=vec2(p.x,1.-p.y);gl_Position=vec4(p*2.-1.,0,1);}"
    }
}
