v1.0.0(밤의 거실 화면, 벨 위젯)에서 드러난 견고성 개선 후보입니다. 형식: 무엇을 · 왜 · 영향 범위.

- [ ] 울림 화면을 울림 서비스와 다른 프로세스로 · 그래픽 드라이버가 앱째로 죽으면 울림도 끊김. 지금은 첫 화면에서 그려 본 폰만 울림 화면에 방을 그려 위험을 줄였을 뿐이고, 그려 본 뒤에 죽는 경우는 남음 · `ring/RingService`, `ui/AlertActivity`, `scene/RoomLatch`
- [ ] 잠긴 폰에서 단추가 보이기까지 걸린 시간 기록 · CPU로 그리는 에뮬레이터에서만 0.4~0.6초로 봤고 실제 폰의 값은 모름 · `ui/AlertActivity`
- [ ] 실제 폰에서 첫 화면의 발열과 프레임 · 느리면 그리는 크기를 줄이지만 기준(25ms)은 짐작한 값 · `scene/RoomView.watch`
- [ ] 푸시까지 잇는 두 판 시험 자동화 · CI에는 Firebase 설정이 없어 FCM 도착부터는 사람이 봐야 함. 지금은 가짜 0.6.1 폰과 HTTP까지만 오감 · `MixedVersionTest`, `scripts/e2e-requester.py`
- [ ] 첫 화면도 화면 확대·큰 글자·두꺼운 상태 표시줄을 겹쳐 시험 · 울림 화면 제목이 작은 화면에서 잘리던 것을 에뮬레이터 그림에서야 찾음 · `ui/HomeScreen`, `AlertScreenTest.theHeadlineIsNeverCutOff`
- [ ] 벨 위젯을 삼성 홈 화면에서 확인 · 크기, 재부팅 뒤 유지, 연결 해제 뒤 표시를 실제 런처에서 본 적이 없음 · `quick/RingWidget`
