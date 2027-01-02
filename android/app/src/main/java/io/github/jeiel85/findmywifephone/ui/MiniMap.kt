package io.github.jeiel85.findmywifephone.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jeiel85.findmywifephone.BuildConfig
import io.github.jeiel85.findmywifephone.core.Hub
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * OpenStreetMap's tile policy (operations.osmfoundation.org/policies/tiles): identify the app, show
 * the attribution, and keep tiles at least a week instead of fetching them again. Tiles are fetched
 * only when a shared location is on screen; the same place opened again comes from [dir].
 */
private object Tiles {
    private const val KEEP_MS = 7L * 86_400_000
    private const val MAX_FILES = 300
    private val cache = LruCache<String, ImageBitmap>(48)
    private val dir by lazy { java.io.File(Hub.context.cacheDir, "osm-tiles").apply { mkdirs() } }

    suspend fun load(z: Int, x: Int, y: Int): ImageBitmap? {
        val key = "$z/$x/$y"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val file = java.io.File(dir, "$z-$x-$y.png")
                val fresh = file.isFile && System.currentTimeMillis() - file.lastModified() < KEEP_MS
                val bytes = if (fresh) file.readBytes() else download(key)?.also { save(file, it) }
                bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
            }.getOrNull()?.also { cache.put(key, it) }
        }
    }

    private fun download(key: String): ByteArray? {
        val conn = URL("https://tile.openstreetmap.org/$key.png").openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", "find-my-wife-phone/${BuildConfig.VERSION_NAME} (+https://github.com/jeiel85/find-my-wife-phone)")
        conn.connectTimeout = 8000; conn.readTimeout = 8000
        return try {
            if (conn.responseCode != 200) null else conn.inputStream.use { it.readBytes() }
        } finally { conn.disconnect() }
    }

    /** Oldest tiles go first once there are more than [MAX_FILES] (~5 MB). */
    private fun save(file: java.io.File, bytes: ByteArray) {
        file.writeBytes(bytes)
        val all = dir.listFiles() ?: return
        if (all.size > MAX_FILES) all.sortedBy { it.lastModified() }.take(all.size - MAX_FILES).forEach { it.delete() }
    }
}

private val Paper = Color(0xFFE9ECF8)
private val Pin = Color(0xFFC8402A)

/** 탁자에 펼친 종이 지도 한 장: 한 번 잡은 자리와 오차 범위. 밤의 방에서는 등불 색으로 가라앉힌다. */
@Composable
fun MiniMap(lat: Double, lng: Double, accuracyM: Float, modifier: Modifier = Modifier) {
    val zoom = when { accuracyM > 800 -> 14; accuracyM > 250 -> 15; else -> 16 }
    val n = 2.0.pow(zoom)
    val latRad = Math.toRadians(lat)
    val wx = (lng + 180) / 360 * n                       // world position in tile units
    val wy = (1 - ln(tan(latRad) + 1 / cos(latRad)) / PI) / 2 * n
    val metersPerTile = 40_075_016.686 * cos(latRad) / n
    val tiles = remember(lat, lng, zoom) { mutableStateMapOf<Pair<Int, Int>, ImageBitmap>() }
    val cx = floor(wx).toInt(); val cy = floor(wy).toInt()
    LaunchedEffect(lat, lng, zoom) {
        coroutineScope {
            (-1..1).flatMap { dx -> (-1..1).map { dy -> (cx + dx) to (cy + dy) } }
                .map { (x, y) -> async { Tiles.load(zoom, x, y)?.let { tiles[x to y] = it } } }
                .awaitAll()
        }
    }
    val dark = P.c.dark
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(Paper)) {
        Canvas(Modifier.fillMaxSize()) {
            val tile = 150.dp.toPx()
            val ox = size.width / 2 - ((wx - cx) * tile).toFloat()
            val oy = size.height / 2 - ((wy - cy) * tile).toFloat()
            // grid fallback while tiles load / offline
            for (dx in -1..1) for (dy in -1..1) {
                val left = ox + dx * tile; val top = oy + dy * tile
                drawRect(Color(0x223340A8), Offset(left, top), Size(tile, tile), style = Stroke(1f))
                tiles[(cx + dx) to (cy + dy)]?.let { img ->
                    drawImage(img, srcSize = IntSize(img.width, img.height), dstOffset = IntOffset(left.toInt(), top.toInt()),
                        dstSize = IntSize(tile.toInt() + 1, tile.toInt() + 1))
                }
            }
            // 어두운 화면에서 지도만 눈부시지 않게 한 단 낮춘다.
            if (dark) drawRect(Color(0xFFC9CDE6), blendMode = BlendMode.Multiply)
            val center = Offset(size.width / 2, size.height / 2)
            val accPx = (accuracyM / metersPerTile * tile).toFloat().coerceIn(10.dp.toPx(), size.minDimension * 0.6f)
            drawCircle(Pin.copy(alpha = 0.16f), accPx, center)
            drawCircle(Pin.copy(alpha = 0.7f), accPx, center, style = Stroke(1.5.dp.toPx()))
            drawPin(center)
        }
        Text("© OpenStreetMap", Modifier.align(Alignment.BottomEnd).background(Color(0xD9FFFFFF), RoundedCornerShape(topStart = 6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, lineHeight = 13.sp, color = Color(0xFF555B78))
    }
}

/** 물방울 핀. 끝이 그 자리를 가리킨다. */
private fun DrawScope.drawPin(at: Offset) {
    val r = 15.dp.toPx()
    val head = at + Offset(0f, -r * 2.1f)
    drawOval(Color(0x33000000), at - Offset(r * 0.6f, r * 0.2f), Size(r * 1.2f, r * 0.4f))
    val drop = Path().apply {
        moveTo(at.x, at.y)
        cubicTo(at.x - r * 0.3f, at.y - r * 0.75f, head.x - r, head.y + r * 0.95f, head.x - r, head.y)
        cubicTo(head.x - r, head.y - r * 1.34f, head.x + r, head.y - r * 1.34f, head.x + r, head.y)
        cubicTo(head.x + r, head.y + r * 0.95f, at.x + r * 0.3f, at.y - r * 0.75f, at.x, at.y); close()
    }
    drawPath(drop, Color.White, style = Stroke(3.dp.toPx()))
    drawPath(drop, Pin)
    drawCircle(Color.White, r * 0.42f, head)
}
