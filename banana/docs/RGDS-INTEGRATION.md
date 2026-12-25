# RG DS 실제 연결 순서 (Duo 메인 변경 금지)

근거: RGDS 사용자 저장소 `dj5927/BananaLinux`의 main tree `68c50cf057f88a7c596839e26c0acea32e3a907c` 읽기 전용 확인. 새 Tube-AIO의 `banana-linux` 브랜치에서 먼저 확인한다. 실제 사용자 펌웨어를 아직 수정하지 않는다.

## 하단 패널 소유권

- `ui/src/main.cpp`: `runGame()`만 game panel 소유권과 `BottomIdle`을 관리한다. 기존 F 메뉴·저장·로드·게임 세션 복구 우선.
- `ui/src/settings_gamepanel.cpp`: `Settings::gameTouch()`는 640×480 논리 좌표, 5/6개 메뉴 타일, 게임 companion 및 키보드 전용 입력 경로를 갖고 있다. 새 영상 버튼은 기존 타일 hit box를 바꾸지 않는 별도 작은 진입점/닫기 진입점으로 계획한다. 게임 소유 정보가 없거나 양쪽 화면 게임이면 숨긴다.
- `system/rootfs/usr/libexec/banana/run-retroarch`: `BANANA_DRM_LEASE_FD`가 있을 때 상단 독점 lease로 플레이, 기존 `BANANA_RA_CMD` FIFO가 하단 메뉴 명령을 처리한다. 그래서 일반 `run-store-app`이나 양쪽 SDL 창 구동을 게임 도중 재사용하면 안 된다. BananaUI가 하단 canvas에 WPE offscreen 의 프레임을 표시하는 방법을 우선한다. 프로세스 종료 또는 F 메뉴 진입 시 기존 하단 프레임/입력 복구, 게임 lease 유지. DMA-BUF를 검증할 때까지 bounded SHM을 고정 해상도로만 사용한다.
- `native/rgds_wpe.cpp`는 독립 앱 전용이며 게임 중 창 생성 요청을 거부한다. Linux supervisor protocol (`host_control.py`)은 same UID/root Unix socket으로 mode/close/snapshot을 받고 앱은 상단 게임 프레임·패드를 잡지 않는다. 실제 BananaUI에서 하단 framebuffer/IPC 제어를 붙이기 전까지 in-game은 프리뷰뿐이다.

## 오디오 경로

RGDS `system/bananad/bananad.c`의 1150–1190 근처에서 `/run/banana/asound.conf`를 갱신한다. 기본 재생은 `hw:<card>`, `banana_eq`를 거친 `hw:<card>` 또는 BlueALSA이며 48kHz S16 stereo. **두 프로세스가 이 장치를 각각 열면 실패할 수 있으므로 단순한 마스터 볼륨 제어로 해결하지 않는다.**

목표: 단일 PCM 소유자, 게임·유튜브 두 입력을 별도 stream으로 받아 48kHz stereo로 정규화, 10ms 정도 gain 승하강을 거쳐 둘 다 동시 출력. 유튜브 음량은 공식 플레이어 제어, 하드웨어 믹서에서 소스를 분리해 추가 gain이 필요하면 각 stream의 기준 음량 정책을 명확히 한다. `AudioMix` 및 `MixBus`는 C++17 순수 로직으로 회귀시험 가능한 부분이다. `MixBus`는 두 독립 bounded SPSC ring, single output consumer, 한 atomic gain pair, zero-fill/underrun+overrun 카운터, output thread에서 메모리 할당 0을 제공한다. 실제 PCM capture/ALSA plug는 아직 연결되지 않았다.

실행 단계:
1. 프로그램 실행 전부터 game PCM을 소유자/브로커로 라우팅할 준비. 게임 측 프로세스의 격리된 config 또는 emulator-specific audio device 설정을 사용, 전역 `/etc/asound.conf`/route를 바꾸지 않는다. 영상 측 WebKit/GStreamer 역시 별도 stream.
2. 브로커만 현행 bananad가 정한 output PCM 및 speaker EQ를 소유. 헤드폰/스피커/BT route change를 감지하면 한 소유자만 정리하고 재연다. 실패하면 게임 소리를 유지/복구하고 영상 소리 동시 재생만 중단.
3. `게임만 / 유튜브만 / 둘 다`는 source gain pair, 별도 슬라이더, 부드러운 ramp. 테스트 순서: 빈 input으로 silence, 게임만/영상만/둘 다, overrun/underrun, 각 stream 음량 분리, pause/return, 포화, 녹음 비간섭. 실제 48kHz 각 게임·GStreamer clock 동기 상태 및 하드웨어 latency, sleep/resume 확인.
4. 게임 중 영상 해상도·프레임은 RGDS Mali/RK3566 성능으로 실측한다. 프레임 드랍이나 RAM 부족 시 영상 360p/480p 또는 기능 비활성, 기존 게임의 속도를 유지. 사용자 동시 화면이 필요한 목적이므로 하단이 숨겨지면 영상도 중단한다.

다음 실제 코드 이식 대상은 독립 네이티브 호스트 검증이 통과한 후 따로 review branch를 사용한다. 다른 계정이 진행 중인 Duo 펌웨어 및 RGDS 기존 안정 OTA를 자동 변경하지 않는다.

## RG DS 보안상 실제 런타임 선행 조건 (2026-12-25)

- 실제 native ARM64 compile + isolated offline WPE frame (`TUBE_RGDS_HEADLESS_FRAME_OK 2 160x120 pink=18235`) 성공: Tube-AIO Actions 51716784670, source c5d16f4. 7개 policy/IPC tests 전부 통과. 실제 RGDS 패널/방송/소리는 아직 미확인.
- RGDS `buildroot/board/rgds/linux-rocknix.config`는 `CONFIG_USER_NS` 비활성, `linux-banana.fragment`는 `CONFIG_MEDIA_SUPPORT` 비활성. WPE의 안전한 bubblewrap sandbox는 사용자 네임스페이스를 필요로 하므로 기존 시스템에서 실행된다고 주장하거나 sandbox를 끄지 않는다. `rgds/kernel-tube-sandbox.fragment`를 별도 시험 커널 후보로 추가하고, actual kernel config/boot 후 비특권 프로세스 실행, 정확한 `/usr/bin/bwrap`와 `/usr/bin/xdg-dbus-proxy`, render/DRM 입력 권한을 검증한다. 기존 시스템 전체 sysctl 및 권한 글로벌 변경 금지. 하드웨어 비디오 decode도 아직 지원 근거 없음, 초기는 360p/480p 소프트웨어 성능을 측정한다.
- Buildroot 2026.02.3 (679b9ead)의 RGDS 정확 소스(68c50cf)에서 실제 defconfig/show-info: baseline 170 packages, minimal sandbox support 174 (bubblewrap, libcap, xdg-dbus-proxy, host-gperf), WPE multimedia sandbox runtime 209 packages (39 추가, 기존 제거 없음), WPE 2.50.5, bubblewrap 0.11.2, xdg-dbus-proxy 0.1.7. 다운로드/패키지 compile 없이 실제 옵션 활성화 확인. 런타임 덩치가 커 immutable RGDS 시스템 파티션에 전부 추가하지 않고 SD 앱 번들 목표. 실제 빌드/라이선스/ABI 및 사이즈 별도 확인. `rgds/prepare_runtime.py`는 같은 정확한 metadata 결과를 깨끗한 output으로 재현하며 소스나 firmware partition은 수정하지 않는다.

`banana-rgds-runtime.yml`은 119개 타깃 의존성 closure의 실제 93개 고정 source archive(SHA256 92개 및 SHA512 bzip2 1개)를 검증하고, exact RGDS/Buildroot 소스에서 실제 선택된 WPE/SDL2/GStreamer/bubblewrap/xdg proxy 패키지만 빌드한다. 각 대상의 recursive legal-info 및 notice hash 제출 후 네트워크가 없는 unprivileged 빌드로 제한한다. `target-finalize`나 커널·펌웨어 이미지를 만들지 않는다. 표준 러너 free >=24GiB 조건, 실패하면 오류를 숨기지 않는다. 증거만 업로드하고 실제 배포 권리 리뷰 전 라이브러리 묶음 공개 금지.

### 최소 펌웨어 지원 시험 패치 (소스 검토 전용)

`rgds/rgds-sandbox-support-review.patch`는 정확한 RGDS 기준 커밋에 적용 가능한 별도 제안이다. 실제 Buildroot 선택 결과 170 → 175개, 추가 `bubblewrap`, `host-gperf`, `libcap`, `libcap-ng`, `xdg-dbus-proxy`, 삭제 0개. `setpriv` 활성화 및 실제 `printvars`에서 `-Drequire_userns=true -Dsupport_setuid=false`, `/usr/bin/bwrap` mode 0755 확인. 기존 firmware branch/OTA에는 적용하지 않았다. 커널 빌드·보안 검토·실제 비root 앱 권한 및 실행 검증 후에만 채택한다. 커널 user namespaces 활성화 자체의 공격 표면도 따로 검토한다. 런타임 WPE는 여전히 SD 전용 후보이다.

런타임 qualification 51718625584는 Buildroot의 zlib.net `zlib-1.3.2.tar.xz` URL에서 HTTP 404로 중단되었다. 유지보수자 [정식 v1.3.2 릴리스 자산](https://github.com/madler/zlib/releases/expanded_assets/v1.3.2)의 SHA256이 Buildroot 고정값 `d7a0654783a4da529d1bb793b7ad9c3318020af77667bcae35f95d0e42a792f3`과 일치함을 확인했다. 해당 자산만 선취득하며 파일을 해시 검증한 뒤 기존 Buildroot 검증을 그대로 재실행한다. 의존성 버전, 해시, 소스 계획은 바꾸지 않았다.

### 공식 영상 재생 실기 smoke gate

- Google [IFrame 이벤트](https://developers.google.com/youtube/iframe_api_reference#onError)와 [앱 식별 요구사항](https://developers.google.com/youtube/terms/required-minimum-functionality)에 맞춰 준비/재생/버퍼링/오류(153 식별, 5 HTML5 재생, 101/150 외부 재생 제한 등)를 각각 표기하고 숫자 이벤트만 로그에 남긴다. 준비 완료는 실제 재생 성공이 아니다. 실제 localhost origin 및 표준 referrer 정책을 유지하며 다른 사이트인 것처럼 위장하지 않는다.
- 하단 640×480에서 플레이어 영역 최소 200×200, 별도 상태 줄, 앱 컨트롤과 겹치지 않도록 한다. 모의 이벤트 테스트는 온라인 영상 없이 실행한다.
- 실제 RG DS WPE 런타임/샌드박스 활성 후 1) 무음 자체 제작 로컬 영상의 움직이는 프레임/시간 진행, 2) 소유자가 재생 테스트를 허락한 일반 테스트 영상의 공식 iframe 직접 재생, 3) 준비 및 실제 PLAYING 이벤트, 프레임 변화, 시간 진행, 오류 코드, 4) 하단 단독 및 독립 상단 모드 각각 실측. 오류 153이면 공식 문서에 따른 앱 식별 절차 검토. 로컬 영상 성공과 온라인 성공은 별도 기록한다. 테스트 전 실제 소유 영상 재생/코덱/하드웨어 증명 없음.

### 하단 화면 IPC 실제 프로토타입

`native/frame_mailbox.hpp`: 640×480 XRGB/ARGB32 하단 전용 3-slot shared mapping (3,686,656 bytes), lock-free SPSC slot ownership으로 찢어진 프레임 방지, 소비자가 밀리면 오래된 미사용 프레임 대신 최신 프레임, 입력·DRM·경로·네트워크 공유 없음. UI가 세션 generation을 승인하고 종료 때 무효화; 실제 UI는 별도 신뢰된 로컬 소유 상태로 F 메뉴/절전/양 화면 게임을 검사하며 마지막 유효 프레임도 즉시 폐기해야 한다. 브라우저 자식의 shared memory 값을 권한 근거로 사용하지 않는다. 새 child마다 fresh mapping, producer가 죽으면 슬롯 재사용하지 않고 mapping 폐기. Linux 실제 fork/MAP_SHARED의 200개 프레임 데이터 일관성과 newest/close 검증 통과. ARM64 WPE가 실제 640×480 HTML 프레임을 별도 자식에서 공유하고 simulated UI owner가 소비하는 CI도 별도 추가(수행 결과 확인 필요). 기존 BananaUI 코드나 펌웨어를 자동 변경하지 않았으며, 실기 화면 소유·터치 전환·게임 입력 통합은 이후 작업이다.

### 하단 터치 전송과 프로세스 경계

`native/lower_ipc.hpp`는 owner가 새 크기 고정 memfd를 만들고 private UNIX seqpacket으로 generation/좌표/누름·이동·뗌만 전달한다. 비동기 전송 실패 시 눌림 해제 안전을 위해 owner가 세션을 종료할 수 있다. Linux 테스트에서 잘못된 generation, 좌표, 명령 및 변조된 길이 거부, resize seal, nonblocking 확인. 새 네이티브 `--rgds-lower-offscreen GENERATION`는 비root/sandbox 유지 조건과 정확한 owner fd 3/4만 받으며 다른 상속 fd를 닫고, 고정 localhost 하단 WPE만 렌더한다. SDL 창/DRM/input 직접 접근 없이 owner에게 프레임을 전달한다. 실제 WPE synthetic 640×480 배경이 owner의 touch down/up으로 바뀌는지 ARM64 CI로 검증한다. 아직 BananaUI에서 이 worker를 실행하는 supervisor, 게임 상태별 권한 검사, F 메뉴·절전·종료 복구 연결 미적용; 이 소스는 물리 기기 지원 또는 펌웨어 배포의 증거가 아니다.

### BananaUI 소유자 supervisor 후보

`native/lower_owner.hpp`는 실제 소유자 로컬 정책(런타임 적격·게임 실행·상단 lease·단일 화면·터치·절전 해제·F 메뉴/modal/companion 미열림)을 모두 확인하고, 직접 버튼 입력이 있을 때만 child 실행한다. 명시적 fd 3/4 복제 후 5번 이상 닫기, 깨끗한 env, root에서 고정 /usr/bin/setpriv로 지정 비root UID/GID/clear-groups/no-new-privs 후 실행, private 0700 home/runtime 검증. close/sleep/F 메뉴 시 즉시 하단 표시·입력을 비활성화하고 mapping 폐기, child 종료 확인; 지연 시 자신의 미회수 child만 종료한다. Linux 실제 exec mock worker로 fd/env 격리·터치·메뉴/절전 종료·새 세션을 시험해 통과했다. ARM64 CI에서 root→비root 및 비root→비root 실행 시험 추가. 실제 WPE runtime wrapper와 RGDS 계정/경로/오디오/하단 UI의 연결은 아직 하지 않았다.

### 두 음원 PCM broker의 실연결 시험

`native/audio_broker.hpp`는 각각 private seqpacket endpoint에서 받은 48kHz stereo S16LE PCM(240 frames, 5ms 단위, generation 포함)만 input으로 취급한다. 소스 구분은 sender가 임의 지정할 수 없는 endpoint이며 gain 설정은 owner만 한다. 헤더 크기·generation·packet 길이 검사, bounded nonblocking drain, ring overflow와 missing-source silence. `native/alsa_sink.hpp`는 단일 ALSA output handle을 열고 48kHz stereo S16LE 50ms 조건, partial write/underrun 복구/제한된 대기만 제공한다. 실제 route 선택은 bananad와 기존 speaker EQ/Bluetooth 정책 확인 뒤에만 적용한다. Linux numeric IPC 시험에서 100/0, 0/100, 100/100, 별도 50/25와 오류/underrun 통과. ARM64에서는 ALSA `null` sink에 실제 PCM API write와 소스별 숫자 검사까지 실행하도록 CI 추가(소리 생성·재생·녹음 없음). 기존 emulator/GStreamer의 PCM을 각각 이 endpoint로 보내는 ALSA client plugin과 하드웨어 clock/backpressure/route-change 시험은 아직 필요하다. 시험 성공을 실제 게임과 YouTube 동시 출력 성공으로 해석하지 않는다.

### PCM 클라이언트의 실제 ALSA API 시험 후보

broker 처리 프레임은 단일 output sink의 성공적인 write 후에만 cumulative credit로 돌려준다. 각 소스의 최대 outstanding 3840 frames로 4096-frame ring을 넘지 않게 제어하며 누락/위조 credit은 연결 오류로 처리. 숫자 IPC 시험에서 backpressure·sink 승인 전 credit 금지·누적 승인·종료/변조 거부 통과. `native/alsa_client.hpp`는 공식 ALSA ioplug playback API로 S16LE/interleaved/stereo/48kHz만 협상하며 private endpoint의 전송량만 반환, broker 승인량으로 hw pointer/delay 산출한다. 두 실제 `snd_pcm_writei` 핸들이 각각 broker를 거쳐 ALSA null sink에 도달하는 ARM64 시험 추가. 아직 외부 ALSA 모듈 설치나 PC/기기 전역 설정 변경 없음. 물리 output clock, ALSA buffer 지연·stop/drop/reprepare flush 및 실제 WPE subprocess socket sandbox 접근은 추가 검증 대상이며 닫힌 세션은 fail closed한다.

### 외부 ALSA 모듈 검증

ARM64 run 51731096945에서 공식 ALSA ioplug API로 실제 두 playback handle의 `snd_pcm_writei`가 독립 IPC → broker → ALSA null sink로 전달되고 delay/음량 및 credit test가 통과했다. 다음 단계 `native/pcm_tubeprivate.cpp`는 공식 ALSA 외부 플러그인 entry point를 제공하며 owner가 만든 private UNIX socket 경로/세션 generation만 받는다. 로컬 socket 파일 유형/owner/권한, 접속 peer credential 확인; remote TCP, capture, 전역 설정 없음. 테스트는 실제 동적 .so 로드, 임시 ALSA_CONFIG_PATH, 두 독립 listener/PCM handle, 없는 endpoint 거부, 각 source volume 검증까지 수행(ARM64 CI 결과 확인 필요). 이 코드는 개발 후보이며 실제 RGDS의 ALSA output clock, flush/reprepare, volume/suspend, WPE sandbox 경로 검증 전에 설치하거나 기본 PCM으로 설정하지 않는다.

### RG DS 기존 KMS API 연결 어댑터

`native/rgds_lower_adapter.hpp`는 RGDS 정확한 소스 68c50cf...의 `Display::present(scr, dmg)`, `leasedScreen()`, `flipPending()`, 640×480 크기, `Damage{x0,y0,x1,y1}` 및 backend `pixels()/invalidate()` 계약에 맞춘 source-only 어댑터다. 실제 원본 `kms.h` (SHA256 54c6112f...)와 `colors.h` (28636f2c...)를 사용한 template compile-only 시험 통과. 자체 mock 시험에서도 상단 damage 0/하단 전체, 첫 flip 중 터치 억제, 하단 touch 전용, F 메뉴·앱 닫기·flip 실패 시 기존 렌더러 invalidate/복귀 확인. 현재 RGDS main/펌웨어에는 호출 추가 안 함. 다음 `gamePanel`의 실제 소유자에게 연결할 때 page/companion/focus/lease/lid 정책, 앱 close signal, runtime process 및 별도 PCM 경로를 한 세션으로 묶는다. hardware의 실제 frame/poll/복귀 검증 전에는 기능 활성화하지 않는다.

### 실제 네이티브 소유자 제어 연결

`preview.py --owner-managed --mode in-game --game-panels single --control-socket ...`는 브라우저 HTTP의 open을 거부하고 실제 UI owner의 private root peer control만 내장 launch를 허용한다. 닫기는 앱도 요청할 수 있지만 다시 열 수 없다. `native_control.hpp`는 신뢰된 로컬 socket identity/0600/peer UID 확인, 최대 80ms I/O (UI가 아닌 supervisor thread에서만), 영상 ID를 포함하지 않는 revision/open/gain 4개 숫자 receipt를 파싱한다. close 후 game 100/video 0으로 정상 경로 복구 의도를 반환. `native_begin`은 이미 single game context일 때만 허용, dual-game은 거부. local C++ parse와 Python policy pass, 실제 Python→C++ Unix/HTTP owner-managed cross-language 시험은 ARM64 CI에서 실행한다. 이 API는 별도 UI 로컬 정책을 대체하지 않는다. 실제 owner orchestration/worker launch 및 UI hook은 후속.

### 하나의 gamePanel 세션으로 묶은 owner controller

`control_pump.hpp`는 bounded private socket 요청을 supervisor thread에 한정하고 UI는 작은 상태 snapshot만 읽는다. native begin 승인 후에만 하단 worker를 시작하며, 늦게 온 승인(epoch)은 F/menu/close 뒤에 새 화면을 열 수 없다. 앱 close, 외부 정책 해제, stale revision, socket 실패 시 하단 프레임·입력 중단과 game100/video0 복구. `game_panel_controller.hpp`는 정확한 RGDS KMS 어댑터와 control pump를 연결, 실제 UI가 믿는 facts에서만 offer/tapLaunch, F/close 시 기존 렌더러 복귀. CLOCK_BOOTTIME vs MONOTONIC 경과 차이로 suspend 복귀에도 stale frame 폐기(추가 guard, 실제 lid 상태는 별도로 연결). 로컬 실제 thread mock control/owner test PASS (asynchronous start / app-close / F menu / delayed ack cannot reopen). 이 controller의 gain snapshot은 PCM broker owner에 넘길 API이며 아직 물리 오디오 route와 기존 gamePanel의 호출은 연결하지 않았다. 게임 사운드 두 음원을 지원하려면 게임 시작 전부터 scoped PCM broker가 기존 bananad route를 소유해야 하고, 실패 시 기존 game 실행을 그대로 유지한다.

### 게임 실행 전 단일 PCM 서비스 후보

`native/audio_service.hpp`는 게임 시작 전에 기존 output route를 한 번 소유하고 (실제 사용자는 bananad route 확인 필요), game client만 있을 때 100% game, 영상 client가 늦게 연결되거나 새 generation으로 재연결돼도 기존 game device를 재개방하지 않도록 구현한다. root 또는 같은 owner가 만든 private directory (같은 UID 0700, 별도 영상 UID root-owned 0710/정확한 그룹), 별도 Unix seqpacket listener, peer UID 확인, 기존 socket 경로나 symlink 삭제 안 함. 영상 close/revoke/연결 종료 시 old ring 폐기 및 소리 game100으로 복구, game 종료 시 service cleanup. 서비스는 전용 5ms paced audio thread에서만 tick한다(실제 owner thread/route와 config 생성은 후속). 실제 local compile 및 이전 IPC/credit 회귀 PASS; cloud에서 새 Unix socket 생성 자체 EPERM이라 listener 실측은 ARM64 CI의 실제 ALSA null sink 테스트로 분리. 실제 하드웨어 route, GStreamer/WPE sandbox 접근, ALSA stop/reprepare/clock과 F/sleep/BT change 연동은 아직 검증하지 않았다.

### SD 런타임 경로 확인과 독립 앱 launcher

공식 WPE WebKit **wpewebkit-2.50.5** 의 `Source/WebKit/Shared/glib/ProcessExecutablePathGLib.cpp` (blob b41816f...)에 따르면 `WEBKIT_EXEC_PATH`는 developer mode에서만 적용되며 릴리스 기본은 컴파일된 PKGLIBEXECDIR 사용. 따라서 단순 SD 압축 해제나 developer/sandbox 완화로 해결하지 않는다. 공식 `Source/cmake/OptionsWPE.cmake` 206–208, `Source/WebKit/PlatformWPE.cmake` 50–54, `BubblewrapLauncher.cpp` 775–793 및 845–852가 절대 LIB_INSTALL_DIR/LIBEXEC_INSTALL_DIR/DATADIR와 LD_LIBRARY_PATH를 sandbox read-only binding하는 근거다. 별도 후보 `rgds/wpe-standalone-layout.mk`에 /run/banana/tube-runtime 전용 경로, developer mode OFF. 실제 고정 Buildroot metadata printvars에서 sandbox ON, /usr/bin/bwrap·xdg proxy, enable VIDEO/AUDIO, 정확한 3개 runtime 위치와 developer OFF가 모두 출력됐다. 아직 compile된 relocated runtime가 아님; 현재 stock runtime evidence build는 중복하지 않았다.

`rgds/verify_wpe_layout.py`는 실제 다음 compile cache+target의 runtime 경로/실행 helper/shared library를 확인할 gate다. `rgds/runtime-env.sh`/ `standalone-launch.sh`는 신뢰된 owner가 검증된 runtime 배치와 권한을 제공한 비root session에서만 동작하며, 별도 0700 runtime/XDG 및 0600 readiness receipt로 실제 해당 localhost 서버 PID/port 연결 후 native host를 실행한다. 글로벌 ALSA/시스템 라이브러리, 권한 완화 또는 sandbox override 없음. 샌드박스가 동작하는 물리 기기에서 source/ABI, DRM/input 권한 및 소리, GStreamer plugin/codec, TLS/CA, 실제 YouTube 테스트가 선결 조건이다. 아직 배포/런처 설치 없음.
