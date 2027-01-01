package io.github.jeiel85.findmywifephone.quick

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import io.github.jeiel85.findmywifephone.R
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.data.Peer
import io.github.jeiel85.findmywifephone.ui.MainActivity

/**
 * 홈 화면의 벨: 한 사람의 폰을 한 번에 울린다. 눌렀을 때 하는 일은 바로가기 아이콘과 같다([ShortcutActivity]).
 * 지금 울리는지 같은 상태는 보이지 않는다. 앱이 꺼진 사이에 위젯만 옛 상태로 남을 수 있어서, 상태는 눌러서 여는 첫 화면이 보여 준다.
 */
class RingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Hub.init(context)
        ids.forEach { draw(context, manager, it, Hub.store.peers.value) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        prefs(context).edit().apply { ids.forEach { remove(key(it)) } }.apply()
    }

    companion object {
        private const val TAG = "RingWidget"
        private fun prefs(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)
        private fun key(id: Int) = "peer:$id"

        /** 이 위젯이 울릴 사람을 정하고 다시 그린다. */
        fun pick(context: Context, id: Int, peerId: String) {
            prefs(context).edit().putString(key(id), peerId).apply()
            draw(context, AppWidgetManager.getInstance(context), id, Hub.store.peers.value)
        }

        /** 이름이 바뀌었거나 연결이 바뀌었을 때. */
        fun refresh(context: Context) {
            runCatching {
                val m = AppWidgetManager.getInstance(context) ?: return
                m.getAppWidgetIds(ComponentName(context, RingWidget::class.java)).forEach { draw(context, m, it, Hub.store.peers.value) }
            }.onFailure { Log.w(TAG, "widget refresh failed", it) }
        }

        fun canPin(context: Context) = runCatching { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }.getOrDefault(false)

        /** 런처에 위젯을 놓아 달라고 한다(놓을지는 런처가 사용자에게 묻는다). */
        fun pin(context: Context) {
            runCatching { AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, RingWidget::class.java), null, null) }
                .onFailure { Log.w(TAG, "widget pin refused", it) }
        }

        /**
         * 누구를 울릴 위젯인지. 고른 적이 없으면 연결이 하나일 때만 그 사람이다:
         * 여럿인데 고르지 않았으면 엉뚱한 사람을 울리지 않도록 먼저 고르게 한다.
         */
        internal fun target(chosen: String?, peers: List<Peer>): Target = when {
            peers.isEmpty() -> Target.Pair
            chosen != null -> peers.firstOrNull { it.id == chosen }?.let { Target.Ring(it) } ?: Target.Gone
            peers.size == 1 -> Target.Ring(peers[0])
            else -> Target.Choose
        }

        internal sealed interface Target {
            data class Ring(val peer: Peer) : Target
            data object Choose : Target
            data object Gone : Target
            data object Pair : Target
        }

        private fun draw(context: Context, m: AppWidgetManager, id: Int, peers: List<Peer>) {
            val t = target(prefs(context).getString(key(id), null), peers)
            val v = RemoteViews(context.packageName, R.layout.widget_ring)
            val (name, action) = when (t) {
                is Target.Ring -> t.peer.name to context.getString(R.string.widget_ring)
                Target.Choose -> "" to "누구를 울릴까요?"
                Target.Gone -> context.getString(R.string.widget_gone) to "다시 고르기"
                Target.Pair -> "" to context.getString(R.string.widget_pair)
            }
            v.setTextViewText(R.id.widget_name, name)
            v.setTextViewText(R.id.widget_action, action)
            v.setContentDescription(R.id.widget, if (t is Target.Ring) "$name 폰 울리기" else "$name $action".trim())
            val intent = when (t) {
                is Target.Ring -> Intent(context, ShortcutActivity::class.java).setAction(Shortcuts.ACTION_RING).putExtra(Shortcuts.EXTRA_PEER, t.peer.id)
                Target.Choose, Target.Gone -> Intent(context, WidgetPickActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                Target.Pair -> Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_PAIR)
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).setIdentifier("widget:$id") // 알림이 쓰는 PendingIntent와 번호가 같아도 덮어쓰지 않게
            v.setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            m.updateAppWidget(id, v)
        }
    }
}
