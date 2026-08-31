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

인증 API는 `POST /auth/signup`, `POST /auth/login`, `POST /auth/refresh`, `GET /users/me`를 제공한다. Refresh Token은 DB에서 일회성으로 소비되며 rotation 시 새 access·refresh token 쌍을 발급한다.

개발 인수인계와 현재 이슈는 [`docs/developer-handoff.md`](docs/developer-handoff.md), 알림·Web Push 계약은 [`docs/notifications.md`](docs/notifications.md)에서 확인한다.

Lombok은 생성자 주입(`@RequiredArgsConstructor`), 엔티티 접근자와 JPA 기본 생성자(`@Getter`, `@NoArgsConstructor`), 변경 필드 접근자(`@Setter`)에 사용한다.

## Monitoring

OpenAI 토큰·예상 비용, HTTP 요청률·오류율·지연시간, JVM, HikariCP, 알림 스케줄러와 Web Push 상태를 Prometheus와 Grafana로 확인한다.

```bash
./monitoring/bootstrap.sh
```

처음 실행하면 `.env`에 `METRICS_TOKEN`, `monitoring/.env`에 Grafana 관리자 비밀번호가 생성된다. 백엔드를 한 번 재시작한 뒤 `http://localhost:3000/d/records-overview`에서 프로비저닝된 `RECORDS 운영 현황` 대시보드를 연다. Prometheus는 `http://localhost:9090`에 로컬 바인딩되며, Grafana 외부 공개 시에는 HTTPS 리버스 프록시를 사용한다.

OpenAI 비용은 API 응답의 실제 토큰 사용량과 아래 조정 가능한 환경변수로 계산한 서비스 추정치다. OpenAI 계정 전체 청구액과는 다를 수 있다.

- `OPENAI_INPUT_USD_PER_MILLION` (기본 `0.05`)
- `OPENAI_CACHED_INPUT_USD_PER_MILLION` (기본 `0.005`)
- `OPENAI_OUTPUT_USD_PER_MILLION` (기본 `0.40`)
- `USD_KRW_RATE` (기본 `1400`)
