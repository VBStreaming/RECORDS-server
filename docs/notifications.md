# 알림·Web Push Reference

이 문서는 현재 Spring 서버의 알림 스케줄, 표준 Web Push subscription API, VAPID 설정을 설명한다. 브라우저 권한 자체는 클라이언트와 운영체제가 관리하고, 서버는 예약 시각이 된 알림을 브라우저 push endpoint로 직접 전송한다.

## 현재 동작

```text
과제 생성·수정
  -> notificationsEnabled=true이면 NotificationService가 미래의 미전달 예약을 다시 생성
  -> NotificationScheduler가 30초마다 만료 예약을 조회
  -> WebPushService가 사용자 subscription endpoint에 전송
  -> 성공한 알림만 delivered_at 기록
```

기본 예약은 다음과 같다.

| 종류 | 기준 시각 | 현재 상태 |
|---|---|---|
| `D_MINUS_7` | 마감 7일 전 오전 7시 | 활성 과제이고 예약 시각이 미래일 때 생성 |
| `D_MINUS_4` | 마감 4일 전 오전 7시 | 활성 과제이고 예약 시각이 미래일 때 생성 |
| `D_MINUS_1` | 마감 1일 전 오전 7시 | 활성 과제이고 예약 시각이 미래일 때 생성 |
| `D_DAY` | 마감 당일 오전 7시 30분 | 활성 과제이고 예약 시각이 미래일 때 생성 |
| `BEFORE_DEADLINE` | 마감 전 사용자 설정 분 | 활성 과제에서 10·30·60분 중 하나 |

과제의 마감일·시간, 완료 상태, `notificationsEnabled`가 바뀌면 기존 미전달 예약을 취소한다. 다시 활성화하거나 마감 시각을 바꿀 때는 현재보다 미래인 예약만 다시 계산하며, 이미 전달된 알림은 보존한다. `beforeDeadlineMinutes`는 사용자 전역 설정이다.

## API Reference

### 과제별 알림 필드

`POST /assignments` 요청은 `notificationsEnabled`를 선택적으로 받으며 생략 시 `true`다. `PATCH /assignments/{id}`에서 `true` 또는 `false`로 변경할 수 있고, 모든 과제 응답에 현재 값이 포함된다.

```json
{"title":"수학 과제","subject":"수학","dueAt":"2030-08-08T23:00:00+09:00","notificationsEnabled":false}
```

```json
{"notificationsEnabled":true}
```

### `POST /notifications/push-subscriptions`

로그인한 브라우저의 표준 Web Push subscription을 현재 사용자에게 등록한다.

요청:

```http
POST /notifications/push-subscriptions
Authorization: Bearer <access-token>
Content-Type: application/json
```

```json
{"endpoint":"https://<push-service>/<subscription>","p256dh":"<base64url>","auth":"<base64url>"}
```

성공 응답은 기존 `ApiResponse.success()` envelope를 사용한다. 같은 endpoint가 다시 등록되면 사용자·key·`updated_at`을 갱신한다. subscription은 `notification_push_subscriptions`에 endpoint unique로 저장한다. 기존 FCM token table인 `notification_push_tokens`는 롤백 호환을 위해 그대로 보존하며 새 전송 경로에서는 읽지 않는다.

### 알림 조회 API

- `GET /notifications`: 로그인 사용자의 전달된 알림 목록
- `GET /notifications/unread-count`: 읽지 않은 개수
- `PUT /notifications/{id}/read`: 알림 하나 읽음 처리
- `PUT /notifications/read-all`: 전체 읽음 처리
- `GET /notifications/preferences`: 마감 전 알림 설정 조회
- `PUT /notifications/preferences`: `beforeDeadlineMinutes`를 10·30·60 중 하나로 변경

모든 endpoint는 `Authorization: Bearer <access-token>`이 필요하다.

## VAPID 설정

표준 Web Push는 VAPID 공개키·개인키 쌍을 사용한다. 개인키는 서버에만 두고 Git에 추가하지 않는다.

```dotenv
WEB_PUSH_ENABLED=true
VAPID_PUBLIC_KEY=<url-safe-base64-public-key>
VAPID_PRIVATE_KEY=<url-safe-base64-private-key>
VAPID_SUBJECT=mailto:admin@example.com
```

공개키와 개인키는 반드시 같은 P-256 key pair여야 한다. `WEB_PUSH_ENABLED=false`이면 예약 알림은 전송 없이 delivered 처리되어 로컬 개발에서도 서버를 시작할 수 있다.

클라이언트는 공개키만 빌드 환경에 넣고 `/notifications/push-subscriptions`를 호출한다.

```dotenv
VITE_VAPID_PUBLIC_KEY=<same-public-key>
VITE_API_BASE_URL=https://<public-api-origin>
```

## Android·iOS 차이

| 환경 | 권한 요청 | 전제 | QA 기준 |
|---|---|---|---|
| Android Chrome/PWA | 브라우저 알림 권한 | HTTPS, service worker, VAPID 공개키 | 허용 후 subscription 등록, 백그라운드 알림 수신 |
| iOS Safari 탭 | 권한 요청 불가 | 일반 탭에서는 Web Push 대상이 아님 | 홈 화면 설치 안내를 보여야 함 |
| iOS 홈 화면 웹앱 | 앱 안의 직접 탭으로 권한 요청 | iOS/iPadOS 16.4+, HTTPS, 홈 화면 추가 | 시스템 권한 팝업, subscription 등록, 백그라운드 수신 |

iOS Web Push는 Safari 탭이 아니라 홈 화면에 추가된 standalone 웹앱에서만 지원된다. 따라서 클라이언트는 `Notification.permission`만 보고 버튼을 숨기지 말고, iOS·비 standalone 상태에는 홈 화면 설치 안내를 표시해야 한다. 이미 `denied`인 경우에는 설정 앱에서 RECORDS 알림을 다시 허용하도록 안내한다.

## 개발 완료 조건

- Android Chrome과 Android 홈 화면 앱에서 허용 직후 subscription 등록 API가 `2xx`다.
- iOS 16.4 이상에서 Safari 공유 → 홈 화면 추가 → RECORDS 실행 → 알림 버튼 탭 순서로 시스템 권한 팝업이 뜬다.
- 권한 거부·VAPID 설정 누락·subscription 발급 실패가 각각 사용자에게 구분되어 표시된다.
- Web Push endpoint가 404/410이면 subscription을 삭제하고, 일시적 전송 오류는 알림을 delivered 처리하지 않는다.
- 과제 수정·완료·삭제 뒤 이미 전달된 알림은 보존하고, 미전달 예약만 재계산한다.

## 검증 명령

```bash
./gradlew check
curl http://127.0.0.1:8001/health
```

실제 기기 검증은 같은 로그인 사용자로 Android와 iOS 각각 subscription을 등록한 뒤, DB의 `notification_push_subscriptions`와 서버 로그의 Web Push 전송 결과를 확인한다. 브라우저 자동화의 `Notification.permission` 결과만으로 iOS 시스템 팝업 성공을 판정하지 않는다.
