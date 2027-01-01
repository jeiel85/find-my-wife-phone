package io.github.jeiel85.findmywifephone.scene

import android.graphics.BitmapFactory
import android.provider.Settings
import android.util.Log
import android.widget.FrameLayout
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.jeiel85.findmywifephone.BuildConfig
import io.github.jeiel85.findmywifephone.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.jeiel85.findmywifephone.scene.Beat
import io.github.jeiel85.findmywifephone.scene.DenBeat

/** 디버그 빌드에서만: 그림이 안 되는 기기를 흉내 낸다(DemoActivity `--ez noscene true`). */
object RoomDebug { @Volatile var fail = false }

/** 그림에서 벨이 놓인 세로 자리(0..1). 벨 단추를 이 자리에 맞춘다(cam_home에서 잰 값). */
const val BELL_TOP = 0.632f
const val BELL_BOTTOM = 0.818f

/** 굽지 못했거나 아직 준비되지 않았을 때의 장면. 셰이더가 그린 그림을 그대로 떠 둔 것이다(tools/room/stills.py). */
private fun still(b: Beat): Int = when (b) {
    Beat.IDLE, Beat.QUIET, Beat.UNSENT, Beat.SNOOZED -> R.drawable.room_idle
    Beat.SENDING, Beat.SENT -> R.drawable.room_sent
    Beat.CONFIRM, Beat.LOCATING, Beat.LOCATED -> R.drawable.room_confirm
    Beat.RINGING -> R.drawable.room_ringing
    Beat.FOUND -> R.drawable.room_found
}

/**
 * 찾는 쪽의 방. [beat]는 글자와 같은 상태에서 온다. [warmth]는 가까이 찾기의 따뜻함(없으면 -1),
 * [press]는 벨을 누르고 있는 정도, [words]는 소파 위까지 글이 내려와 그 뒤를 더 눌러야 하는지다.
 */
@Composable
fun HomeRoom(beat: Beat, hide: Int, warmth: Float, press: Boolean, modifier: Modifier = Modifier, words: Boolean = false) {
    val stage = remember { HomeStage() }
    stage.beat = beat
    stage.warmth = warmth
    stage.hide = hide
    stage.press = if (press) 1f else 0f
    stage.veil = if (words) 0.66f else 0.42f
    stage.veilEnd = if (words) 0.47f else 0.36f
    var ready by remember { mutableStateOf(false) }
    var broken by remember { mutableStateOf(RoomDebug.fail && BuildConfig.DEBUG) }
    Box(modifier) {
        if (!ready || broken) Crossfade(still(beat), animationSpec = tween(500), label = "still") {
            Image(painterResource(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, 0.44f))
        }
        if (!broken) Surface("home", hide, stage::step, { stage.hideShown },
            keys = listOf(beat, hide, warmth, press, words),
            onModel = { m -> stage.spots = HIDES.map { m.project(m.spot(it)) } },
            onReady = { ready = true }, onFail = { broken = true }, calm = { stage.calm = it })
    }
}

/** 찾아지는 쪽의 방. 첫 장면이 늦거나 실패해도 부르는 쪽의 바탕색과 글자, 단추는 이미 떠 있다. */
@Composable
fun DenRoom(beat: DenBeat, seconds: Int, total: Int, modifier: Modifier = Modifier) {
    val stage = remember { DenStage() }
    stage.beat = beat
    stage.seconds = seconds
    stage.progress = if (total > 0) 1 - seconds / total.toFloat() else 0f
    var ready by remember { mutableStateOf(false) }
    var broken by remember { mutableStateOf(RoomDebug.fail && BuildConfig.DEBUG) }
    val context = LocalContext.current
    val id = if (beat == DenBeat.RINGING) R.drawable.den_ringing else R.drawable.den_call
    // 첫 프레임을 붙잡지 않도록 정지 그림도 뒤에서 읽는다.
    val still by produceState<ImageBitmap?>(null, id) {
        value = withContext(Dispatchers.Default) { runCatching { BitmapFactory.decodeResource(context.resources, id)?.asImageBitmap() }.getOrNull() }
    }
    Box(modifier) {
        if (!ready || broken) Crossfade(still, animationSpec = tween(220), label = "den") { pic ->
            // 글자와 단추가 쿠션과 방석 위에 오도록 비율보다 자리를 지킨다.
            if (pic != null) Image(pic, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
        if (!broken) Surface("den", 0, stage::step, { 0 }, keys = listOf(beat, seconds), onModel = {}, onReady = { ready = true }, onFail = { broken = true }, calm = { stage.calm = it })
    }
}

@Composable
private fun Surface(
    room: String, hide: Int, step: (Float) -> Frame, hideNow: () -> Int, keys: List<Any>,
    onModel: (RoomModel) -> Unit, onReady: () -> Unit, onFail: () -> Unit, calm: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    // 시스템에서 애니메이션을 끈 사람에게는 물결과 깜빡임 없이 상태만 보여 준다.
    remember { calm(Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) }
    var view by remember { mutableStateOf<RoomView?>(null) }
    val owner = LocalLifecycleOwner.current
    AndroidView(
        // 판을 만드는 것부터 실패할 수 있다. 그때는 빈 자리만 두고 정지 그림에 맡긴다.
        factory = { c ->
            FrameLayout(c).apply {
                runCatching { RoomView(c, room, hide, step, hideNow, onModel, onReady, onFail) }
                    .onSuccess { view = it; addView(it) }
                    .onFailure { Log.e("Room", "$room 판을 만들지 못함", it); post(onFail) }
            }
        },
        modifier = Modifier.fillMaxSize(),
        onRelease = { (it.getChildAt(0) as? RoomView)?.release() },
    )
    DisposableEffect(owner, view) {
        val v = view
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_START) v?.play(true) else if (e == Lifecycle.Event.ON_STOP) v?.play(false)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(keys) { view?.wake() }
}
