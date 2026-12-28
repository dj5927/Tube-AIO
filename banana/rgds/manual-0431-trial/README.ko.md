# 0.8.0.43에서 Tube-AIO 수동 시험 OTA

기존 RG DS / RG DS Plus 0.8.0.43 SD카드를 그대로 사용합니다. 공개 OTA나 새 이미지 굽기는 필요하지 않습니다. 테스트 전에 BANANA 파티션 여유 공간 1.5 GiB 이상을 확보하고 실제 중요 세이브는 별도로 복사하는 것을 권장합니다.

1. `Tube-AIO-RGDS-runtime-SD.zip`의 `banana/tube-runtime` 폴더를 SD의 기존 BANANA/banana 밑에 병합합니다. 기존 banana 폴더를 삭제하거나 통째로 바꾸지 마세요. 결과는 `banana/tube-runtime/tube-rgds-runtime-candidate.squashfs`와 `banana/tube-runtime/tube-rgds-runtime-candidate.verity`입니다.
2. 사용 기종의 tar 하나만 압축 해제 없이 기존 BANANA/banana/updates에 복사합니다. 일반 RG DS는 `banana-rgds-0.8.0.43.1.update.tar`, Plus는 `banana-rgds-plus-0.8.0.43.1.update.tar`입니다.
3. 0.8.0.43에서 시스템 업데이트의 로컬 목록을 열고 0.8.0.43.1을 설치합니다. 인터넷 업데이트 확인이 아니라 수동 목록입니다. 설치 도중 전원을 끄지 않습니다.
4. 재부팅 후 버전 0.8.0.43.1 및 Apps의 Tube-AIO를 확인합니다. 검색용 API 키가 구성되지 않아 검색은 아직 시험하지 못합니다. 재생 가능한 YouTube 영상 링크 또는 영상 ID로 테스트하세요. 단일 화면 게임 중 하단 Tube 버튼, 게임/영상/둘 다 소리 전환도 테스트할 수 있습니다.
5. 이상이 있으면 시스템 업데이트의 이전 버전으로 되돌아갑니다. 현재 실행 중인 0.8.0.43 슬롯은 보존되며, 종전 비활성 슬롯은 0.8.0.43.1로 교체됩니다. SD에 설치한 Tube runtime은 남아 있지만 .43에서는 실행되지 않게 되어 있습니다. 공유 SD 데이터와 설정/저장 파일을 이전 상태로 되돌리는 기능은 아닙니다.

기존 0.8.0.43의 FBNeo 및 Plus 압축 메모리 변경 유지. 512MiB A/B와 기존 OTA 형식 그대로. 양 기종의 수동 목록·설치·롤백·손상 거부 및 사용자 데이터 보존을 일반 파일 가상 환경에서 검증했지만, 실제 기기 부팅과 영상 재생은 아직 확인하지 않았습니다. 본 시험판은 현재 카드에서 개인 테스트하는 용도이며 공개 배포하지 않습니다.
