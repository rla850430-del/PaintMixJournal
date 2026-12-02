# 조색 일지 (PaintMixJournal)

서버 없이 Android 휴대폰에 조색 기록을 저장하는 앱입니다.

- Android 8.0 이상
- 조색 날짜, 이름, 용도, 특이사항, 메모
- 조색 결과 및 분사 결과 사진
- 도료, 미디엄, 신너 투입량 기록
- 읽기 전용 상세 조회 및 편집, 키워드/날짜 검색, JSON 백업

## 설치

[PaintMixJournal v1.5 APK 다운로드](https://github.com/rla850430-del/PaintMixJournal/raw/refs/heads/main/PaintMixJournal.apk)

PaintMixJournal.apk는 v1.5 설치 파일입니다. 기존 앱은 삭제하지 않고 업데이트하세요.

## Windows 빌드

Android SDK Platform 34, Build-Tools 36.0.0, JDK를 설치한 후 PowerShell에서 실행합니다.

    powershell -ExecutionPolicy Bypass -File .\Build-APK.ps1 -Sdk "C:\Users\사용자\AppData\Local\Android\Sdk"

SDK/JDK가 다른 위치에 있으면 -Sdk, -JavaHome을 지정합니다.
빌드에는 로컬 서명 키가 필요하며, 키가 없으면 스크립트가 새 키를 생성합니다. 기존 배포 APK를 업데이트하려면 원래 서명 키가 필요합니다.
