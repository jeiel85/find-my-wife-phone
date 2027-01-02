#!/usr/bin/env bash
# 에뮬레이터에서 디버그 앱을 띄워, PC의 단위 시험으로는 볼 수 없는 두 가지를 확인한다(.github/workflows/ci.yml).
#   1. 거실과 쿠션 밑이 진짜 안드로이드 GL에서 그려지는가(PC 시험은 정지 그림만 본다)
#   2. '내 폰 울려 보기'가 그 그림 위에서 먼저 번쩍이고(소리 없이), 그다음 울리고, 멈추면 알람 볼륨이 돌아오는가
# 디버그 판은 푸시 없이 도므로 중계 서버에 아무것도 보내지 않는다. 화면은 smoke/ 에 남긴다.
# 에뮬레이터가 사라지면 adb는 스스로 멈추지 않는다. 그래서 모든 호출에 시간을 정해 둔다.
set -u
PKG=com.jeiel85.ponerdi.debug
DEMO=$PKG/io.github.jeiel85.findmywifephone.DemoActivity
APK=android/app/build/outputs/apk/github/debug/app-github-debug.apk
mkdir -p smoke

adbt() { local s=$1; shift; timeout "$s" adb "$@"; }
fail() {
  echo "::error::$1"
  adbt 30 exec-out screencap -p > smoke/fail.png
  echo "-- 죽은 것들(전체 기록은 smoke/logcat.txt)"
  grep -aE "FATAL EXCEPTION|E AndroidRuntime: Process:| F DEBUG | F libc |WATCHDOG|has died" smoke/logcat.txt | tail -n 60
  echo "-- 기록의 끝"; tail -n 5 smoke/logcat.txt | cut -c1-200
  echo "-- 켜진 지(초). 점검보다 짧으면 가상 기기가 다시 켜진 것"; adbt 30 shell cat /proc/uptime
  exit 1
}
# 앱을 강제로 죽이며(-S) 넘기지 않는다. GL을 그리는 중에 죽이면 가상 기기가 통째로 다시 켜질 때가 있다.
# 앱이 스스로 방을 정리하고 다음 화면을 여는 길이라, 그 정리도 함께 시험된다.
show() { adbt 90 shell am start -W --activity-clear-task -n "$DEMO" --es state "$1" > /dev/null || fail "$1 화면을 열지 못함"; }
pid() { adbt 30 shell pidof "$PKG" | tr -d '\r'; }
shot() { adbt 30 exec-out screencap -p > "smoke/$1.png"; }
alarm() { adbt 30 shell cmd media_session volume --stream 4 --get | tr -d '\r' | sed -n 's/.*volume is \([0-9]*\).*/\1/p'; }

# 글자가 보일 때까지 기다린다. 느린 에뮬레이터에서는 uiautomator가 가끔 빈 화면을 본다.
find_text() {
  local try at
  for try in $(seq 1 "$2"); do
    # 실패하면 앞서 적은 파일이 남아 옛 자리를 읽게 되므로 먼저 지운다.
    adbt 60 shell "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml" > /dev/null 2>&1
    at=$(adbt 30 shell cat /sdcard/ui.xml 2>/dev/null | tr '>' '\n' | grep -F "text=\"$1\"" | head -n 1 \
      | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
    [ -n "$at" ] && { echo "$at"; return 0; }
    sleep 1
  done
  return 1
}
press() { adbt 30 shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); }  # 왼쪽 위 오른쪽 아래
ring_started() { adbt 30 shell dumpsys activity services "$PKG" | grep -q "ServiceRecord.*RingService"; }
# 설정 맨 아래의 '울려 보기'(줄 이름이 아니라 그 옆의 단추)를 누른다. 걸쳐 보이기만 해도 찾아지지만 거기를 누르면
# 내비게이션 바가 받으므로, 다 올라온 것을 본 바로 그 자리를 누른다. 그사이 목록이 밀려 빗나갔으면 다시 찾는다.
ring_test() {
  local at
  for _ in $(seq 1 12); do
    at=$(find_text "울려 보기" 1)
    if [ -z "$at" ]; then
      adbt 30 shell input swipe 270 900 270 400 400; sleep 1
    elif [ "${at##* }" -ge 1050 ]; then
      adbt 30 shell input swipe 270 800 270 550 1200; sleep 1
    else
      # shellcheck disable=SC2086
      press $at
      for _ in $(seq 1 6); do ring_started && { echo "울려 보기를 누름($at)"; return 0; }; sleep 0.3; done
      echo "눌렀으나 시작되지 않아 다시 찾음($at)"
    fi
  done
  return 1
}

adbt 120 wait-for-device || fail "에뮬레이터에 닿지 않음"
# 시스템이 통째로 다시 뜨면 그 전의 기록이 사라지므로 처음부터 받아 적는다.
timeout 900 adb logcat -v threadtime > smoke/logcat.txt 2>&1 &
trap 'kill %1 2> /dev/null' EXIT
adbt 300 install --no-streaming -r "$APK" || fail "설치 실패"
adbt 30 shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2> /dev/null
# 손가락 자리를 이 크기로 적어 두었다(ci.yml이 처음부터 이 크기로 켠다).
size=$(adbt 30 shell wm size); echo "$size"
case $size in *540x1200*) ;; *) fail "점검 준비 실패: 화면이 540x1200이 아님" ;; esac

for s in idle sent countdown ringing nearby found located alert-countdown alert-ringing alert-ask; do
  show "$s"
  sleep 6
  shot "$s"
  now=$(pid)
  [ -n "$now" ] && [ "${first:=$now}" = "$now" ] || fail "$s 화면에서 앱이 죽음"
done
grep -aE " (Room|AndroidRuntime) *: " smoke/logcat.txt > smoke/room.txt; grep -a " Room *: " smoke/room.txt
grep -q "home 첫 장면" smoke/room.txt || fail "거실이 그려지지 않음"
grep -q "den 첫 장면" smoke/room.txt || fail "쿠션 밑이 그려지지 않음"
# 우리 앱의 오류만 본다. 시스템 화면(systemui)이 혼자 죽었다 살아난 것은 앱의 일이 아니다.
grep -qE "그리지 못함|만들지 못함|Process: $PKG" smoke/room.txt && fail "그리다 오류가 남"

# 소리를 내는 길은 진짜다(에뮬레이터는 -noaudio로 돈다).
# 울림은 최대의 60%에서 시작해 커진다. 미리 낮춰 두어야 올린 것이 보이므로, 정말 낮아졌는지 보고 시작한다.
# 판마다 먹는 명령이 달라 둘 다 쓴다.
for _ in 1 2 3 4 5; do
  adbt 30 shell cmd media_session volume --stream 4 --set 2
  [ "$(alarm)" = 2 ] && break
  adbt 30 shell cmd audio set-volume 4 2
  sleep 1
  [ "$(alarm)" = 2 ] && break
done
before=$(alarm)
[ "$before" = 2 ] || fail "점검 준비 실패: 알람 볼륨을 낮추지 못함(지금 $before)"
show settings
lights=$(adbt 60 shell dumpsys media.camera | grep -a -A1 "android.flash.info.available " | grep -ac "TRUE")
ring_started && fail "점검 준비 실패: 누르기 전에 벌써 울리는 중"
ring_test || fail "'울려 보기'를 눌러 울림을 시작하지 못함"
# 소리가 나기 전에 번쩍임 3초, 진동 3초(RingService.TEST_STEP_SEC). 시스템이 적는 손전등 기록으로 센다.
if [ "$lights" -gt 0 ]; then
  flashes=0
  for _ in $(seq 1 15); do
    flashes=$(grep -ac "onTorchStatusChangedLocked.*newStatus=2" smoke/logcat.txt); [ "$flashes" -ge 2 ] && break; sleep 0.3
  done
  quiet=$(alarm)
  echo "소리 앞: 번쩍임 ${flashes}번, 알람 볼륨 $quiet"
  [ "$flashes" -ge 2 ] || fail "소리가 나기 전에 번쩍이지 않음"
  [ "$quiet" = "$before" ] || fail "번쩍이는 동안 벌써 소리를 올림(지금 $quiet)"
else
  echo "소리 앞: 이 가상 기기의 카메라에는 플래시가 없어 번쩍임은 보지 못함"
fi
shot ring-test-lead
# 이어지는 울림은 5초다. 느린 에뮬레이터에서 놓치지 않게 오를 때까지 거듭 읽는다.
during=$before
for _ in $(seq 1 30); do during=$(alarm); [ "${during:-0}" -gt "$before" ] && break; sleep 0.3; done
shot ring-test
echo "알람 볼륨: 처음 $before, 울리는 중 $during"
[ "${during:-0}" -gt "$before" ] || fail "울려 보기가 알람 볼륨을 올리지 않음"
# 보이면 바로 누르고, 찾는 사이에 저절로 끝났으면 그대로 둔다. 어느 쪽이든 볼륨은 돌아와야 한다.
if at=$(find_text "멈추기" 1); then
  echo "멈추기를 누름"
  # shellcheck disable=SC2086
  press $at
else
  echo "저절로 끝남"
fi
for _ in $(seq 1 20); do after=$(alarm); [ "$after" = "$before" ] && break; sleep 1; done
echo "끝난 뒤 $after"
[ "$after" = "$before" ] || fail "알람 볼륨이 돌아오지 않음"
echo "통과"
