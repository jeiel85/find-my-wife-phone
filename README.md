<div align="center">

<img src="docs/assets/icon-512.png" width="112" alt="포너디 아이콘: 소파 틈에서 눈을 뜨고 내다보는 폰">

# 포너디

한 번 누르면 가족 폰이 울리는 Android 앱입니다.<br>
무음이어도 울리고, 찾으면 소리 설정은 원래대로 돌아갑니다.

[![Release](https://img.shields.io/github/v/release/jeiel85/find-my-wife-phone?color=D13E2E&label=APK)](https://github.com/jeiel85/find-my-wife-phone/releases/latest)
![Android 10+](https://img.shields.io/badge/Android-10%2B-3340A8)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-1F2235)
![E2E](https://img.shields.io/badge/종단%20암호화-P--256%20%2B%20AES--GCM-1E8A60)
[![License: MIT](https://img.shields.io/badge/License-MIT-lightgrey)](LICENSE)

[소개 페이지](https://jeiel85.github.io/find-my-wife-phone/) · [APK 받기](https://github.com/jeiel85/find-my-wife-phone/releases/latest/download/find-my-wife-phone.apk) · [프로토콜](design/PROTOCOL.md) · [설계 결정](DECISIONS.md)

</div>

![찾는 폰의 세 순간(평소, 울리는 중, 찾음)과 찾아지는 폰의 두 순간(거절할 수 있는 10초, 울리는 중)](design/hero-states.jpg)

“여보, 내 폰 어디 있는지 알아?” 하고 물을 때 바로 답하려고 만들었습니다. 이름은 “폰 어디?”를 줄인 말입니다.
두 폰을 QR로 한 번 연결해 두면, 인터넷이 되는 곳 어디서든 서로의 폰을 울리거나 위치를 확인할 수 있습니다.

첫 화면에는 큰 단추가 하나 있고, 그 뒤에서 내다보는 폰의 표정이 지금 상태를 말합니다. 답을 기다리면 두리번거리고,
상대 폰이 정말 울리는 동안에만 소리를 내고, 상대가 ‘찾았어요’를 눌렀을 때만 웃습니다.

<table>
<tr>
<td align="center"><img src="docs/assets/screens/home.webp" width="190" alt="둥근 울리기 단추가 있는 첫 화면"><br><sub>첫 화면</sub></td>
<td align="center"><img src="docs/assets/screens/ringing.webp" width="190" alt="울리는 중과 거리 눈금"><br><sub>울리는 중</sub></td>
<td align="center"><img src="docs/assets/screens/countdown.webp" width="190" alt="거절하기 단추가 있는 10초"><br><sub>받는 쪽의 10초</sub></td>
<td align="center"><img src="docs/assets/screens/found-me.webp" width="190" alt="찾았어요 단추가 있는 울림 화면"><br><sub>울리는 폰</sub></td>
</tr>
</table>

## 무엇을 하나요

| | |
|---|---|
| **울리기** | 첫 화면 가운데의 단추를 누르면 상대 폰이 알람 소리로 울립니다. 무음과 진동 모드에서도 들리고, 방해 금지 접근을 허용하면 방해 금지 중에도 울립니다. |
| **찾으면 원래대로** | ‘찾았어요’를 누르면 볼륨과 방해 금지가 울리기 전으로 돌아갑니다. 도중에 앱이 꺼지거나 재부팅돼도 다음 실행 때 되돌립니다. |
| **10초 거절 창** | 울리기 전 10초 동안 누가 찾는지 잠금 화면 위에 뜨고, 그사이 거절할 수 있습니다. 소리보다 먼저 플래시가 번쩍이고 이어서 진동해, 가까이 있으면 울리기 전에 찾기도 합니다(단계마다 끄거나 5·10·20초로 고름). |
| **요청 받지 않기** | 30분, 1시간, 3시간, 내일 아침 8시까지, 직접 끌 때까지. 상대 화면에도 받지 않는 중이라고 보입니다. |
| **위치 보기** | 받는 사람이 방법을 고릅니다: 알리고 10초 뒤 보내기(기본), 내가 허용할 때만, 보내지 않기. 보낼 때마다 알림이 뜹니다. |
| **지울 수 없는 기록** | 누가 언제 내 폰을 울리고 위치를 확인했는지 남고, 받은 요청 기록은 지울 수 없습니다. |
| **가까이 찾기** | 울리는 동안 블루투스 신호로 얼마나 가까운지, 가까워지는지 멀어지는지 보여 줍니다. 미터가 아닌 어림 구간입니다. |
| **내 위치 보내기** | ‘지금 여기 있어요’, ‘잘 도착했어요’, ‘지금 출발해요’ 중 하나와 지금 위치를 한 번 보냅니다. |
| **배터리 부족 알림** | 배터리가 15%, 5% 아래로 떨어지면 가족에게 알리고 마지막 위치도 함께 보냅니다(위치 응답이 ‘알리고 10초 뒤 보내기’일 때만). 설정에서 끌 수 있습니다. |
| **콕 찌르기** | 찾는 것이 아니라 잠깐 폰을 봐 달라고 할 때 씁니다. 상대의 무음·진동 모드와 방해 금지를 그대로 따르고, 소리는 10초에 한 번만 납니다. |
| **바로 울리기** | 홈 화면의 울리기 위젯, 바로가기 아이콘, 빠른 설정 타일, 앱 아이콘 길게 누르기로 바로 울립니다. |
| **자동 업데이트** | 하루 두 번 GitHub 릴리스를 확인하고, 해시와 서명 키가 맞는 새 버전만 설치합니다. 처음 한 번은 설치 허용을 눌러야 합니다. |
| **종단 암호화** | 중계 서버와 Google(FCM)은 메시지 내용을 볼 수 없습니다. 키는 QR 안의 일회용 비밀값으로만 만들어집니다. |

## 어떻게 동작하나요

```mermaid
sequenceDiagram
    participant H as 남편 폰
    participant R as 중계 Worker<br/>(Cloudflare + D1)
    participant F as FCM
    participant W as 아내 폰
    H->>R: POST /v1/messages {to, env(암호문)}
    R->>R: 연결된 쌍인지 · 속도 제한
    R->>F: 고우선 데이터 메시지
    F->>W: 깨우기
    W->>W: 복호화 → 10초 카운트다운 (거절 가능)
    W-->>H: ring-state: countdown → ringing
    W->>W: 알람 스트림으로 울림, 찾았어요 → 소리 설정 복원
    W-->>H: ring-state: found
```

폰은 잠들어 있어 직접 접속을 받을 수 없습니다. 그래서 같은 개발자의 PC용 앱처럼 LAN·Tailscale로 직접 붙는 대신,
작은 Cloudflare Worker가 FCM으로 상대 폰을 **깨우기만** 합니다. Worker는 “어떤 기기끼리 연결됐는지”와 푸시 토큰만 알고,
울리기인지 위치인지, 좌표·배터리·이름은 모릅니다. 자세한 이유는 [DECISIONS.md D-2](DECISIONS.md)에 있습니다.

```
android/   Android 앱 (Kotlin · Jetpack Compose · FCM · Play services location)
relay/     중계 Worker (Cloudflare Workers · D1) + 테스트
docs/      랜딩 페이지와 QR 페어링 안내 페이지 (GitHub Pages)
design/    프로토콜 문서, 아이콘·알림음 생성 스크립트
tools/     글꼴 만들기(font), Play 업로드
```

## 설치

1. 두 폰 모두 [최신 APK](https://github.com/jeiel85/find-my-wife-phone/releases/latest/download/find-my-wife-phone.apk)를 받아 설치합니다(Android 10 이상, Google Play 서비스 필요).
2. 앱에서 가족에게 보일 이름(예: 아내, 남편)을 정하고, 알림 · 잠금 화면 표시 · 방해 금지 접근 · 위치(항상 허용)를 켭니다.
   삼성 폰은 **배터리 최적화 제외**도 켜 두는 것을 권장합니다.
3. 한 폰에서 **내 QR 보여주기**, 다른 폰에서 **QR 스캔하기**. QR은 10분 동안 한 번만 쓸 수 있습니다.

릴리스마다 APK의 SHA-256을 릴리스 노트에 적습니다. 그다음부터는 앱이 알아서 업데이트합니다(설정 → 업데이트).

**GitHub APK와 Google Play 버전**은 따로 만든 빌드입니다. GitHub APK는 앱이 스스로 업데이트하고, Play 버전은 Play 스토어가 업데이트합니다
(Play 버전에는 자체 업데이트 기능과 설치 권한이 없고, 새 버전이 나오면 알려 주기만 합니다 — 누르면 Play 스토어로 이동). 둘은 같은 앱 서명을 쓰므로 한쪽에서 다른 쪽으로 **덮어 설치**할 수 있고
연결·설정도 그대로 남습니다. 직접 빌드한 APK처럼 서명이 다른 빌드는 덮어 설치할 수 없으니, 바꾸려면 지우고 다시 설치한 뒤 QR로 다시 연결하세요.

**v0.2.0 이하(옛 앱 ID `io.github.jeiel85.findmywifephone`)를 쓰고 있다면** 자동 업데이트로 넘어오지 않습니다. 옛 앱 설정 화면에
“받은 파일을 검증하지 못해 설치하지 않았어요”가 계속 보이는 것은 그 때문이에요(새 버전은 다른 앱 ID라 옛 앱이 설치를 거부함).
[최신 APK](https://github.com/jeiel85/find-my-wife-phone/releases/latest/download/find-my-wife-phone.apk)를 새로 설치해 두 폰을 QR로 다시 연결한 뒤,
옛 앱에서 **연결 해제**를 누르고 옛 앱을 지우세요(옛 앱에는 ‘서버에서 이 폰 지우기’가 없어요).

## 직접 빌드하기

중계 서버와 Firebase 프로젝트는 배포자마다 따로 둡니다.

```bash
# 1) 중계
cd relay && npm ci && npm test
npx wrangler d1 create find-my-wife-phone-relay      # 나온 id를 wrangler.toml에
npx wrangler d1 migrations apply find-my-wife-phone-relay --remote
npx wrangler secret put FCM_SERVICE_ACCOUNT < service-account.json   # Firebase 서비스 계정 키
npx wrangler deploy

# 2) 앱 — Firebase 콘솔에서 받은 google-services.json을 android/app/에
cd android && ./gradlew testGithubDebugUnitTest assembleGithubDebug -Papp.relayUrl=https://<your-worker>.workers.dev
# Play용 AAB: ./gradlew bundlePlayRelease (DECISIONS.md D-10)
```

`google-services.json`·서비스 계정 키·릴리스 키스토어는 `.gitignore`로 막혀 있어 저장소에 들어가지 않습니다.
`google-services.json` 없이 빌드하면 앱은 동작하는 척하지 않고 “푸시 설정이 없다”고 표시합니다.

## 한계

- **Android 전용**입니다. iPhone은 무음을 뚫는 알림에 Apple의 Critical Alerts 승인이 필요합니다.
- **인터넷이 필요**합니다. 집 공유기의 외부망이 끊기면 같은 집 안이어도 동작하지 않습니다.
- Google Play 서비스(FCM)가 없는 폰은 지원하지 않습니다.
- 사용자가 직접 켠 방해 금지를 Android 15+에서 앱이 끄지 못하는 경우가 있습니다. 이때도 방해 금지가 알람을 허용하면(기본값) 울립니다.

## 개인정보

중계 서버(Cloudflare D1)에 저장되는 것: 무작위 기기 ID, 토큰의 해시, FCM 토큰, 연결된 기기 쌍, 10분짜리 페어링 초대(비밀값의 해시),
요청 횟수 카운터(하루 뒤 삭제). 위치·이름·배터리·요청 종류는 저장하지도 볼 수도 없습니다.
앱을 지우기 전에 설정 → **서버에서 이 폰 지우기**를 누르면 이 폰의 기기 ID·푸시 토큰·연결이 중계 서버에서 바로 지워집니다.
누르지 않고 지운 앱의 기록은 중계 서버가 매일 정리합니다(푸시가 닿지 않은 지 30일, 또는 연결 없이 90일 지난 기기).
앱 데이터는 백업·기기 이전에서 제외되고, 비밀값은 Android Keystore로 감싸 저장됩니다.
받은 위치를 지도로 그릴 때는 그 주변 지도 조각을 OpenStreetMap 타일 서버에서 받아옵니다(지도를 열 때만).
가까이 찾기는 울리는 동안에만 블루투스로 1분마다 바뀌는 8바이트 값을 내보냅니다. 연결된 상대 폰만 알아볼 수 있고, 이름이나 기기 정보는 없습니다.
자동 업데이트(GitHub APK)는 하루 두 번 GitHub(`api.github.com`, 릴리스 다운로드)에 접속합니다. Play 버전의 새 버전 알림은
하루 두 번 폰의 Play 스토어 앱에 새 버전이 있는지 묻습니다. 둘 다 설정에서 끌 수 있습니다.

## 개발 메모

- 처음 설정: [design/FIREBASE_SETUP.md](design/FIREBASE_SETUP.md) → `scripts/finish-firebase.sh`
- 릴리스 전 실기기 체크리스트: [design/VERIFY.md](design/VERIFY.md) → `scripts/release.sh <버전>`
- 디버그 빌드에는 화면 검수용 `DemoActivity`가 있습니다(릴리스 빌드에는 포함되지 않음):
  `adb shell am start -S -n com.jeiel85.ponerdi.debug/io.github.jeiel85.findmywifephone.DemoActivity --es state ringing`
- 디버그 빌드는 `com.jeiel85.ponerdi.debug`로 따로 깔리고 푸시 없이 돕니다. 푸시까지 시험하려면 `-Papp.debugSuffix=`로 빌드합니다([D-16](DECISIONS.md)).
- 화면을 PC에서 뜨기(폰이 필요 없음): `./gradlew :app:testGithubDebugUnitTest --tests '*ScreensTest*' -Pshots=idle,alert-ringing@tab` → `app/build/shots`
- 에뮬레이터 시험 도구(사용법은 각 파일 첫머리):
  - `scripts/check-self-update.sh` — 릴리스 직후, 이전 GitHub 버전이 새 릴리스로 스스로 업데이트되는지 확인
  - `scripts/e2e-requester.py` — 로컬 중계(`wrangler dev --var TEST_OUTBOX:1`)와 가짜 폰(`relay/tools/fake-peer.mjs`)으로
    요청자 쪽 '울리기 → 그만 울리기' 흐름 확인
- 중계 감시: `.github/workflows/relay-health.yml`이 30분마다 `/v1/health`(D1·FCM 키 확인)를 부르고, 세 번 연속 실패하면
  실행이 실패해 GitHub가 메일로 알립니다. 저장소에 60일 동안 활동이 없으면 GitHub가 예약 실행을 끄니 Actions에서 다시 켜세요.
  개별 푸시 실패(`fcm send failed`/`threw`)와 오류는 Cloudflare 관찰 가능성 › 모니터(베타)의 이상 감지
  ‘포너디 중계 푸시 실패·오류’가 1분마다 Workers 로그의 warn·error 수를 보고, 5분에 2건 이상 튀면 메일로 알립니다.
  오류 내역은 Cloudflare 대시보드의 Workers 로그(observability)에서 봅니다.
- 폰 캐릭터: 앱은 `ui/Buddy.kt`가 코드로 그리고, 어떤 상태에 어떤 표정인지는 `ui/Mood.kt`가 정합니다. 소개 페이지의 그림은 `python design/make_buddy.py`.
- 아이콘: 원본은 `design/icon/ponerdi.svg`(앞 층만은 `ponerdi-fg.svg`). 864×864로 떠서 `back.png`·`front.png`에 두고 `python design/make_icons.py`로 모든 크기를 만듭니다.
- 스토어 그림과 이 문서의 화면: `store/make_store_assets.py` 첫머리의 순서대로.
- Play 선언 정합: CI의 `scripts/check-declarations.py`가 권한·포그라운드 서비스·위치 안내 문구 변경을 잡습니다
  (바뀌면 [store/play-declarations.md](store/play-declarations.md)를 Play Console과 대조한 뒤 `--update`).

### 릴리스

1. 실기기 체크리스트([design/VERIFY.md](design/VERIFY.md))를 통과하고 `CHANGELOG.md`에 `## v<버전> — <날짜>` 항목을 쓴 뒤
   `scripts/release.sh <버전>` — GitHub APK 릴리스를 내면서 태그 `v<버전>`을 만듭니다.
2. 그 태그로 `.github/workflows/play-release.yml`이 돌아 Play용 AAB(play flavor)를 빌드하고, 시험·업로드 키 지문을 확인한 뒤
   **내부 테스트**와 **비공개 테스트(Alpha)**에 같은 버전을 올립니다(Alpha는 Google 검토 후 공개). 프로덕션에는 올리지 않습니다.
   출시 노트는 CHANGELOG 그 버전의 목록에서 500자까지 가져옵니다. 비밀값은 GitHub 환경 `play`에만 있고,
   실행마다 jeiel85가 Actions 화면에서 **승인**해야 시작합니다(main 브랜치·`v*` 태그에서만).
3. Play에는 **CI만 올립니다.** 같은 버전을 로컬(`scripts/play-bundle.sh` + Play Console이나 `play-publish` 스킬)로 또 올리지 마세요 —
   이미 쓴 versionCode는 다시 올릴 수 없어 CI가 내부 테스트 업로드에서 실패합니다. `scripts/play-bundle.sh`는 로컬 빌드 확인용으로 남겨 둡니다.
4. 태그 실행이 실패했으면 고친 뒤 Actions › Play release › Run workflow에서 같은 버전으로 다시 돌립니다.
   `dry_run`을 켜면 빌드·서명 확인·트랙 조회까지만 하고 올리지 않습니다. 이미 내부 테스트에 올라가 Alpha만 실패했으면
   `pwsh tools/play-publish.ps1 -PackageName com.jeiel85.ponerdi -Track alpha -ExpectedVersionCode <코드>`로 그 트랙에만 붙입니다.

GitHub 릴리스 워크플로는 따로 없어(`release.sh`가 로컬에서 냄) 같은 태그로 두 번 도는 일은 없습니다. `ci.yml`은 PR·main 푸시에서
디버그 빌드만 합니다. `tools/play-publish.ps1`은 전역 `play-publish` 스킬 스크립트의 복사본이라, 고칠 때는 원본과 함께 맞춥니다.

## 라이선스

[MIT](LICENSE). 글꼴 `ponerdi_sans`는 [Pretendard](https://github.com/orioncactus/pretendard)에서 쓸 글자만 남긴 것으로 [SIL OFL 1.1](android/app/src/main/assets/licenses/Pretendard-OFL.txt)을 따릅니다.
