# Tube AIO

안드로이드 개인 테스트용 동영상 플레이어. 공식 YouTube 앱이나 공식 API 클라이언트가 아닙니다. 서버 응답과 공개 재생 가능 여부에 따라 일부 영상은 앱에서 재생되지 않을 수 있습니다.

- 홈 추천, 통합 검색, 쇼츠 전용 플레이어, 뮤직·라이브, 시청기록
- 댓글·답글 보기, 공유, 앱 안에서 구독한 채널 모아보기
- 백그라운드 재생, PIP, 다운로드 보관함
- 추천·구독은 YouTube 계정과 연결하지 않습니다.

## 설치

[Releases](https://github.com/dj5927/Tube-AIO/releases)에는 최신 개인 시험 APK만 둡니다. 기존 0.24.0과 같은 테스트 서명으로 설치 데이터를 유지하며 업데이트할 수 있습니다.

**0.28.1:** 안드로이드 내비게이션 바 위에 쇼츠와 앱 메뉴를 표시합니다. 롱폼 전체화면에서만 내비게이션 바를 숨깁니다.

**0.28.0:** 쇼츠는 앱을 벗어나면 일시정지됩니다. 롱폼과 뮤직의 백그라운드 재생은 유지됩니다. 홈과 쇼츠는 추천 주제를 바꾸고 최근 상단에 본 추천을 뒤로 보냅니다.

**0.27.1:** 최근 앱 화면에서 Tube AIO를 밀어 닫으면 백그라운드 재생도 종료됩니다. 홈으로만 나가면 재생이 계속됩니다.

**0.27.0:** 백그라운드에서 멈춘 영상의 정보와 위치를 복구합니다. 일시적인 연결 문제는 제한된 횟수로 다시 연결합니다. [비공개 GitHub OTA](docs/ota.md)는 설정에서 사용합니다.

## 빌드

- JDK 17, Android SDK Platform 36, Gradle 9.9.2
- Android Studio에서 이 디렉터리를 열고 Gradle JDK와 Android SDK를 지정합니다. 터미널에서는 설치한 Gradle로 아래 명령을 실행합니다.
- 최초 빌드는 Google Maven, Maven Central, Gradle Plugin Portal, JitPack에 접근해야 합니다.

```sh
gradle assembleDebug lintDebug
```

결과: `app/build/outputs/apk/debug/app-debug.apk`. 로컬에서 생성한 디버그 키는 이 저장소의 시험 APK 서명과 다를 수 있습니다. 기존 설치를 유지하려면 같은 키로 서명된 APK를 사용하세요. 서명 키, 로컬 SDK 경로, 개인 데이터와 과거 APK는 저장소에 포함하지 않습니다.

## 구성

- `app/src/main`: 앱 소스와 리소스
- [빌드 검증 기록](docs/build-0.28.1.txt) · [소스 파일 지문](docs/source-0.28.1.sha256)
- [외부 라이브러리 및 소스](THIRD_PARTY_NOTICES.md)