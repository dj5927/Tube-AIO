# RG DS / RG DS Plus 0.8.0.43.4 로컬 시험판

.43.3 실기에서 독립 서버, 오디오, 영상 연결, WPE worker 시작 네 단계가 통과했다. 실제 기기의 `/dev/dri/renderD128`가 root:root 0600으로 생성되는 문제가 확인됐고, 사용자가 렌더 노드만 전용 계정 그룹으로 조정한 뒤 EGL_NOT_INITIALIZED는 사라졌지만 검은 화면 및 내부 SHM 듀얼 프레임 테스트 실패는 남았다.

- Panfrost 렌더 노드만 전용 그룹 0660으로 설정. 기종, 커널 장치 식별자, 기존 소유권, 전용 그룹을 확인하고 기본 카드0/1의 권한은 변경하지 않는다.
- 양 기종 기존 Inter 및 Noto Sans CJK KR 글꼴 경로를 Fontconfig에 연결. 원본 폰트 파일 변경 없음.
- Mali/Panfrost GBM DMA-BUF 풀 기반 WPE 영상 생산을 추가한다. 메인 KMS 소유자는 유지하고, 비특권 WebKit worker는 렌더 완료 프레임을 기존 제한된 메일박스로 복사한다. 실제 기기에서 검증되기 전에는 성능 및 재생 성공으로 간주하지 않는다. 참고: BananaBrowser MIT, `belzerra/BananaBrowser` tree `5eac470bfbb46d989d772f10f4291cea4530c0c7`.
- 프레임 및 worker 종료 진단을 추가. 원본 .43.3 기반 커널, DTB, FBNeo, 저장 경로, 512MiB 시스템 슬롯과 읽기 전용 dm-verity 런타임 유지. 공개 OTA는 변경하지 않는다.

## 설치 (개인 시험 전용)
1. 기기를 완전히 끄고 새 폴더의 `Tube-AIO-RGDS-runtime-SD.zip`을 풀어 SD `banana/tube-runtime/` 안의 squashfs 및 verity 두 파일만 덮어쓴다.
2. 기종별 `banana-rgds-0.8.0.43.4.update.tar` 또는 `banana-rgds-plus-0.8.0.43.4.update.tar`를 SD `banana/updates`로 복사한다. TAR는 풀지 않는다.
3. 기존 .43.3에서 로컬 시스템 업데이트로 .43.4 설치 후 Apps에서 Tube-AIO 시작. 기존 SD를 다시 굽지 않는다.

실기 검증: `banana/logs/game.log` 첫 프레임 또는 오류, 두 LCD의 실제 화면, 이어서 저사양 게임 중 하단 화면을 확인한다. 이전 .43.3 슬롯으로 돌아갈 경우 새 런타임 핀과 맞지 않아 Tube는 실행되지 않지만 다른 기능에는 영향을 주지 않는다.
