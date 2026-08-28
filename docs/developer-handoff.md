# RECORDS 개발 인수인계

기준일: 2026-08-28

이 문서는 다음 개발자가 현재 동작과 남은 작업을 바로 재현할 수 있도록 작성했다. 백엔드는 `/Users/wars/Github/records-server`, 웹은 `/Users/wars/Github/project-calander`다.

## 현재 기준선

- 백엔드: Spring Boot 4.1, Java 21, PostgreSQL, Flyway, JWT access/refresh rotation
- 웹: Vite, React, TypeScript, `localStorage` 기반 token 보관, 오프라인 과제 cache
- 사진 분석: `POST /assignment-extractions`, OpenAI Responses API, 결과 확인 후 과제 저장
- 캘린더 사진: 브라우저 canvas로 PNG를 생성해 기기 다운로드로 저장
- 알림: 서버 예약 + 표준 Web Push/VAPID subscription 등록·전송까지 구현. 실제 기기별 전달 QA는 별도 필요

## 현재 문제 목록

### AUTH-001 로그인 후 로그아웃이 자주 발생함 — P0 (수정 완료)

현재 웹은 `src/recordsApi.ts`에서 access token과 refresh token을 `localStorage`에 저장한다. 보호 API가 `401`이면 같은 탭의 `refreshInFlight`와 origin 단위 Web Locks API로 refresh 요청을 조정한다. 서버는 refresh token을 DB에서 한 번만 소비한다.

우선 재현할 상황:

1. 새로고침 직후 `/users/me`와 과제 목록을 동시에 호출한다.
2. 두 탭에서 access token 만료 시점에 보호 API를 동시에 호출한다.
3. refresh 성공 직후 이전 요청의 `401` 처리에서 `clearToken()`이 실행되는지 확인한다.
4. 네트워크 단절 중 복귀할 때 offline sync와 refresh가 겹치는지 확인한다.

완료 조건:

- 동시 `401`에서 탭 간 refresh는 한 번만 실행된다.
- 먼저 성공한 새 refresh token을 뒤늦은 요청이 삭제하지 않고 새 access token으로 재시도한다.
- refresh 실패, 계정 삭제, 실제 invalid token만 로그인 화면으로 이동한다.
- token 원문은 로그에 남기지 않고, 요청 ID와 실패 원인만 진단 가능하다.

주요 파일: 웹 `src/recordsApi.ts`, `src/Prototype.tsx`; 서버 `domain/auth/service/AuthService.java`, `global/security/jwt/JwtTokenProvider.java`, refresh token repository.

### NOTIFY-001 Android와 iOS의 알림 전달 경로가 다름 — P0 (구현 완료, 실기기 QA 대기)

현재 서버는 예약 시각에 브라우저가 발급한 표준 Web Push subscription으로 직접 전송한다. Android Chrome/PWA와 iOS 홈 화면 웹앱은 같은 Push API 흐름을 사용하고, iOS는 iOS/iPadOS 16.4 이상에서 홈 화면에 추가한 웹앱으로 실행해야 권한 팝업과 Web Push가 동작한다. 일반 Safari 탭에서 권한 팝업이 안 뜨는 것은 실패가 아니다.

완료 조건:

- 플랫폼별로 권한 요청 전제와 실패 메시지를 분리한다.
- Android는 허용 후 `POST /notifications/push-subscriptions` 성공을 확인한다.
- iOS는 홈 화면 설치 안내 → standalone 앱 실행 → 직접 탭 권한 요청 순서를 제공한다.
- `default`, `denied`, `unsupported`, VAPID 설정 누락, subscription 발급 실패를 UI에서 구분한다.
- 실제 Android·iPhone 각각에서 예약 알림과 foreground/background 표시를 확인한다.

상세 계약은 [`notifications.md`](notifications.md)를 따른다.

### AI-001 사진에서 과제 추출이 불안정함 — P1

서버 `domain/extraction/service/ExtractionService.java`는 이미지를 JPEG로 전처리한 뒤 OpenAI에 구조화 응답을 요청한다. 현재 웹 `src/Prototype.tsx`는 응답 후보 중 첫 번째 후보만 폼에 넣는다. 날짜가 불명확하거나 모델이 ISO offset timestamp를 반환하지 않으면 `dueAt`이 비어 사용자 확인이 필요하다. 실제 OpenAI 호출은 mock 테스트로 대체되며, 실기기 성공률은 별도 PoC가 필요하다.

완료 조건:

- 한 이미지에 여러 후보가 있으면 첫 후보를 버리지 않고 선택 UI를 제공한다.
- `needsReview` 필드를 제목·과목·마감일별 경고로 표시한다.
- 날짜·시간이 없는 경우 추측하지 않고 사용자가 직접 입력할 수 있다.
- 비식별 이미지 세트로 과목·날짜·시간별 정확도와 실패 원인을 기록한다.
- `INVALID_IMAGE`, `AI_EXTRACTION_DISABLED`, `AI_RATE_LIMITED`, `AI_EXTRACTION_FAILED`를 구분해 표시한다.

실제 API 계약과 비용 제한은 웹 레포의 [`docs/photo-extraction.md`](https://github.com/VBStreaming/RECORDS/blob/main/docs/photo-extraction.md)와 서버 `ExtractionService`를 기준으로 한다.

### PHOTO-001 사진 저장의 의미가 두 가지로 섞여 있음 — P1

- 구현됨: 캘린더를 canvas로 그려 PNG로 다운로드한다. `src/Prototype.tsx`의 `downloadCalendarImage()`가 phone/tablet portrait/tablet landscape 비율을 제공한다.
- 미구현: 과제에 첨부한 원본 사진을 서버나 과제 데이터와 함께 저장하지 않는다. AI 분석도 요청 처리 중 메모리에서만 사용한다.
- 미확정: iOS에서 다운로드한 PNG를 사진 앱에 바로 저장할지, 공유 시트를 열지 결정되지 않았다.

완료 조건은 요구사항을 먼저 선택한 뒤 정한다.

- 캘린더 배경화면만 필요하면 iOS `Web Share` 파일 공유와 다운로드 fallback을 QA한다.
- 과제 원본 보관이 필요하면 private object storage, MIME·용량 검증, EXIF 제거, 삭제 정책, 과제-사진 권한 조건을 먼저 계약한다.

### NOTIFY-002 생성·수정 화면에 과제별 알람 토글이 없음 — P1

현재 생성·수정 폼에는 제목·과목·마감일·마감 시간만 있고 알람 활성화 field가 없다. 서버도 사용자 전역 `beforeDeadlineMinutes`만 저장하며 D-7·D-4·D-1·D-Day 예약은 항상 생성한다.

권장 최소 계약:

```json
{
  "title": "수학 수행평가",
  "subject": "수학",
  "dueAt": "2026-08-25T18:00:00+09:00",
  "notificationsEnabled": true
}
```

완료 조건:

- 생성·수정 폼에서 토글을 명시적으로 켜고 끌 수 있다.
- 기본값과 기존 데이터의 migration 값을 결정한다.
- 꺼진 과제는 미전달 예약을 만들지 않고, 다시 켜면 현재 시각 이후 예약만 만든다.
- 마감일·시간과 토글 변경 시 중복 예약이 생기지 않는다.
- 완료·삭제된 과제의 미전달 예약은 취소된다.

## 권장 개발 순서

1. NOTIFY-001 Android·iOS 표준 Web Push 실기기 전달 검증
2. NOTIFY-002 과제별 알람 field와 생성·수정 API 계약 확정
3. AI-001 후보 선택·검토 UI와 비식별 이미지 PoC
4. PHOTO-001 캘린더 공유 또는 원본 사진 저장 중 요구사항 확정분 구현

## 검증 명령

백엔드:

```bash
docker compose up -d db
./gradlew check
git diff --check
```

웹:

```bash
npm run check:runtime
npx tsc --noEmit
npm run build
git diff --check
```

실기기 알림은 자동화 브라우저 테스트로 대체하지 않는다. iOS는 홈 화면에서, Android는 Chrome과 홈 화면 앱에서 각각 권한·subscription 등록·백그라운드 수신을 확인한다.
