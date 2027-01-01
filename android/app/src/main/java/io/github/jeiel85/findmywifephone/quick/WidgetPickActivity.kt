package io.github.jeiel85.findmywifephone.quick

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.ui.AppTheme
import io.github.jeiel85.findmywifephone.ui.CenterNote
import io.github.jeiel85.findmywifephone.ui.Chevron
import io.github.jeiel85.findmywifephone.ui.ListRow
import io.github.jeiel85.findmywifephone.ui.ScreenTitle
import io.github.jeiel85.findmywifephone.ui.Wall

/** 위젯의 벨로 누구를 울릴지 고른다. 연결이 하나뿐이면 묻지 않는다. */
class WidgetPickActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Hub.init(this)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        fun done(peerId: String) {
            RingWidget.pick(this, id, peerId)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            finish()
        }
        Hub.store.peers.value.singleOrNull()?.let { return done(it.id) }
        setContent {
            AppTheme {
                val peers by Hub.store.peers.collectAsStateWithLifecycle()
                Wall {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 20.dp)) {
                        ScreenTitle("누구를 울릴까요?") { finish() }
                        if (peers.isEmpty()) CenterNote("연결된 가족이 없어요", "포너디를 열어 가족 폰을 먼저 연결해 주세요.")
                        peers.forEach { p -> ListRow(p.name, p.model.ifBlank { null }, onClick = { done(p.id) }) { Chevron() } }
                    }
                }
            }
        }
    }
}
