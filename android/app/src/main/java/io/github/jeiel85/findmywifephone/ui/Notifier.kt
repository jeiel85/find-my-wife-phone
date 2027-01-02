package io.github.jeiel85.findmywifephone.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.app.NotificationCompat
import io.github.jeiel85.findmywifephone.R
import io.github.jeiel85.findmywifephone.core.LocateState
import io.github.jeiel85.findmywifephone.core.ShareNote
import io.github.jeiel85.findmywifephone.locate.LocateService
import io.github.jeiel85.findmywifephone.locate.LocateUi
import io.github.jeiel85.findmywifephone.ring.RingService
import io.github.jeiel85.findmywifephone.ring.RingUi

object Notifier {
    const val CH_ALERT = "alert"       // ring / location request in progress (full-screen)
    const val CH_INFO = "info"         // paired, location shared, request refused…
    const val ID_RING = 1001
    const val ID_LOCATE = 1002
    const val CH_NUDGE = "nudge"       // "콕 찌르기": short chime + buzz, follows ringer mode and DND
    private const val ID_INFO_BASE = 2000
    private const val ID_NUDGE_BASE = 3000
    private const val GROUP_ALERT = "fmwp.alert"
    private const val GROUP_NUDGE = "fmwp.nudge"
    /** A nudge says "look now"; half an hour later it is only clutter. */
    private const val NUDGE_TIMEOUT_MS = 30 * 60_000L

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_ALERT, "찾기 요청", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "가족이 폰을 찾거나 위치를 확인할 때 화면에 표시해요. 소리는 앱이 따로 울려요."
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(CH_INFO, "알림", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "연결 완료, 위치 공유 기록 같은 소식"
        })
        // Unlike CH_ALERT this one does not bypass DND and plays on the notification stream, so the
        // phone's ringer mode decides: chime + buzz, buzz only, or nothing (D-14). Sound and pattern
        // are fixed once the channel exists; the owner can change them in the system settings.
        // To change the sound or pattern in an update, create the channel under a new ID (e.g.
        // "nudge2"), point CH_NUDGE at it, and call nm.deleteNotificationChannel("nudge") here so the
        // old one does not linger in the system settings. Editing setSound/vibrationPattern below
        // without a new ID only affects fresh installs.
        nm.createNotificationChannel(NotificationChannel(CH_NUDGE, "콕 찌르기", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "가족이 콕 찌르면 짧은 진동과 띵동 소리로 알려요. 무음·진동 모드와 방해 금지 설정을 그대로 따라요."
            setSound(nudgeSound(context),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            vibrationPattern = NUDGE_VIBRATION
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
    }

    /**
     * android.resource://<pkg>/raw/nudge — by name, not by number: the channel keeps this URI for good,
     * and an update may renumber R.raw.nudge, which would leave the channel pointing at nothing or at
     * another sound (NotificationChannel.setSound). Reading the name from R.raw.nudge keeps the
     * resource referenced, so resource shrinking cannot drop it.
     */
    private fun nudgeSound(context: Context): Uri = context.resources.let { r ->
        Uri.Builder().scheme(android.content.ContentResolver.SCHEME_ANDROID_RESOURCE)
            .authority(context.packageName)
            .appendPath(r.getResourceTypeName(R.raw.nudge))
            .appendPath(r.getResourceEntryName(R.raw.nudge))
            .build()
    }

    /** "톡톡": two short taps, enough to feel in a pocket without reading as a call. */
    private val NUDGE_VIBRATION = longArrayOf(0, 90, 110, 90)

    /** One notification per peer: a burst of nudges updates it ("3번 찔렀어요") instead of piling up. */
    private fun nudgeId(peerId: String) = ID_NUDGE_BASE + (peerId.hashCode() and 0x3FF)

    /** [alert] false: a nudge within NudgeBurst's gap only updates the text, without sound or buzz. */
    fun nudge(context: Context, peerId: String, name: String, count: Int, alert: Boolean) {
        val text = if (count > 1) "${count}번 찔렀어요 · 잠깐 폰 좀 봐 주세요" else "잠깐 폰 좀 봐 주세요"
        update(context, nudgeId(peerId), NotificationCompat.Builder(context, CH_NUDGE)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("${name}님이 콕 찔렀어요")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(!alert)
            // Own group, like the alerts: a bundled child is shown silently and would lose the chime.
            .setGroup(GROUP_NUDGE)
            .setAutoCancel(true)
            .setTimeoutAfter(NUDGE_TIMEOUT_MS)
            .setContentIntent(openApp(context, peer = peerId))
            .build())
    }

    fun cancelNudge(context: Context, peerId: String) {
        runCatching { context.getSystemService(NotificationManager::class.java).cancel(nudgeId(peerId)) }
    }

    /** [peer]: open the home screen on that peer (its map card / status), whatever screen the app was left on. */
    private fun openApp(context: Context, screen: String? = null, peer: String? = null): PendingIntent =
        PendingIntent.getActivity(context, (screen to peer).hashCode(),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply { screen?.let { putExtra(MainActivity.EXTRA_SCREEN, it) } }
                .apply { peer?.let { putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_HOME).putExtra(MainActivity.EXTRA_PEER, it) } },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun alertScreen(context: Context): PendingIntent =
        PendingIntent.getActivity(context, 7,
            Intent(context, AlertActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun service(context: Context, intent: Intent, code: Int): PendingIntent =
        PendingIntent.getService(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun alertBuilder(context: Context) = NotificationCompat.Builder(context, CH_ALERT)
        .setSmallIcon(R.drawable.ic_stat)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        // Own group: otherwise Android bundles it with our other notifications ("연결됐어요" etc.),
        // and SystemUI then treats the bundled child as silent and drops the full-screen intent.
        .setGroup(GROUP_ALERT)
        .setContentIntent(alertScreen(context))
        .setFullScreenIntent(alertScreen(context), true)

    /**
     * For a ring cancelled before its countdown: startForegroundService() still owes a
     * startForeground(), but the alert notification would sound and open the full-screen alert for
     * a moment. This one is silent, on the quiet channel, and removed right away.
     */
    fun ringSkipped(context: Context): Notification = NotificationCompat.Builder(context, CH_INFO)
        .setSmallIcon(R.drawable.ic_stat)
        .setContentTitle("멈춘 요청이에요")
        .setSilent(true)
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .setGroup(GROUP_ALERT)
        .build()

    fun ringCountdown(context: Context, ui: RingUi): Notification = alertBuilder(context)
        .setContentTitle(if (ui.test) "내 폰 울려 보기" else "${ui.peerName}님이 폰을 찾고 있어요")
        .setContentText(if (ui.test) "${ui.secondsLeft}초 뒤에 소리가 울려요"
            else "${ui.secondsLeft}초 뒤에 소리가 울려요. 원치 않으면 거절하세요.")
        .addAction(0, if (ui.test) "멈추기" else "거절", service(context, RingService.intent(context, RingService.ACTION_DECLINE), 11))
        .build()

    fun ringing(context: Context, ui: RingUi): Notification = alertBuilder(context)
        .setContentTitle(if (ui.test) "내 폰 울려 보기" else "여기 있어요")
        .setContentText(if (ui.test) "${RingService.TEST_SEC}초 동안 실제와 똑같이 울려요" else "${ui.peerName}님의 요청으로 울리는 중이에요")
        .setColor(0xFFD13E2E.toInt())
        .setColorized(true)
        .addAction(0, "찾았어요", service(context, RingService.intent(context, RingService.ACTION_FOUND), 12))
        .build()

    fun locateRequest(context: Context, ui: LocateUi): Notification {
        val b = alertBuilder(context).setContentTitle("${ui.peerName}님이 내 위치를 확인하려고 해요")
        when {
            ui.locating -> b.setContentText("현재 위치를 찾는 중이에요")
            ui.ask -> b.setContentText("허용하면 지금 위치를 한 번 보내요")
                .addAction(0, "허용", service(context, LocateService.intent(context, LocateService.ACTION_ALLOW), 21))
                .addAction(0, "거절", service(context, LocateService.intent(context, LocateService.ACTION_DECLINE), 22))
            else -> b.setContentText("${ui.secondsLeft}초 뒤에 위치를 보내요. 원치 않으면 거절하세요.")
                .addAction(0, "거절", service(context, LocateService.intent(context, LocateService.ACTION_DECLINE), 22))
        }
        return b.build()
    }

    fun update(context: Context, id: Int, n: Notification) {
        runCatching { context.getSystemService(NotificationManager::class.java).notify(id, n) }
    }

    private fun info(context: Context, id: Int, title: String, text: String, screen: String? = null, peer: String? = null) =
        update(context, id, NotificationCompat.Builder(context, CH_INFO)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp(context, screen, peer))
            .build())

    fun paired(context: Context, name: String) =
        info(context, ID_INFO_BASE + 1, "${name}님과 연결됐어요", "이제 서로의 폰을 찾을 수 있어요.")

    fun locationShared(context: Context, name: String) =
        info(context, ID_INFO_BASE + 2, "${name}님에게 내 위치를 보냈어요", "누가 언제 확인했는지는 기록에서 볼 수 있어요.", MainActivity.SCREEN_HISTORY)

    fun locateRefused(context: Context, name: String, state: LocateState) = info(
        context, ID_INFO_BASE + 3, "${name}님의 위치 확인 요청",
        when (state) {
            LocateState.SNOOZED -> "요청 받지 않기 중이라 위치를 보내지 않았어요."
            LocateState.OFF -> "위치 공유를 꺼 두어서 보내지 않았어요."
            else -> "위치 권한이나 위치 서비스가 꺼져 있어 보내지 못했어요. 앱에서 설정을 확인해 주세요."
        },
        MainActivity.SCREEN_HISTORY)

    fun blockedWhileSnoozed(context: Context, name: String, ring: Boolean) = info(
        context, ID_INFO_BASE + 4, "${name}님이 폰을 찾았어요",
        "요청 받지 않기 중이라 소리를 내지 않았어요.", MainActivity.SCREEN_HISTORY)

    fun locationReceived(context: Context, peerId: String, name: String, note: ShareNote) =
        info(context, ID_INFO_BASE + 9, "${name}님: ${note.label}", "${name}님이 위치를 보냈어요. 탭해서 지도로 보세요.", peer = peerId)

    fun peerBatteryLow(context: Context, peerId: String, name: String, battery: Int, withLocation: Boolean) = info(
        context, ID_INFO_BASE + 10, "${name}님 폰 배터리가 ${if (battery >= 0) "$battery%" else "거의 안"} 남았어요",
        if (withLocation) "꺼지기 전 마지막 위치를 받았어요. 탭해서 지도로 보세요."
        else "폰이 꺼지면 울리거나 위치를 확인할 수 없어요. 충전하라고 알려 주거나, 필요하면 지금 위치를 확인해 두세요.", peer = peerId)

    /** This phone sent its location with a low-battery notice; like every location it sends, the owner is told. */
    fun batteryLocationSent(context: Context, names: List<String>) = info(
        context, ID_INFO_BASE + 11, "배터리가 부족해 내 위치를 보냈어요",
        "${names.joinToString(", ") { "${it}님" }}에게 꺼지기 전 마지막 위치를 보냈어요. 설정 → 가족에게 알리기에서 끌 수 있어요.",
        MainActivity.SCREEN_HISTORY)

    /** Neither our sound nor the phone's alarm sound would play, so the ring ended as an error (the requester is told too). */
    fun ringSoundFailed(context: Context) = info(
        context, ID_INFO_BASE + 12, "울리는 소리를 내지 못했어요",
        "이 폰에서 알람 소리를 재생하지 못해 울리기를 멈췄어요. 설정 → 내 폰 울려 보기로 소리가 나는지 확인해 주세요.",
        MainActivity.SCREEN_SETTINGS)

    /** The system installer needs one tap; [confirm] is its own screen. */
    fun updateReady(context: Context, version: String, confirm: Intent) = update(context, ID_INFO_BASE + 5,
        NotificationCompat.Builder(context, CH_INFO)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("새 버전 $version 준비됐어요")
            .setContentText("탭해서 설치하세요. 연결과 기록은 그대로 남아요.")
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, 5, confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build())

    /** Play build: a newer version is on Play; [store] opens the app's Play Store page. */
    fun storeUpdate(context: Context, version: String, store: Intent) = update(context, ID_INFO_BASE + 6,
        NotificationCompat.Builder(context, CH_INFO)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("새 버전 $version 나왔어요")
            .setContentText("탭해서 Play 스토어에서 업데이트하세요. 연결과 기록은 그대로 남아요.")
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, 6, store.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build())

    /** SoundState lifted Do Not Disturb to ring and Android did not let it put the mode back. */
    fun dndNotRestored(context: Context) = update(context, ID_INFO_BASE + 7,
        NotificationCompat.Builder(context, CH_INFO)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("방해 금지 모드를 되돌리지 못했어요")
            .setContentText("울리려고 잠시 껐던 방해 금지 모드가 꺼진 채예요. 탭해서 다시 켜 주세요.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("울리려고 잠시 껐던 방해 금지 모드가 꺼진 채예요. 탭해서 다시 켜 주세요."))
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, 8,
                Intent(android.provider.Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build())

    /** GitHub build: background update checks kept failing for days ([reason] from Updater). */
    fun updateFailing(context: Context, reason: String) =
        info(context, ID_INFO_BASE + 8, "며칠째 새 버전을 확인하지 못했어요", "$reason · 설정 → 업데이트에서 다시 확인해 보세요.", MainActivity.SCREEN_SETTINGS)

    fun updated(context: Context, version: String) =
        info(context, ID_INFO_BASE + 5, "$version 버전으로 업데이트했어요", "연결과 기록, 설정은 그대로예요.", MainActivity.SCREEN_SETTINGS)
}
