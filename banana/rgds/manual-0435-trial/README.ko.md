# RG DS / RG DS Plus 0.8.0.43.5 터치 시험판

.43.4 실기에서 두 패널 WPE DMA-BUF 첫 프레임 출력과 실제 UI 표시 확인. 터치 입력 불능 제보를 확인했다. 고정 SDL 2.32.10 evdev에서 터치 이벤트의 windowID는 항상 0이고 touchId는 SDL의 입력 fd다. 기존 owner는 windowID만 비교해 이벤트를 버렸다.

새 owner는 SDL의 이미 열린 입력 fd와 sysfs를 확인하고, 정확한 두 기종 DTB의 GT911 I2C3(상단)·I2C5(하단) 경로로 출력 패널을 선택한다. Plus는 하단만 터치 지원. 커널의 기존 방향 보정 유지. 각 패널의 첫 contact ID를 추적하고 추가 손가락은 무시해 press/release가 꼬이지 않게 한다. 기존 비특권 브라우저 IPC와 GPU/폰트/커널/SD 런타임은 그대로 유지한다. 최초 실제 터치 전달 로그: `Tube owner: touch routed panel=...`.

## 설치
기존 .43.4에서 기종에 맞는 .43.5 `update.tar` 파일만 SD `banana/updates`에 넣고 로컬 업데이트한다. **.43.4의 런타임 ZIP이나 SD 카드를 교체할 필요 없다.** 실기 터치 입력 및 재생 검증은 아직 대기 중. 공개 OTA는 변경하지 않는다.
