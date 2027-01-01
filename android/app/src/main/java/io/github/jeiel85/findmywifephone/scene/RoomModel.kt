package io.github.jeiel85.findmywifephone.scene

import org.json.JSONArray
import org.json.JSONObject

/** 구운 방 하나의 카메라와 소리가 나는 자리, 빛마다 접어 둔 세기(tools/room/pack.py가 적은 room.json). */
class RoomModel(val name: String, o: JSONObject) {
    val eye = o.getJSONArray("eye").floats()
    val right = o.getJSONArray("right").floats()
    val up = o.getJSONArray("up").floats()
    val fwd = o.getJSONArray("fwd").floats()
    val tan = o.getDouble("tan").toFloat()
    val aspect = o.getDouble("aspect").toFloat()
    val bell = o.getJSONArray("bell").floats()
    val depthW = o.getJSONArray("depth").getInt(0)
    val depthH = o.getJSONArray("depth").getInt(1)
    private val spots = o.getJSONObject("spots")
    private val gains = o.getJSONObject("gain")

    fun gain(light: String) = gains.getDouble(light).toFloat()
    fun spot(hide: String): FloatArray = spots.optJSONArray(hide)?.floats() ?: eye

    /** 방 안의 한 점이 그림에서 놓이는 자리(0..1, 왼쪽 위가 0). */
    fun project(p: FloatArray): FloatArray {
        val d = FloatArray(3) { p[it] - eye[it] }
        fun dot(a: FloatArray) = a[0] * d[0] + a[1] * d[1] + a[2] * d[2]
        val z = dot(fwd)
        return floatArrayOf(0.5f + 0.5f * dot(right) / (z * tan * aspect), 0.5f - 0.5f * dot(up) / (z * tan))
    }

    /**
     * 가로세로 비율이 [view]인 화면을 빈틈없이 채우는 그림의 조각(크기 xy, 왼쪽 위 zw).
     * [zoom]은 ([fx], [fy])를 화면의 제자리에 붙잡아 둔 채 다가간다.
     */
    fun crop(view: Float, zoom: Float, fx: Float, fy: Float, out: FloatArray): FloatArray {
        val w = minOf(1f, view / aspect)
        val h = minOf(1f, aspect / view)
        // 화면이 그림보다 넓으면 위보다 아래(벨)를 남긴다.
        val ox = (1 - w) / 2
        val oy = (1 - h) * 0.72f
        out[0] = w / zoom
        out[1] = h / zoom
        out[2] = (fx - (fx - ox) / zoom).coerceIn(0f, 1 - out[0])
        out[3] = (fy - (fy - oy) / zoom).coerceIn(0f, 1 - out[1])
        return out
    }

    companion object {
        fun parse(json: String, name: String) = RoomModel(name, JSONObject(json).getJSONObject(name))

        /** 가로로 이웃한 차이만 적어 둔 반정밀도 깊이를 되돌린다. 앞 절반이 낮은 바이트, 뒤 절반이 높은 바이트다. */
        fun unpackDepth(b: ByteArray, w: Int, h: Int): ShortArray {
            val n = w * h
            require(b.size == n * 2) { "depth ${b.size} != ${n * 2}" }
            val out = ShortArray(n)
            var i = 0
            for (y in 0 until h) {
                var v = 0
                for (x in 0 until w) {
                    v = (v + ((b[i].toInt() and 255) or (b[i + n].toInt() and 255 shl 8))) and 0xFFFF
                    out[i++] = v.toShort()
                }
            }
            return out
        }
    }
}

private fun JSONArray.floats() = FloatArray(length()) { getDouble(it).toFloat() }
