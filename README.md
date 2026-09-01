# RECORDS Spring server

현재 FastAPI HTTP 계약을 유지하는 Spring Boot 4.1 서버다. 로컬 환경은 Java 21과 Docker를 사용한다.

```bash
docker compose up -d db
docker compose exec db createdb -U records records_spring 2>/dev/null || true
export JWT_SECRET_KEY=test-only-secret-key-with-at-least-32-bytes
./gradlew clean test bootJar
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:54330/records_spring \
SPRING_DATASOURCE_USERNAME=records SPRING_DATASOURCE_PASSWORD=records \
./gradlew bootRun
```

`records_spring`은 기존 FastAPI `records` 데이터베이스와 분리한 Spring 전용 DB다. 서버는 `http://localhost:8001`에서 실행되고, Flyway가 사용자·과제·refresh token·알림·Web Push schema를 적용한다. AI 추출은 `AI_EXTRACTION_ENABLED=false`가 기본이며, 활성화할 때만 `OPENAI_API_KEY`를 주입한다.

## Architecture

기능 코드와 공통 설정을 분리한 3계층 구조를 사용한다.

```text
domain/<feature>/controller  ->  service  ->  repository
             |                    |             |
            dto                 entity       Spring Data JPA

global/config · global/response · global/exception · global/security
```

- `domain/<feature>`: 기능별 Controller·Service·Repository·Entity·DTO
- `global`: 설정, 응답 envelope, 예외 처리, 인증 공통 코드

인증 API는 `POST /auth/signup`, `POST /auth/login`, `POST /auth/refresh`, `GET /users/me`를 제공한다. 신규 가입자는 이메일 인증 후 로그인할 수 있고, Refresh Token은 DB에서 일회성으로 소비되며 rotation 시 새 access·refresh token 쌍을 발급한다.

- `POST /auth/email-verification/request` — `{ "email": "user@example.com" }`
- `POST /auth/email-verification/confirm` — `{ "email": "user@example.com", "code": "12345" }`
- `POST /auth/password-reset/request` — `{ "email": "user@example.com" }`
- `POST /auth/password-reset/confirm` — `{ "token": "...", "newPassword": "10자 이상" }`

요청 API는 계정 존재 여부를 노출하지 않고 항상 성공 응답을 반환한다. 이메일 인증 코드는 숫자 5자리이며 10분 동안 유효하고, 확인 성공 시 로그인 토큰을 함께 발급한다. SMTP에는 `MAIL_USERNAME`, `MAIL_PASSWORD`를 설정하고 필요하면 `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM`을 덮어쓴다. 비밀번호 재설정 링크의 프론트 주소는 `APP_BASE_URL`로 설정한다.

개발 인수인계와 현재 이슈는 [`docs/developer-handoff.md`](docs/developer-handoff.md), 알림·Web Push 계약은 [`docs/notifications.md`](docs/notifications.md)에서 확인한다.

Lombok은 생성자 주입(`@RequiredArgsConstructor`), 엔티티 접근자와 JPA 기본 생성자(`@Getter`, `@NoArgsConstructor`), 변경 필드 접근자(`@Setter`)에 사용한다.

## Monitoring

OpenAI 토큰·예상 비용·조직 실제 사용액, HTTP 요청률·오류율·지연시간, JVM, HikariCP, 알림·Web Push, 인증 이메일 성공/실패와 미인증 사용자 수를 Prometheus와 Grafana로 확인한다.

```bash
./monitoring/bootstrap.sh
```

처음 실행하면 `.env`에 `METRICS_TOKEN`, `monitoring/.env`에 Grafana 관리자 비밀번호가 생성된다. 백엔드를 한 번 재시작한 뒤 `http://localhost:3000/d/records-overview`에서 프로비저닝된 `RECORDS 운영 현황` 대시보드를 연다. Prometheus는 `http://localhost:9090`에 로컬 바인딩되며, Grafana 외부 공개 시에는 HTTPS 리버스 프록시를 사용한다.

`OPENAI_ADMIN_API_KEY`가 설정되면 OpenAI Costs API에서 조직 전체의 이번 달 실제 사용액을 15분마다 동기화한다. 이 값에는 RECORDS 외에 같은 OpenAI 조직의 다른 프로젝트 비용도 포함된다. 서비스 추정치는 API 응답의 실제 토큰 사용량과 아래 환경변수로 별도 계산한다.

`OPENAI_CREDIT_LIMIT_USD`에는 Billing의 Credit grants에 표시되는 총 크레딧을 입력하고, `OPENAI_CREDIT_START_DATE`에는 발급일을 `yyyy-MM-dd`로 입력한다. OpenAI Costs API는 크레딧 잔액을 반환하지 않으므로 Grafana는 발급일 이후 실제 사용액과 설정값으로 사용률을 계산한다.

`OPENAI_CREDIT_ALERT_EMAIL`을 설정하면 기존 Web Push 구독으로 7일 내 소진 예상, 80% 사용, 95% 사용 시 한 번씩 경고한다. 해당 계정이 웹앱 알림을 허용한 기기에서만 수신된다.

`HERMES_WEBHOOK_URL`과 `HERMES_WEBHOOK_SECRET`을 설정하면 동일한 경고를 Hermes HMAC V2 Webhook으로 먼저 전송하고, 실패하면 Web Push로 대체한다. Hermes route에는 `deliver_only: true`를 사용해 LLM 호출 없이 전달한다.

- `OPENAI_INPUT_USD_PER_MILLION` (기본 `0.05`)
- `OPENAI_CACHED_INPUT_USD_PER_MILLION` (기본 `0.005`)
- `OPENAI_OUTPUT_USD_PER_MILLION` (기본 `0.40`)
- `USD_KRW_RATE` (기본 `1400`)
