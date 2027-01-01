package io.github.jeiel85.findmywifephone.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import io.github.jeiel85.findmywifephone.R
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.core.PairEvent
import io.github.jeiel85.findmywifephone.core.PairOffer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed class PairUi {
    data object Idle : PairUi()
    data object Working : PairUi()
    data class Done(val name: String) : PairUi()
    data class Error(val code: String) : PairUi()
}

@Composable
fun PairScreen(initialOffer: PairOffer?, onOfferConsumed: () -> Unit, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<PairUi>(PairUi.Idle) }
    val scope = rememberCoroutineScope()

    fun join(offer: PairOffer?) {
        if (offer == null) { state = PairUi.Error("invalid_qr"); return }
        state = PairUi.Working
        scope.launch {
            Hub.join(offer)
                .onSuccess { peer ->
                    // The relay already linked us; hello-ack only adds the peer's device name.
                    delay(12_000)
                    if (state == PairUi.Working) state = PairUi.Done(peer.name)
                }
                .onFailure { state = PairUi.Error(it.message ?: "error") }
        }
    }

    LaunchedEffect(initialOffer) {
        if (initialOffer != null) { tab = 1; join(initialOffer); onOfferConsumed() }
    }
    LaunchedEffect(Unit) {
        Hub.pairEvents.collect { e ->
            state = when (e) {
                is PairEvent.Paired -> PairUi.Done(e.peerName)
                is PairEvent.Failed -> PairUi.Error(e.code)
            }
        }
    }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { r -> r.contents?.let { join(PairOffer.parse(it)) } }

    Wall { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 20.dp)) {
        ScreenTitle("가족 폰 연결", onBack)
        Choices(listOf(0 to "내 QR 보여주기", 1 to "QR 스캔하기"), tab, Modifier.padding(top = 4.dp)) { tab = it; if (state !is PairUi.Done) state = PairUi.Idle }
        Spacer(Modifier.height(26.dp))

        when (val s = state) {
            is PairUi.Done -> DoneCard(s.name, onBack)
            else -> if (tab == 0) ShowQr() else ScanPanel(s, onScan = {
                scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false)
                    .setPrompt("상대 폰의 QR을 비춰 주세요").setOrientationLocked(false))
            })
        }
        Spacer(Modifier.height(32.dp))
    } }
}

@Composable
private fun ShowQr() {
    var offer by remember { mutableStateOf<PairOffer?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(generation) {
        offer = null; error = null
        Hub.createOffer().onSuccess { offer = it }.onFailure { error = it.message }
    }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val bitmap = remember(offer) { offer?.let { qr(it.toLink()) } }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("상대 폰에서 포너디를 열고\n‘QR 스캔하기’로 비춰 주세요", textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge, color = P.c.ink)
        Spacer(Modifier.height(24.dp))
        Framed {
            when {
                bitmap != null -> Image(bitmap.asImageBitmap(), "연결용 QR 코드", Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
                error != null -> Text(errorText(error!!), color = Color(0xFF8E1C12), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
                else -> CircularProgressIndicator(color = Color(0xFF8A5A34))
            }
        }
        Spacer(Modifier.height(20.dp))
        val left = offer?.let { ((it.expiresAt - now) / 1000).coerceAtLeast(0) }
        if (left != null && left > 0) {
            Text("%d:%02d 동안 쓸 수 있어요 · 한 번만 쓰여요".format(left / 60, left % 60), color = P.c.inkSoft, style = MaterialTheme.typography.labelMedium)
        } else if (offer != null || error != null) {
            PillButton("새 QR 만들기", icon = Icons.Rounded.Refresh) { generation++ }
        }
        Words("QR에는 이 폰의 공개 키와 한 번 쓰는 비밀값이 들어 있어요. 중계 서버는 이 비밀값을 모르기 때문에 두 폰 사이의 메시지를 읽을 수 없어요.",
            style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 24.dp, start = 8.dp, end = 8.dp))
    }
}

/** 벽에 건 액자. QR이 잘 읽히도록 안쪽은 언제나 흰 종이다. */
@Composable
private fun Framed(content: @Composable BoxScope.() -> Unit) {
    val wood = Brush.linearGradient(listOf(Color(0xFF6B3F22), Color(0xFF3B1F10), Color(0xFF5A3319)))
    Box(Modifier.fillMaxWidth(0.86f).widthIn(max = 380.dp).aspectRatio(1f).shadow(18.dp, RoundedCornerShape(3.dp)).background(wood, RoundedCornerShape(3.dp)).padding(11.dp)) {
        // 액자 안턱의 그늘, 그리고 종이.
        Box(Modifier.fillMaxSize().background(Color(0xFF20110A)).padding(1.5.dp).background(Color.White).padding(26.dp), contentAlignment = Alignment.Center, content = content)
    }
}

@Composable
private fun ScanPanel(state: PairUi, onScan: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("상대 폰에서 ‘내 QR 보여주기’를 연 뒤\n아래 단추로 스캔해 주세요", textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge, color = P.c.ink)
        Spacer(Modifier.height(30.dp))
        if (state == PairUi.Working) {
            CircularProgressIndicator(color = P.c.accent)
            Text("연결하는 중이에요", color = P.c.inkSoft, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 14.dp))
        } else {
            if (state is PairUi.Error) {
                Text(if (state.code == "invalid_qr") "포너디의 연결용 QR이 아니에요" else errorText(state.code), color = P.c.bad, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 16.dp))
            }
            PillButton("스캔 시작", Modifier.fillMaxWidth(), icon = Icons.Rounded.QrCodeScanner, onClick = onScan)
        }
    }
}

/** 연결된 순간의 방: 등이 켜져 있다. */
@Composable
private fun DoneCard(name: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.room_found), null, Modifier.fillMaxWidth().aspectRatio(1.05f).clip(RoundedCornerShape(26.dp)),
            contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -0.35f))
        Text("${name}님과 연결됐어요", style = MaterialTheme.typography.headlineMedium, color = P.c.ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 24.dp))
        Text("이제 서로의 폰을 울리고 찾을 수 있어요.", style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft, modifier = Modifier.padding(top = 6.dp))
        PillButton("확인", Modifier.fillMaxWidth().padding(top = 24.dp), onClick = onBack)
    }
}

private fun qr(text: String): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
    val bmp = Bitmap.createBitmap(m.width, m.height, Bitmap.Config.ARGB_8888)
    for (x in 0 until m.width) for (y in 0 until m.height) bmp.setPixel(x, y, if (m[x, y]) 0xFF1E120B.toInt() else 0xFFFFFFFF.toInt())
    return bmp
}
