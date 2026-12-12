# 비공개 GitHub OTA

- 0.25.0 이하에서는 새 APK를 GitHub에서 처음 한 번 직접 설치합니다. 그 뒤 Tube AIO의 **설정 → 앱 업데이트**에서 확인할 수 있습니다.
- 저장소는 비공개입니다. 앱 안에서 다운로드하려면 GitHub에서 이 저장소 하나만 대상으로 한 **Fine-grained personal access token**을 만듭니다. Repository permissions의 **Contents: Read-only**만 부여하고 짧은 만료일을 정합니다. 토큰은 앱의 액세스 설정에 직접 입력하고, 채팅이나 저장소에 공유하지 않습니다. 브라우저에 이미 GitHub 로그인 상태라면 앱 메뉴의 **GitHub 릴리스 열기**로 토큰 없이 직접 받을 수 있습니다.
- OTA는 사용자가 확인/다운로드를 눌렀을 때만 실행됩니다. 설치는 Android 시스템 화면에서 별도 승인합니다. **이 출처 허용**을 처음 켰다면 앱으로 돌아와 **받아 둔 업데이트 설치**를 누릅니다. 설치가 끝나면 원할 경우 Android 설정에서 출처 허용을 다시 끌 수 있습니다.
- 배포: 게시된 최신 정식 릴리스의 태그 **vX.Y.Z**와 자산 **TubeAIO-X.Y.Z-test.apk**를 사용하고, 실제 APK 버전명과 버전 코드를 그에 맞춰 올립니다. GitHub 자산 SHA-256, 파일 크기, 앱 ID·버전·설치본의 현재 서명 인증서를 검사합니다. 올바른 서명을 유지해야 기존 앱 위에 설치할 수 있습니다.
- 액세스 토큰은 Android Keystore를 사용해 이 기기에 암호화 저장하며, 다운로드 서버 리디렉션에는 전달하지 않습니다. **액세스 설정 관리**에서 교체하거나 지울 수 있습니다. 토큰을 분실하거나 공개했다면 GitHub에서도 즉시 폐기합니다.

참고: [GitHub 릴리스 API](https://docs.github.com/en/rest/releases/releases#get-the-latest-release) · [릴리스 자산 API](https://docs.github.com/en/rest/releases/assets#get-a-release-asset).
