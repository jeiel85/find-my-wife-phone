package io.github.jeiel85.findmywifephone

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.widget.TextView
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.data.Peer
import io.github.jeiel85.findmywifephone.quick.RingWidget
import io.github.jeiel85.findmywifephone.quick.ShortcutActivity
import io.github.jeiel85.findmywifephone.quick.Shortcuts
import io.github.jeiel85.findmywifephone.quick.WidgetPickActivity
import io.github.jeiel85.findmywifephone.ui.tied
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** 위젯의 벨은 고른 사람만 울린다. */
@RunWith(RobolectricTestRunner::class)
class WidgetTest {
    private val manager get() = AppWidgetManager.getInstance(Bench.app)
    private fun peer(id: String, name: String) = Peer(id, name, "", ByteArray(32), 0, null, 0)
    private val mom = peer("a", "엄마")
    private val dad = peer("b", "아빠")

    @Before fun setUp() = Bench.fresh()

    private fun place() = shadowOf(manager).createWidget(RingWidget::class.java, R.layout.widget_ring)
    private fun text(id: Int, view: Int) = shadowOf(manager).getViewFor(id).findViewById<TextView>(view).text.toString()
    private fun tap(id: Int): Intent { shadowOf(manager).getViewFor(id).performClick(); return shadowOf(Bench.app).nextStartedActivity }

    @Test fun whoItRings() {
        assertEquals(RingWidget.Companion.Target.Pair, RingWidget.target(null, emptyList()))
        assertEquals(RingWidget.Companion.Target.Ring(mom), RingWidget.target(null, listOf(mom)))
        assertEquals("여럿이면 먼저 고르게 한다", RingWidget.Companion.Target.Choose, RingWidget.target(null, listOf(mom, dad)))
        assertEquals(RingWidget.Companion.Target.Ring(dad), RingWidget.target("b", listOf(mom, dad)))
        assertEquals("연결을 끊은 사람 대신 다른 사람을 울리지 않는다", RingWidget.Companion.Target.Gone, RingWidget.target("b", listOf(mom)))
    }

    @Test fun oneTapGoesThroughTheShortcutPath() {
        val id = place()
        assertEquals("엄마", text(id, R.id.widget_name))
        assertEquals("울리기", text(id, R.id.widget_action))
        val i = tap(id)
        assertEquals(ShortcutActivity::class.java.name, i.component?.className)
        assertEquals(Shortcuts.ACTION_RING, i.action)
        assertEquals(Bench.PEER, i.getStringExtra(Shortcuts.EXTRA_PEER))
    }

    @Test fun twoWidgetsKeepTheirOwnPerson() {
        Hub.store.upsertPeer(peer("dad_for_test_aaaaaa", "아빠"))
        val one = place(); val two = place()
        assertEquals("누구를 울릴까요?", text(one, R.id.widget_action))
        assertEquals(WidgetPickActivity::class.java.name, tap(one).component?.className)
        RingWidget.pick(Bench.app, one, Bench.PEER)
        RingWidget.pick(Bench.app, two, "dad_for_test_aaaaaa")
        assertEquals(Bench.PEER, tap(one).getStringExtra(Shortcuts.EXTRA_PEER))
        assertEquals("dad_for_test_aaaaaa", tap(two).getStringExtra(Shortcuts.EXTRA_PEER))
        Hub.store.removePeer("dad_for_test_aaaaaa")
        RingWidget.refresh(Bench.app)
        assertEquals("연결이 끊긴 폰이에요", text(two, R.id.widget_name))
        assertEquals("엄마", text(one, R.id.widget_name))
    }

    @Test fun withOnePersonThereIsNothingToPick() {
        val id = place()
        val a = Robolectric.buildActivity(WidgetPickActivity::class.java,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)).create().get()
        assertTrue(a.isFinishing)
        assertEquals(Activity.RESULT_OK, shadowOf(a).resultCode)
    }

    @Test fun wordsAreTiedButStillTheSameWords() {
        val s = "울리기 전 10초 동안은 언제든 거절할 수 있어요."
        assertEquals(s, tied(s).replace("\u2060", ""))
        assertEquals("낱말 사이에서는 끊을 수 있다", s.split(' ').size, tied(s).split(' ').size)
        assertTrue(tied("있어요") == "있\u2060어\u2060요")
        assertEquals("줄바꿈은 그대로", "가\n나", tied("가\n나"))
    }
}
