# Tube AIO · Banana Linux 개발 브랜치

Android 앱을 그대로 실행하는 방식이 아니라 Tube AIO의 편의 기능과 화면 디자인을 BananaOS ARM64 Linux에 재구성하는 별도 개발판. Android `app/`과 다른 계정이 작업 중인 BananaLinux-Duo 메인 브랜치는 수정하지 않는다.

## 현재 실제 검증 범위

- 로컬 루프백 개발 호스트와 두 화면 UI 프리뷰. 외부 동영상 ID/HTTPS 링크를 받아 공식 YouTube IFrame 플레이어를 표시한다. 자동 재생, 음원 추출, 무단 저장, 광고/보호 장치 우회는 하지 않는다. 실제 YouTube 네트워크 재생과 ARM64 기기 출력은 아직 확인하지 않았다.
- 선택적 private Unix socket `--control-socket`은 동일 UID/root supervisor의 `configure`, `close`, `snapshot`만 허용한다. 실제 하단 사용 여부·믹서 gain은 여기에서 읽을 수 있고 웹에서 모드를 강제할 수 없다.
- 모드 계약: 독립 앱은 상단 영상, 하단 검색/탐색/재생 관리. 단일 화면 게임은 상단과 패드 그대로, 하단만 Tube AIO. 듀얼 화면 게임은 열기 거부. 게임 종료·하단 회수 때 이전 영상 인스턴스를 제거하고 게임 음량을 되돌린다. OS에서 보낸 화면 소유권만 신뢰해야 한다. `--preview`의 가상 게임 화면은 데스크톱 시험 전용이다.
- `게임만 / 유튜브만 / 둘 다` 및 개별 볼륨의 상태와 전환 계약. 공식 영상 재생 UI의 영상 볼륨과 게임 믹서의 별도 gain을 구분한다. `native/audio_mix.hpp`는 소스별 PCM16 믹싱·클리핑·10ms(48kHz) 전환 램프를 구현하고 숫자 버퍼로 시험한다. **아직 실제 게임 PCM을 가져오거나 ALSA 장치를 열지 않는다.**
- 기본 색상은 Android MainActivity 팔레트(`0f0f0f`, `252525`, `ff4157`)를 유지. 홈·쇼츠·보관함·기록 액션에 대한 프리뷰만 마련했고 실제 피드/검색 API/구독·기록 저장 및 다국어 UI 이식은 후속 작업이다.

## 실행 · 시험 (개발 PC)

```sh
python3 banana/preview.py --preview
# http://127.0.0.1:8765/?panel=preview
# ?panel=top / ?panel=lower 로 각각의 독립 화면 프리뷰
PYTHONPATH=banana python3 -m unittest discover -s banana/tests -v
g++ -std=c++17 -Wall -Wextra -Werror banana/tests/audio_mix_test.cpp -o /tmp/tube-mix-test && /tmp/tube-mix-test
node --check banana/web/app.js
# 선택: Playwright + Chromium 설치 환경에서 실제 UI 전환 (외부 트래픽 전부 차단)
python3 banana/tests/browser_smoke.py  # Chromium/Playwright 브라우저를 별도로 설치한 PC
```

## 참조한 소스 및 구현 방향

- [Tube-AIO Android](https://github.com/dj5927/Tube-AIO/tree/aac8a089b38a3a4d5938d3e4c99ca9029cce4880): Java17/Media3 1.9.2/NewPipeExtractor 0.27.1/ML Kit는 Android 전용 의존성이 있다. UI, Tube-AIO의 로컬 프로필·이어보기·구독·관심 분류 UX를 별도 구현한다. Android 파일은 변경하지 않음.
- [BananaTube](https://github.com/richarddoo/BananaTube) (MIT): C++17 SDL2, libmpv OpenGL render API, 상/하단 각각의 창과 evdev 터치가 검증 방향의 좋은 참고다. RG DS Plus에서 독립 앱으로 설계되어 양쪽 화면을 점유하며 기존 KMS·lid 변경 로직을 게임 동시 모드에 그대로 가져오면 안 된다. 이 브랜치에는 BananaTube 코드/바이너리/추출기를 복사하지 않았다.
- [BananaBrowser](https://github.com/belzerra/BananaBrowser) (MIT): WPE WebKit + EGL + Dear ImGui의 실제 이식 방식, DMA-BUF/SHM 이중 경로. RG DS Mali용 구현이므로 Adreno 지원은 새로 검증한다. WPE의 최신 내장 플랫폼 API(`WPEPlatform`)도 후보이며, 먼저 실제 Buildroot/Adreno에서 가벼운 공식 플레이어가 실행되는지 측정한다.
- [BananaLinux-Duo](https://github.com/dj5927/BananaLinux-Duo): `docs/DUOLITE-DISPLAY-ADAPTER.md`, `docs/DUOLITE-LAUNCH.md`, `ui/src/leaseshim.c`, `docs/DUOLITE-AUDIO-HANDOFF-BETA.md`. 기존 독립 앱 `run-store-app`은 두 화면을 점유하고, 게임은 상단 DRM lease를 사용하며 BananaUI가 하단을 유지한다. 게임 중에 기존 독립 앱 런처나 DRM master 획득을 재사용하지 않는다.

## 다음 단계 (실제 장치, 별도 소스 작업)

1. Buildroot 패키지로 WPE/WebKit·GStreamer·H.264/VP9 hardware decode와 DMA-BUF 경로의 ARM64 설치 크기/사용 RAM/프레임 확인. 공식 YouTube Player API로 표시되는 영상만 테스트한다. YouTube의 [IFrame API](https://developers.google.com/youtube/iframe_api_reference), [최소 기능 요구](https://developers.google.com/youtube/terms/required-minimum-functionality), [개발자 정책](https://developers.google.com/youtube/terms/developer-policies)에 맞게 출처, 표시 중인 플레이어와 조작·광고를 유지한다. 별도 인증된 YouTube 메타데이터 제공 경로는 사용자 UI를 보존하며 후속 검토한다. 로컬 등 이용 권한이 있는 media의 libmpv 재생은 별도 모듈로 추가 가능.
2. 독립 앱용 상/하단 컨텍스트와 게임용 하단-only 컨텍스트를 하나의 player session으로 연결. BananaUI가 하단 소유권을 가진 상태에서는 WPE 출력 offscreen DMA-BUF/공유버퍼를 받아 표시하는 방식을 우선하고, 필요 시 정확한 하단 전용 DRM lease를 새로 구현한다. 상단 game lease·gamepad를 건드리지 않는다. Native host가 mode/ownership/close event를 주고 웹 프리뷰의 가상 상태 변경은 운영에서 차단한다. F 메뉴, 종료, suspend, screen reclaim, crash 복구 테스트.
3. Audio broker: 현재 bananad의 `/run/banana/asound.conf`는 `hw:card,pcm` 또는 speaker EQ plugin 직접 경로이며 dmix가 없는 것을 소스에서 확인했다. 따라서 무작정 두 앱이 ALSA default를 동시에 열지 않도록 한다. 실제 ALSA route 동시 열기 테스트 후 게임과 Tube AIO를 별도 stream으로 한 번만 decode/mix해 하드웨어 PCM을 단일 소유한다. 48kHz stereo로 정규화, 개별 gain/clip·전환 램프, 게임만/영상만/둘 다 실시간 조절. 게임 audio underrun, input latency, 영상/음성 sync와 lid resume을 측정. 음원 분리 경로 미지원 frontend는 둘 다 제한하고 기존 게임 소리를 보존한다.
4. 실제 기기별 단일/듀얼 화면, 게임 FPS/멀티미디어 성능 확인. 게임 중 기본 재생 화질은 360p/480p 후보이며 720p/1080p 사용 가능 여부를 실측. 앱 단독모드는 상단 고해상도 지원 조건 확인. RG DS/Plus와 Duo 계열의 정확한 패널 크기/회전/드라이버/메모리를 별도 테스트한다.

이 개발 브랜치는 독립적인 첫 구현이며 아직 설치용 BananaOS 패키지, 기기의 실제 DRM/ALSA 연동, 게임 동시 재생 완성 또는 OTA를 의미하지 않는다.

### 개발환경 검증 기록

2026-12-25: Python 세션/API/host 정책 6개, C++ PCM 믹서 테스트, JavaScript 구문 검증 통과. 실제 브라우저 자동화는 현재 개발환경에 Chromium 바이너리가 없고 공식 Playwright 다운로드 403, 클라우드 브라우저가 개발 호스트 루프백에 접근하지 못해 미검증이다. 브라우저 smoke는 차기 정상 PC에서 실행할 수 있도록 포함했다. Unix domain socket 실연결도 현재 클라우드에서 AF_UNIX 생성 자체가 EPERM으로 차단되어 순수 peer-UID/호스트 명령 정책만 테스트했고, 전송 테스트 1개는 스킵했다.

### RG DS 우선 네이티브 개발 경로

`native/rgds_wpe.cpp`는 SDL2 두 개의 640×480 KMS 출력과 WPE FDO SHM 웹 뷰를 연결하는 첫 독립 실행 호스트이다. `make -C banana/native` 후 `--self-test`로 오프라인 HTML 첫 프레임, `--rgds-standalone` 모드에서만 두 화면을 열 수 있도록 설계했다. 게임 중 모드는 이 실행 파일을 직접 띄우지 않고 BananaUI에서 별도의 하단 공유버퍼/lease 경로를 구현할 때만 연결한다. SGX/DRM master 강제 획득, 시스템 볼륨/부팅 설정 수정 없음. SHM은 최초 검증 경로이며 실제 성능 확인 후 GPU zero-copy를 추가한다. `banana-rgds-native.yml`은 ARM64 Debian 빌드·headless 로컬 프레임 검증만 한다; 설치용 패키지나 실제 게임 병행 검증이 아니다. BananaBrowser의 MIT FDO API 사용 관례를 참고했다. 제3자 저작권 고지: Copyright (c) 2026 Anderson Leonardo (belzerra), [MIT 원문](https://github.com/belzerra/BananaBrowser/blob/main/LICENSE). SDL2/WPE/Wayland의 별도 라이선스는 실제 패키징 단계에서 동봉한다.

첫 ARM64 검증(51715585570)은 실제 컴파일/링크와 정책 테스트 성공, Docker 내부 비특권 bubblewrap namespace 제한으로 headless 실행만 실패했다. 새 검증은 호스트 Docker의 별도 네트워크 없는 읽기전용·권한 제거 컨테이너, 비특권 사용자로 고정 HTML을 렌더링하며 픽셀 색상까지 확인한다. 이 **합성 오프라인 self-test 한정** WebKit 내부 sandbox 예외를 사용한다. 실제 독립 브라우징은 해당 예외 환경변수가 있으면 거부하도록 유지한다. 기기 설치·온라인 재생에서는 예외를 사용하지 않는다.

RGDS 실제 게임 패널/오디오 연결점은 [RGDS-INTEGRATION.md](docs/RGDS-INTEGRATION.md)에 기록했다. `native/mix_bus.hpp`는 실시간 믹서의 별도 bounded stream 버퍼와 오디오 gain 변경 정책을 추가하며 `tests/mix_bus_test.cpp`는 별도 스레드 20,000 프레임 순서/누락과 믹싱을 확인한다. 하드웨어 PCM broker는 아직 연결하지 않았다.
