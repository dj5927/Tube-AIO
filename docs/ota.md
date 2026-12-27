# 앱 업데이트 / App updates

- 정식 최신 릴리스 API와 공개 APK 주소를 사용합니다. 로그인이나 접근 토큰은 필요하지 않습니다.
- 설치 전 파일 크기, SHA-256, 패키지 ID, 버전과 기존 서명 일치 여부를 확인합니다. Android 설치 승인 절차는 유지합니다.
- 이전 비공개 업데이트용 기기 내 인증 정보는 새 버전에서 정리합니다. 기존 토큰 자체의 폐기는 GitHub 계정 설정에서 별도로 수행할 수 있습니다.

The updater uses public stable-release metadata and public APK assets, without authentication. It verifies size, SHA-256, package identity, version and signing certificate. Android still requires installation confirmation. Legacy local access information is removed; revoke previously issued tokens separately in your GitHub account if desired.

Release contract: tag `vX.Y.Z`, asset `TubeAIO-X.Y.Z-test.apk`, matching version name and a strictly increasing version code. Stable releases only. The legacy asset suffix is retained for compatibility.

1.0.16: APK v1/v2/v3 signing uses the same release certificate. On custom firmware that cannot return modern signing information, the legacy PackageManager lookup is allowed only with matching package/version metadata, exact signer equality and the pinned official release certificate. Missing or mismatched certificates fail closed. Existing older updater may require one direct installation. Android installation confirmation and release digest checks remain mandatory. Device-specific compatibility is not yet verified.
