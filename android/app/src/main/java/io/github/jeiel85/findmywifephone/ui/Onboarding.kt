package io.github.jeiel85.findmywifephone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.jeiel85.findmywifephone.core.Hub

/** 처음 여는 사람에게 무엇을 하는 앱인지 한눈에 보여 주고, 이름과 권한을 묻는다. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    if (step == 0) Hello { step = 1 } else Allow(onBack = { step = 0 }, onDone)
}

@Composable
private fun Hello(onNext: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(Hub.store.settings.value.myName) }
    fun next() {
        if (name.isBlank()) return
        Hub.store.updateSettings { it.copy(myName = name.trim()) }
        onNext()
    }
    Wall {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val full = maxHeight
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).heightIn(min = full).statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Words("폰이 안 보일 때\n한 번 누르면 울려요", style = MaterialTheme.typography.headlineLarge, color = P.c.ink, textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(top = 10.dp).semantics { heading() })
                Words("무음이나 방해 금지여도 울리고, 찾으면 원래 설정으로 돌아가요. 울리기 전 10초 동안은 언제든 거절할 수 있어요.",
                    style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp).padding(top = 10.dp))
                Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
                // 이름을 적는 동안 카드 뒤에서 내다본다.
                Box(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                    val w = (full * 0.19f).coerceIn(96.dp, 190.dp)
                    Buddy(Mood.PEEK, w, Modifier.align(Alignment.TopCenter), tilt = -4f)
                    Column(Modifier.padding(top = w * 1.02f).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(P.c.sheet).padding(20.dp)) {
                        Words("가족에게 이 폰을 뭐라고 보여 줄까요?", style = MaterialTheme.typography.titleMedium, color = P.c.ink)
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(20) },
                            placeholder = { Text("예: 아내, 남편, 엄마") },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { next() }),
                            textStyle = MaterialTheme.typography.titleLarge,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = P.c.accent, unfocusedBorderColor = P.c.inkSoft,
                                focusedContainerColor = P.c.well, unfocusedContainerColor = P.c.well,
                                focusedPlaceholderColor = P.c.inkSoft, unfocusedPlaceholderColor = P.c.inkSoft),
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        )
                        PillButton("다음", Modifier.fillMaxWidth().padding(top = 14.dp), enabled = name.isNotBlank(), onClick = ::next)
                    }
                }
                Spacer(Modifier.weight(0.4f))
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
            Card { PermissionList(Hub.store.settings.value.locationPolicy) }
            PillButton("시작하기", Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 28.dp)) {
                Hub.store.updateSettings { it.copy(onboarded = true) }
                onDone()
            }
        }
    }
}
