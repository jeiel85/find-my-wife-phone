package io.github.jeiel85.findmywifephone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.scene.Beat
import io.github.jeiel85.findmywifephone.scene.HomeRoom

/** 처음 여는 사람에게 방을 먼저 보여 주고, 이름과 권한을 묻는다. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    if (step == 0) Hello { step = 1 } else Allow(onBack = { step = 0 }, onDone)
}

@Composable
private fun Hello(onNext: () -> Unit) = AppTheme(night = true) {
    var name by rememberSaveable { mutableStateOf(Hub.store.settings.value.myName) }
    fun next() {
        if (name.isBlank()) return
        Hub.store.updateSettings { it.copy(myName = name.trim()) }
        onNext()
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(P.c.wall)) {
        val full = maxHeight
        // 아직 아무 요청도 없는 방이라 물결도 등불도 없다.
        // 이름 칸이 벨을 가리지 않게 방을 위로 올리고, 아래는 탁자의 그늘로 잇는다.
        HomeRoom(Beat.IDLE, 0, -1f, false, Modifier.fillMaxSize().offset(y = full * -0.15f))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(full * 0.34f)
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.42f to Color(0xF2140A06), 0.56f to TableShade)))
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).heightIn(min = full).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                Text("폰이 안 보일 때\n벨을 누르면 울려요", style = MaterialTheme.typography.displaySmall, color = P.c.ink, modifier = Modifier.semantics { heading() })
                Words("무음이나 방해 금지여도 울리고, 찾으면 원래 설정으로 돌아가요. 울리기 전 10초 동안은 언제든 거절할 수 있어요.",
                    style = MaterialTheme.typography.bodyMedium, color = P.c.ink.copy(alpha = 0.88f), modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.weight(1f).heightIn(min = 160.dp))
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                Text("가족에게 이 폰을 뭐라고 보여 줄까요?", style = MaterialTheme.typography.titleMedium, color = P.c.ink)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    placeholder = { Text("예: 아내, 남편, 엄마") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { next() }),
                    textStyle = MaterialTheme.typography.titleLarge,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = P.c.accent, unfocusedBorderColor = P.c.ink.copy(alpha = 0.5f),
                        focusedContainerColor = Color(0x99100A08), unfocusedContainerColor = Color(0x99100A08),
                        focusedPlaceholderColor = P.c.inkSoft, unfocusedPlaceholderColor = P.c.inkSoft),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                )
                PillButton("다음", Modifier.fillMaxWidth().padding(top = 16.dp), enabled = name.isNotBlank(), onClick = ::next)
            }
        }
    }
}

@Composable
private fun Allow(onBack: () -> Unit, onDone: () -> Unit) {
    BackHandler(onBack = onBack)
    Wall {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 20.dp)) {
            ScreenTitle("허용할 것", onBack)
            Text("몇 가지만 허용해 주세요", style = MaterialTheme.typography.headlineMedium, color = P.c.ink, modifier = Modifier.padding(top = 4.dp).semantics { heading() })
            Words("요청이 왔을 때 확실히 울리고, 누가 무엇을 요청했는지 바로 보이게 하려는 거예요. 나중에 설정에서도 바꿀 수 있어요.",
                style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
            PermissionList(Hub.store.settings.value.locationPolicy)
            PillButton("시작하기", Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 28.dp)) {
                Hub.store.updateSettings { it.copy(onboarded = true) }
                onDone()
            }
        }
    }
}
