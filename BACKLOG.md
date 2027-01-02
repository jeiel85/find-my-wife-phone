# Backlog

완료된 작업을 다시 열지 않고, 범위 밖 개선점을 여기 모읍니다. 형식: 무엇을 · 왜 · 영향 범위.

- [ ] 인터넷이 끊긴 집에서의 LAN 직접 경로(NSD + 앱이 깨어 있을 때만) · 외부망 장애 시 동작 안 함(D-2) · 중계 없이 동작하는 보조 경로
- [ ] 울림 소리 선택(기본 알림음 외) · 취향 · RingService
- [ ] 영어 UI · 외부 공개 시 · strings 리소스로 문구 이동
- [ ] 업데이트 후 바뀐 점 보기 · 설치 뒤에는 릴리스 노트를 다시 볼 곳이 없음 · `SettingsScreen` 업데이트 섹션
- [ ] 매일 받지 않는 시간(취침 시간 반복) · 지금은 한 번씩만 설정 가능 · `Settings`, `Hub.onRingRequest`, 상태에 일정 싣기
- [ ] 분실 모드 메시지(상대 잠금 화면에 연락처·전화 버튼) · 밖에서 잃어버렸을 때 주운 사람이 연락할 길 · 새 메시지 타입 + AlertActivity — ★2
- [ ] 울리기 위젯에 상대 배터리·마지막 응답 보이기 · 1.0.0 위젯은 울리기만 함(옛 값이 남을 수 있어서, D-17) · 값의 시각을 함께 적는 방법부터 · `quick/RingWidget`
- [ ] 정해 둔 시간 실시간 위치 공유(내가 시작, 15분·1시간) · ‘내 위치 보내기’의 연장 · 포그라운드 위치 서비스, 중계 한도
- [ ] 콕 찌르기 도착 확인 · 지금 ‘콕! 보냈어요’는 중계 수락까지만 뜻하고, 상대가 1분 안에 못 받으면 조용히 사라짐(#35) · 새 응답 메시지 타입(옛 0.6.0은 모름) + `Hub.onNudge`, `NudgeOut`, `ui/Nudge.kt`
- [ ] CI에서 Android lint(적어도 `NewApi`) 돌리기 · minSdk 29인데 API 31 클래스(`VibratorManager`)를 그대로 참조해 Android 10–11에서 울릴 때 앱이 죽은 결함(#31)을 lint는 잡았지만 CI에 lint가 없음. 지금 `lintGithubDebug`는 기존 오류 2건(`Updater.kt` MissingPermission, `Onboarding.kt` StateFlowValueCalledInComposition)으로 실패하므로 그 둘을 먼저 정리 · `.github/workflows/ci.yml`, `app/build.gradle.kts` lint 블록
