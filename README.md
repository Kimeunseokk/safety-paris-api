# 🗼 Safety-Paris API

[![CI](https://github.com/Kimeunseokk/safety-paris-api/actions/workflows/ci.yml/badge.svg)](https://github.com/Kimeunseokk/safety-paris-api/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java%2021-007396?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot%203.3-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-4479A1?style=flat-square&logo=mysql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-DC382D?style=flat-square&logo=redis&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat-square&logo=docker&logoColor=white)

## 💡 이것은 무엇인가

파리 여행 중 겪은 소매치기 등 경범죄 피해를 여행자들이 **제보·공유**하고, 관리자가 승인한 제보를 **지도에 공개**하는 웹 서비스의 백엔드 API입니다.

## ❓ 왜 만드는가

2024 파리 올림픽을 앞두고 파리의 소매치기 범죄가 현지 언론에 자주 보도되는 문제로 떠올랐습니다. 하지만 여행자가 "어디서, 어떤 수법으로" 피해가 일어나는지 미리 알 방법은 마땅치 않았습니다. 그래서 여행자들의 실제 피해 경험을 모아 지도에서 보여주는 서비스를 만들고자 했습니다.

## 🎯 최종적으로 어떻게 되면 최고인가

**파리를 여행하는 한국인 여행자들이 실제로 사용하는 서비스가 되는 것.** 여행자가 직접 피해를 제보하고, 다른 여행자는 그 제보를 지도에서 확인해 같은 피해를 피할 수 있어야 합니다.

## 👥 누가 쓰는가

| 사용자 | 하는 일 |
|---|---|
| **한국인 파리 여행자** (제보자) | 회원가입 후 겪은 피해를 위치·인상착의와 함께 제보 |
| **한국인 파리 여행자** (조회자) | 로그인 없이 지정한 위치 주변의 피해 지점을 지도에서 확인하고, 도움받을 수 있는 기관(현재 주프랑스 한국 대사관) 목록을 확인 |
| **관리자** | 들어온 제보를 검토해 승인(지도에 공개)하거나 거절 |

## 🚫 지금 만들지 않는 것

- 프론트엔드: 지도에서 클릭한 위치 반경(500m·1km·3km 중 선택, 처음 1km)의 제보를 보여 주는 화면 한 페이지(`/map.html`)만 만들고, 로그인·제보 작성·관리자 화면은 만들지 않음
- PostgreSQL·PostGIS 전환: 파리 한 도시의 반경 조회는 MySQL로 충분 ([설계 결정](#-설계-결정))
- 구역별 범죄 통계 ([트러블슈팅 8](#-트러블슈팅))
- 도메인 연결 + HTTPS
- 제보 남용 방지를 위한 Rate Limiting

<br>

| 기간 | 인원 | 역할 | 원본 기획 |
|---|---|---|---|
| 2026.09 ~ 2026.12 | 1인 | 설계 · 구현 · 테스트 · 배포 | 2024년 4인 팀 프로젝트의 SRS·설계 문서 |

> [!NOTE]
> 비용 문제로 배포 서버(AWS EC2)를 중지했습니다. 테스트(CI)는 push마다 계속 실행되며, API는 [로컬 실행](#-로컬-실행) 후 Swagger UI에서 확인할 수 있습니다.

<br>

## 📌 핵심 성과

| 구분 | 내용 | 결과 |
|---|---|---|
| 🔐 보안 | 인증·인가 취약점 3건 재현 및 수정 | 관리자 경로 우회 · Refresh Token 오용 · IDOR 차단 |
| ⚡ 성능 | 관리자 대기 목록 N+1 쿼리 개선 | 요청당 SQL **13회 → 2회** ([측정](perf/results/2026-10-22-admin-pending-n-plus-1.md)) |
| 🗺 위치 | 전체 마커 목록 → 지정한 위치(lat, lng) 기준 반경 내 조회 | 마커 10만 건에서 3km SQL 조회 **72ms → 1.2ms** (인덱스 범위 스캔, API 평균 응답은 10.1ms, 균등 분포 기준 [측정](perf/results/2026-11-29-radius-index-uniform.md)), 사각형 필터 + `ST_Distance_Sphere` 2단계 (이후 공간 인덱스로 교체) |
| 📈 부하 | k6로 반경 조회 부하 측정(2코어, 앱 512MB·힙 128MB) → 결과 500건 상한 → 공간 인덱스 | 밀집 지역 3km: 동시 2개에서 OOM → OOM 없이 초당 약 7건 ([측정](perf/results/2026-12-21-load-result-cap.md)) · 흩어진 1km: 초당 약 15건 → 약 72건 ([측정](perf/results/2026-12-22-load-spatial-index.md)) |
| 🔒 동시성 | 같은 제보 동시 승인 시 마커 중복 → `@Version` 낙관적 락 | 동시 승인 10건에서 마커 **10개 → 1개**, 충돌은 409 |
| ✅ 품질 | 단위·통합 테스트를 CI에서 자동 실행 | 테스트 **60개** |
| 🚀 배포 | GitHub Actions → GHCR → EC2 자동 배포 | 1GB 서버 제약에 맞춰 빌드와 실행 분리 |

<br>

## 📑 목차

- [주요 기능](#-주요-기능)
- [아키텍처](#-아키텍처)
- [기술 스택](#-기술-스택)
- [설계 결정](#-설계-결정)
- [트러블슈팅](#-트러블슈팅)
- [성능 개선](#-성능-개선)
- [테스트](#-테스트)
- [로컬 실행](#-로컬-실행)
- [API 명세](#-api-명세)
- [향후 개선](#-향후-개선)
- [데이터 출처](#-데이터-출처)

<br>

## ✨ 주요 기능

**핵심 흐름**: 사용자 제보 → `Report` 저장(`PENDING`) → 관리자 검토 → 승인 시 `Marker`로 전환되어 지도에 노출

```mermaid
sequenceDiagram
    actor U as 사용자
    actor A as 관리자
    participant API as Safety-Paris API
    participant DB as MySQL

    U->>API: POST /api/reports (제보)
    API->>DB: Report 저장 (PENDING)
    A->>API: PATCH /api/admin/reports/{id}/approve
    API->>DB: Report → APPROVED, Marker 생성 (한 트랜잭션)
    U->>API: GET /api/markers?lat&lng&radius (지정한 위치 기준 지도 조회)
    API->>DB: 사각형 MBRIntersects(공간 인덱스) → ST_Distance_Sphere로 원 밖 제거
```

| 도메인 | 설명 | 기능 |
|---|---|---|
| **User** | 회원. `role`(`USER`/`ADMIN`)로 일반/관리자 구분 | 회원가입(BCrypt), 로그인(JWT Access/Refresh), 토큰 재발급(Redis 대조), 회원 조회(관리자) |
| **Report** | 사용자가 보낸 원본 제보 (승인 전 `PENDING`) | 제보 등록(로그인 회원만), 관리자 대기 목록·승인·거절 |
| **Marker** | 관리자가 승인해 지도에 노출되는 범죄 지점 | 지정한 위치(`lat`, `lng`) 기준 반경 내 조회·상세 조회(로그인 불필요) |
| **HelpLocation** | 도움받을 수 있는 기관 (현재 데이터는 주프랑스 한국 대사관 1곳) | 전체 목록 조회(위치 필터 없음, 로그인 불필요) |

- 인상착의 필드는 전부 선택 입력: 피해자가 기억하지 못할 수 있음을 고려
- 마커 수정·삭제 API를 두지 않아 "임의 수정 방지" 요구사항 충족 (Marker는 관리자 승인으로만 생성)

<br>

## 🏗 아키텍처

```mermaid
flowchart LR
    Client([Client])

    subgraph EC2["AWS EC2 (1GB) · Docker Compose"]
        App["Spring Boot<br/>:8080"]
        MySQL[("MySQL")]
        Redis[("Redis")]
    end

    subgraph CICD["GitHub Actions"]
        Test["test<br/>MySQL·Redis 컨테이너로 전체 테스트"]
        Build["deploy<br/>linux/amd64 이미지 빌드"]
    end

    GHCR[("GHCR")]

    Client -->|HTTP| App
    App --> MySQL
    App --> Redis
    Test -->|성공 시| Build
    Build -->|latest + 커밋 해시 태그| GHCR
    GHCR -->|SSH로 pull 후 앱 컨테이너만 교체| App
```

- 외부에는 `8080`만 공개하고, MySQL·Redis는 컨테이너 내부 네트워크에서만 접근
- 개발/운영 설정 분리: `application-dev.yml`(`ddl-auto: update`) / `application-prod.yml`(`ddl-auto: validate`, DB 비밀번호·JWT 키는 환경변수로 주입)
- DB 스키마와 기준 데이터(도움기관)는 Flyway(`db/migration`)로 관리 → 빈 DB에도 앱 시작 시 자동 적용
- 이미지를 커밋 해시로도 태깅해, 문제가 생기면 `IMAGE_TAG=<커밋 해시> docker compose up -d`로 이전 버전 복구
- 서버의 GHCR 로그인은 배포 중에만 유지하고 끝나면 로그아웃 (서버에 자격증명을 남기지 않음)
- 현재는 서버 중지로 `deploy` 작업을 꺼 둔 상태 (`ci.yml`의 `if: false`), `test`만 실행

<br>

## 🛠 기술 스택

| 분류 | 기술 |
|---|---|
| Language / Framework | Java 21, Spring Boot 3.3.0, Spring Web, Spring Data JPA |
| 보안 | Spring Security (JWT 인증 필터, URL별 접근 제어), JWT (jjwt), BCrypt |
| DB / Cache | MySQL (반경 조회: 공간 인덱스(R-tree) + `ST_Distance_Sphere`), Redis (Refresh Token 저장), Flyway |
| 테스트 | JUnit 5, Mockito, AssertJ, MockMvc, spring-security-test |
| 인프라 / 배포 | Docker, Docker Compose, AWS EC2, GitHub Actions (CI/CD), GHCR |
| API 문서 | springdoc-openapi (Swagger UI) |
| 기타 | Lombok, Bean Validation, spring-dotenv |

<br>

## 🧭 설계 결정

| 결정 | 이유 |
|---|---|
| **Report와 Marker 테이블 분리** | 지도 조회는 승인된 데이터만 담긴 `markers`만 읽어, 승인 전 제보가 실수로 노출될 여지를 구조적으로 없앰 |
| **승인은 하나의 트랜잭션** | 상태 변경(`APPROVED`)과 Marker 생성을 묶어 어긋난 데이터가 생기지 않게 함 |
| **중복 승인 방지** | 세 겹으로 막음: ① 순서대로 들어온 중복은 `Report.approve()`/`reject()`의 `PENDING` 검사(400) ② 동시에 들어와 둘 다 `PENDING`을 읽은 요청은 `@Version` 낙관적 락(409, 마커 INSERT 롤백) ③ 그래도 같은 제보로 마커가 두 번 들어가면 `markers.report_id` UNIQUE 제약(409). UNIQUE는 "마커 2개"만 막고 **승인·거절이 동시에 들어와 "거절됐는데 마커가 있는" 상태**는 못 막아 `@Version`을 유지(`@Version`을 빼고 돌리면 실제로 이 상태가 됨을 테스트로 확인). `PENDING` 검사만으로는 동시 요청을 못 막는다는 것을 재현으로 확인([트러블슈팅 7](#-트러블슈팅)) |
| **로그인 필수 제보** | 익명 대신 작성자를 남겨 장난성 제보를 추적 (장난성 제보는 관리자 거절로 처리) |
| **마커 목록 캐싱 → 반경 조회로 바꾸며 제거** | 전체 목록일 때는 모두가 같은 결과를 조회하고 승인 때만 바뀌어 `@Cacheable`/`@CacheEvict`로 캐싱([성능 개선](#-성능-개선)). 반경 조회로 바꾸면서 결과가 위치(`lat`, `lng`, `radius`)마다 달라져 같은 키가 다시 요청될 일이 거의 없어(적중률 ≈ 0) 제거하고, 인덱스로 조회 자체를 빠르게 함. Redis는 Refresh Token 저장에 계속 사용 |
| **PostGIS 대신 MySQL로 반경 조회** | 서비스 범위가 파리 한 도시이고 필요한 기능은 "반경 내 점 찾기" 하나라 MySQL 8의 `ST_Distance_Sphere`로 충분. PostgreSQL로 바꾸면 DB 이전·Flyway 스크립트·1GB 서버의 운영 부담이 늘어 기존 MySQL에 인덱스만 추가 |
| **위치 획득은 클라이언트 책임** | 서버는 좌표만 받아 조회. 현재 위치, 지도 중심, 검색한 장소 모두 같은 API로 처리하고, 위치 정보는 서버에 저장하지 않음 |
| **반경 조회는 2단계 필터** | ① 원을 감싸는 사각형과 겹치는 점만 `MBRIntersects`로 → 공간 인덱스(`location` = 위도·경도로 DB가 채우는 생성 컬럼, SRID 0)로 후보만 읽음. 처음엔 `BETWEEN` + `(latitude, longitude)` 인덱스였으나 위도 범위만 좁혀져 밀집 데이터에서 전체 스캔으로 바뀌어 교체. `MBRContains`는 경계선 위 점을 빼서 쓰지 않음 ② 후보만 `ST_Distance_Sphere`로 실제 거리를 계산해 원 밖(사각형 모서리) 제거. 거리 함수만 쓰면 모든 행을 계산해야 해 인덱스를 못 탐 ([측정 결과](#-성능-개선)) |
| **사각형과 거리 함수의 지구 반지름 기준 통일** | 흔히 쓰는 근사값(위도 1도 = 111,320m)으로 사각형을 만들면 `ST_Distance_Sphere`의 기준(반지름 6,370,986m → 1도 ≈ 111,195m)보다 사각형이 작아져 동서남북 경계 근처(3km 조회 시 약 3.4m 폭) 마커가 누락될 수 있었음 → 같은 반지름 상수로 통일, 정북·정동 2,998m 마커가 조회되는 경계 테스트로 고정 |
| **좌표는 입력 단계에서 범위 검증** | 반경 조회 파라미터와 제보 등록 좌표 모두 위도 -90~90, 경도 -180 초과~180 이하. `ST_Distance_Sphere`가 받는 범위와 같게 맞춰(경도 -180은 180과 같은 날짜변경선이라 MySQL이 거부), 범위 밖 좌표가 마커가 되어 조회 중 오류가 나지 않도록 저장 전에 400으로 차단 |
| **관리자 계정은 DB에서 지정** | 일반 회원가입 후 DB에서 role 변경 → 회원가입으로 관리자가 될 수 없게 함 |
| **role은 요청마다 DB에서 조회** | JWT에 role을 넣지 않아 권한 변경이 즉시 반영됨. 트래픽이 커지면 role을 JWT에 넣고 Redis 블랙리스트로 변경을 반영하는 방식을 고려 |
| **운영은 `validate` + Flyway** | 앱이 운영 테이블을 임의로 바꾸지 않고, 스키마 변경 이력을 SQL 파일로 관리 |

<br>

## 🔥 트러블슈팅

| # | 문제 | 원인 | 해결 |
|---|---|---|---|
| 1 | 일반 회원이 관리자 API 호출 가능 | 직접 만든 필터와 Spring MVC의 주소 해석 차이 (`;`) | Spring Security 전환, 회귀 테스트 |
| 2 | Refresh Token으로 일반 API 통과 | 두 토큰을 구분할 정보가 없음 | `type` claim 검증 |
| 3 | 다른 회원의 이메일 조회 가능 (IDOR) | 관리자용 API가 관리자 경로 밖에 있음 | `/api/admin/**`로 이동 |
| 4 | 1GB 서버에서 빌드 불가 | 메모리·디스크 부족 | 빌드(GitHub Actions)와 실행(EC2) 분리 |
| 5 | 저장 시각이 9시간 어긋남 | 컨테이너 기본 시간대 UTC | `TZ=Asia/Seoul` |
| 6 | 브라우저에서 JSON 한글 깨짐 | `Content-Type`에 charset 없음 | `charset=UTF-8` 명시 |
| 7 | 동시 승인 시 마커 중복 생성 | 상태 검사와 변경 사이의 경합 (check-then-act) | `@Version` 낙관적 락, 충돌 시 409 |
| 8 | 실제 범죄 통계를 반경 조회에 연결 불가 | 공식 통계는 구역 단위 집계만 제공(좌표 없음), 구역 위험도는 분모 선택에 따라 순위가 뒤바뀜 | 단일 위험도 점수 도입 보류, 반경 조회(제보)와 구역 통계(보조 정보)를 분리하는 방향으로 결정 |

<details>
<summary><b>1. 직접 구현한 JWT 필터의 관리자 권한 우회 → Spring Security 전환</b></summary>
<br>

처음에는 JWT 인증 원리를 이해하기 위해 Spring Security 없이 `OncePerRequestFilter`를 상속한 `JwtAuthFilter` 하나로 인증과 인가를 직접 구현했습니다. 새 API마다 공개 경로 목록을 직접 고쳐야 해서 마커 상세 조회를 빠뜨려 401이 나는 버그도 있었고, 관리자 기능까지 완성한 뒤 Spring Security로 전환했습니다.

**문제**: 전환하며 기존 필터를 다시 점검하다가 **일반 회원이 관리자 API를 호출할 수 있는 구멍**을 발견했습니다. 전환 직전 코드를 따로 띄워 일반 회원(USER) 토큰으로 확인한 결과입니다.

| 요청 | 전환 전 (직접 구현 필터) | 전환 후 (Spring Security) |
|---|---|---|
| `GET /api/admin/reports` | 403 | 403 |
| `GET /api/admin;x=1/reports` | **200 — 우회됨** | 400 — 차단 |
| `PATCH /api/admin;x=1/reports/{id}/approve` | **200 — 일반 회원이 자기 제보를 승인** | 400 — 차단 |

- **원인**: 필터는 주소를 문자열로 비교(`uri.startsWith("/api/admin/")`)했는데, Spring MVC는 `;` 뒷부분(매트릭스 변수)을 무시하고 컨트롤러를 찾음 → **필터와 Spring MVC가 해석하는 주소가 달라** 관리자 검사를 건너뜀
- **해결**: Spring Security의 기본 `StrictHttpFirewall`이 `;`, 인코딩된 `/`, `..` 같은 주소를 요청 단계에서 거절(400). 이 경우를 회귀 테스트(`SecurityConfigTest`)로 고정
- **배운 점**: 보안 로직을 직접 구현하면 주소 정규화 같은 세부 사항을 놓치기 쉽고, 이런 부분을 검증된 프레임워크에 맡기는 이유를 직접 확인

**전환 후 구조**

| 역할 | 전환 전 | 전환 후 |
|---|---|---|
| 토큰 검증 → 사용자 식별 | `JwtAuthFilter` | `JwtAuthFilter` (SecurityContext에 사용자·권한 등록만) |
| 공개 / 로그인 필요 / 관리자 전용 규칙 | 필터 안의 `Set`과 `if`문 | `SecurityConfig`에 선언 (`permitAll`, `authenticated`, `hasRole("ADMIN")`) |
| 401 / 403 응답 | 필터에서 직접 작성 | `AuthenticationEntryPoint` / `AccessDeniedHandler` |
| 컨트롤러로 사용자 전달 | `request.setAttribute("email")` | `@AuthenticationPrincipal` |

- 공개 경로에 HTTP 메서드까지 지정해 더 엄격해짐 (이전엔 `/api/users`가 모든 메서드에 열려 있었으나 이제 회원가입 POST만 공개)
- 정상 요청의 응답(상태 코드, 메시지)은 전환 전과 동일하게 유지해 클라이언트 영향 없음
- 주의한 점: `@Component` 필터의 서블릿 필터 중복 등록 방지, `/error` 경로 허용(막으면 400이 401로 바뀜), `hasRole`의 `ROLE_` 접두사

</details>

<details>
<summary><b>2. Refresh Token이 Access Token으로도 사용됨</b></summary>
<br>

AI 코드 리뷰에서 **Refresh Token(3일)을 `Authorization` 헤더에 넣어도 로그인이 필요한 API가 통과**한다는 지적을 받고, 직접 재현해 확인했습니다. Access Token을 15분으로 짧게 둔 의미가 없어지고, Refresh Token이 유출되면 3일 동안 API를 마음대로 호출할 수 있는 상태였습니다.

| 요청 | 수정 전 | 수정 후 |
|---|---|---|
| Refresh Token으로 `POST /api/reports` | **201 — 인증 통과** | 401 |
| Access Token으로 `POST /api/users/recreate` | 400 (Redis 값 비교에서 거절) | 400 (토큰 종류 검사에서 거절) |

- **원인**: 두 토큰을 같은 형태(subject + 만료시간)로 만들고, `validateToken`은 서명과 만료만 확인 → 서버가 두 토큰을 구분할 방법이 없었음
- **해결**: 발급 시 `type` claim(`access` / `refresh`)을 넣고, `validateToken(token, expectedType)`이 종류까지 확인. 필터는 `ACCESS`, 재발급은 `REFRESH`만 허용 (두 호출부가 같은 함수를 지나가므로 한 곳만 수정)
- **배운 점**: "서명이 유효하다"와 "이 용도로 써도 된다"는 다른 검사. 같은 키로 서명하는 토큰이 여러 종류면 용도를 토큰 안에 명시해야 함

</details>

<details>
<summary><b>3. 일반 회원이 다른 회원의 이메일을 조회할 수 있음 (IDOR)</b></summary>
<br>

`GET /api/users/{id}`가 로그인 여부만 확인해서, 일반 회원이 `id`를 1, 2, 3… 순서대로 바꿔가며 **전체 회원의 이메일을 조회**할 수 있었습니다.

| 요청 | 수정 전 | 수정 후 |
|---|---|---|
| USER 토큰으로 `GET /api/users/2` (다른 회원) | **200 — 이메일 노출** | 경로 삭제 |
| USER 토큰으로 `GET /api/admin/users/2` | — | 403 |
| ADMIN 토큰으로 `GET /api/admin/users/2` | — | 200 |

- **원인**: 원래 관리자가 회원을 조회하려고 만든 API인데 `/api/users/**`에 있어서 `anyRequest().authenticated()`(로그인만 확인) 규칙이 적용됨
- **해결**: `/api/admin/users/{id}`로 옮겨 기존 `/api/admin/**` → `hasRole("ADMIN")` 규칙을 그대로 적용. 관리자 API는 `AdminController` 하나로 모아, 새 관리자 기능도 같은 규칙을 자동으로 받게 함 ([#1](https://github.com/Kimeunseokk/safety-paris-api/pull/1) 구조 정리 → [#2](https://github.com/Kimeunseokk/safety-paris-api/pull/2) 보안 수정)
- **배운 점**: "로그인했는가(인증)"와 "이 데이터를 볼 권한이 있는가(인가)"는 별개. API를 만들 때 경로가 어떤 접근 규칙에 걸리는지 함께 확인해야 함

</details>

<details>
<summary><b>4. 1GB 서버의 메모리·디스크 한계 → 빌드와 실행 분리</b></summary>
<br>

EC2(메모리 1GB, 디스크 8GB)는 앱·MySQL·Redis를 띄우는 것만으로도 빠듯해, 서버에서 Gradle로 이미지까지 빌드하기엔 메모리와 디스크가 부족했습니다. 서버를 키우는 대신 **빌드는 GitHub Actions에서 하고 서버는 GHCR에서 이미지를 받아 실행만** 하도록 분리했고, 이 구조가 그대로 자동 배포(CD)로 이어졌습니다. 개발 Mac(ARM)과 서버(x86_64)의 CPU 아키텍처가 달라 이미지는 `linux/amd64`로 빌드합니다.

</details>

<details>
<summary><b>5. 컨테이너에서 <code>createdAt</code>이 실제보다 9시간 이른 시각으로 저장</b></summary>
<br>

로컬에서 운영과 같은 구성을 Docker Compose로 띄워 검증하던 중, 12시에 등록한 제보의 시각이 03시로 저장되는 것을 발견했습니다. 컨테이너의 기본 시간대가 UTC라 `LocalDateTime.now()`가 UTC 기준이었기 때문으로, 앱 컨테이너에 `TZ=Asia/Seoul`을 지정해 해결했습니다. 배포 전에 운영과 같은 환경을 먼저 띄워 본 덕분에 운영 데이터가 틀어지기 전에 잡았습니다.

</details>

<details>
<summary><b>6. 브라우저에서 JSON 한글이 깨져 보임</b></summary>
<br>

응답 데이터는 정상 UTF-8이었지만 `Content-Type: application/json`에 charset이 없어 일부 브라우저가 다른 인코딩으로 해석했습니다. `server.servlet.encoding.force: true`로 `charset=UTF-8`을 명시해 해결했습니다.

</details>

<details>
<summary><b>7. 같은 제보를 동시에 승인하면 마커가 중복 생성됨 → 낙관적 락</b></summary>
<br>

`approve()`가 `PENDING`일 때만 승인하므로 중복 승인은 막힌다고 생각했지만, 관리자 여러 명이 **같은 제보를 동시에 승인**하는 경우는 검증하지 않았습니다. 로컬에서 앱을 띄우고 같은 제보에 승인 요청 10개를 동시에 보내 재현했습니다.

- **문제**: 10건이 모두 200으로 승인되고 **마커가 10개** 생성됨 (상태를 확인하고 바꾸는 사이에 다른 요청이 끼어드는 check-then-act 경합)
- **원인**: SQL 로그에서 `select ... from reports where id=?` 10번이 첫 `update reports ... where id=?`보다 **모두 먼저** 실행됨 → 10건 모두 `PENDING`을 읽고 검사를 통과. UPDATE는 `id` 조건만 있어 먼저 누가 바꿨는지와 상관없이 모두 성공
- **해결**
  - `Report`에 `@Version` 추가 → UPDATE가 `where id=? and version=?`가 되어, 늦게 커밋한 요청은 수정된 행이 0개 → 충돌 예외로 롤백(이미 실행된 마커 INSERT도 취소)
  - Flyway `V4`로 `reports.version` 컬럼 추가 (`NOT NULL DEFAULT 0`으로 기존 행도 0부터 시작)
  - 충돌 예외(`ObjectOptimisticLockingFailureException`)는 서버 고장이 아닌 정상 충돌이라 500 대신 **409**로 응답하고 ERROR 로그도 남기지 않음 (진짜 장애 로그가 묻히지 않도록)
  - 재시도는 넣지 않음: 다시 시도해도 이미 `APPROVED`라 실패하는 게 맞는 결과

**결과** (로컬, 같은 제보에 승인 요청 10개 동시 전송)

| | 수정 전 | `@Version`만 적용 | 최종 (+ 409 핸들러) |
|---|---|---|---|
| 응답 | 200 × 10 | 200 × 1, **500 × 9** | **200 × 1, 409 × 9** |
| 생성된 마커 | **10개** | 1개 | **1개** |
| 서버 ERROR 로그 | 0건 | 9건 | 0건 |

- 락을 걸기 전에 **실패하는 재현 테스트**(`ReportApproveConcurrencyTest`)를 먼저 커밋하고, 수정 커밋에서 같은 테스트를 통과시킴 ([#7](https://github.com/Kimeunseokk/safety-paris-api/pull/7))
- **배운 점**: 한 요청 안에서 맞는 검사도 동시 요청에서는 깨질 수 있음. "확인 후 변경"하는 로직은 동시에 들어오는 경우를 따로 검증해야 함

**이후: DB 제약 추가** — `markers`에 어느 제보에서 나온 마커인지 연결하는 컬럼이 없어, "제보 1건당 마커 1개"를 승인 코드 한 곳(`PENDING` 검사·`@Version`)만 지키고 있었습니다. 승인을 거치지 않는 경로가 생기면 DB가 중복을 막지 못해, Flyway `V5`로 `markers.report_id`(NOT NULL) + UNIQUE + FK를 추가했습니다 ([#9](https://github.com/Kimeunseokk/safety-paris-api/pull/9)).
- 추가 직후 동시 승인에서 늦은 요청이 409가 아닌 **DB 데드락(500)**으로 실패: 마커 INSERT는 `save()` 즉시(IDENTITY), 제보 UPDATE는 커밋 직전에 실행돼 새 FK·UNIQUE 락이 엇갈림 → 승인 시 제보 UPDATE를 먼저 `flush`해 늦은 요청이 INSERT 전에 낙관적 락 충돌(409)로 끝나도록 순서를 바꿈
- UNIQUE 위반은 `uk_markers_report_id`일 때만 409로 응답하고, 그 밖의 제약 위반(NOT NULL·FK 등)은 버그가 숨지 않도록 500 유지

</details>

<details>
<summary><b>8. 실제 범죄 통계를 반경 조회에 연결할 수 없음 → 단일 위험도 점수 보류 (미해결)</b></summary>
<br>

서비스에 실제 데이터를 붙이려고 2024년 프랑스 공식 범죄 통계를 분석했습니다.

- **문제**: 이 서비스는 제보 좌표를 반경으로 조회하는데, 공식 통계에는 **사건별 좌표가 없고 구역(arrondissement) 단위 건수만** 있어 반경 조회에 넣을 수 없음
- **원인**: 반경 조회 대신 구역별 위험도로 보여주려 하자 **무엇으로 나누느냐(분모)에 따라 위험한 구역의 순위가 뒤바뀜**

  | 분모 | 과대평가되는 구역 | 이유 |
  |---|---|---|
  | 없음 (건수 그대로) | 인구가 많은 구역 | 사람이 많을수록 건수도 많아, 위험도가 아니라 규모를 반영 |
  | 주민 1인당 | 주민은 적고 관광객이 많은 도심 구역 | 소매치기 피해자는 주로 주민이 아니라 방문객인데, 분모에는 방문객이 빠져 있음 |

- **판단**: 어느 분모를 골라도 특정 구역이 과대평가되어, 하나의 점수로 "이 구역이 더 위험하다"고 보여주면 여행자에게 잘못된 정보를 줄 수 있음 → **단일 위험도 점수는 도입하지 않고** 분석 단계에서 멈춤
- **다음 방향**: 반경 조회(제보 좌표)와 구역 통계를 분리. 구역 통계는 위험도 점수가 아닌 보조 정보로, 지표를 바꿔 가며 비교해 볼 수 있게 별도 모듈로 구현 예정 ([향후 개선](#-향후-개선))

</details>

<br>

## ⚡ 성능 개선

<details>
<summary><b>반경 조회 측정: 마커 10만 건에서 3km SQL 조회 72ms → 1.2ms (인덱스 범위 스캔)</b></summary>
<br>

> 출처: [perf/results/2026-11-29-radius-index-uniform.md](perf/results/2026-11-29-radius-index-uniform.md) (균등 분포 기준. 실제 통계 기반 분포에서는 [2026-12-02 측정](perf/results/2026-12-02-radius-stat-based.md) 참고)

**측정 조건**: 로컬, Docker MySQL, 마커 10만 건을 일드프랑스 범위(위도 48.12~49.24, 경도 1.45~3.56)에 고르게 분포, 기준점 (48.8566, 2.3522). SQL은 `EXPLAIN ANALYZE`로 쿼리마다 3회 실행해 1회차를 버리고 2·3회차 값을 사용

**SQL 실행 시간 (반경 3km, `EXPLAIN ANALYZE`)**

| 방식 | 접근 방식 | 읽은 범위 | 시간 | 결과 |
|---|---|---|---|---|
| 거리 계산만 (`ST_Distance_Sphere`만) | 전체 스캔 | 100,001행 | 118ms | 154건 |
| 2단계 필터, 인덱스 없음 (`IGNORE INDEX`) | 전체 스캔 | 100,001행 | 72ms | 154건 |
| **2단계 필터, 인덱스 사용 (실제 API)** | **인덱스 범위 스캔** | **인덱스 항목 4,900건** | **약 1.2ms** | 154건 |

- 인덱스를 쓰면 SQL 실행 시간이 전체 스캔 대비 **약 60배** 빠르고, 세 방식의 결과가 모두 154건으로 같음 → 사각형 1단계 필터가 결과를 빠뜨리지 않음
- 인덱스가 읽은 4,900건은 **위도 띠**(위도 조건만 만족) 건수와 같음. 사각형 안은 198건이지만, 복합 인덱스 `(latitude, longitude)`는 선두 컬럼인 위도 범위만큼 읽고 경도 조건은 ICP(Index Condition Pushdown)로 인덱스 안에서 거름
- 인덱스가 없어도 2단계 필터(72ms)가 거리 계산만 하는 쿼리(118ms)보다 빠름: 값싼 `BETWEEN`에서 먼저 탈락한 행은 거리 계산을 하지 않기 때문
- 데이터가 더 늘어 위도 띠가 커지면 SPATIAL 인덱스(R-tree)로 사각형 범위만 읽는 방식을 검토
- 이후 밀집 데이터(마커 99,110건)에서 위도 띠가 커져 옵티마이저가 전체 스캔을 고르자 SPATIAL 인덱스로 바꿈: 흩어진 1km 조회 부하 처리량 초당 약 15건 → 약 72건, 결과는 역 254곳 1km와 밀집 지점 3km에서 건수·id 합계까지 같음 ([측정](perf/results/2026-12-22-load-spatial-index.md))

**API 평균 응답 시간** (ApacheBench 동시 1, 워밍업 100건 후 1,000건 × 3회 평균, 개발 설정이라 `show-sql` 켠 상태 → SQL 로그 출력 시간 포함)

| 반경 | 결과 | 평균 응답 | 처리량 |
|---|---|---|---|
| 500m | 7건 | 3.6ms | 282.7 req/s |
| 3km | 154건 | 10.1ms | 98.6 req/s |
| 5km | 415건 | 15.4ms | 65.0 req/s |

- DB 조회는 1~2ms 수준이라, 결과 건수에 따라 늘어나는 시간은 객체 변환·JSON 직렬화로 보임. SQL 로그는 요청당 반경 쿼리 1줄이라 결과 건수와 상관없이 일정 (구간별로 나눠 측정하지는 않음)
- 아직 검증하지 않은 것: `show-sql`을 끈 상태, 동시 요청 2개 이상, 운영 서버(EC2)

</details>

<details>
<summary><b>관리자 대기 제보 목록의 N+1 쿼리: 요청당 SQL 13회 → 2회</b></summary>
<br>

관리자 대기 목록(`GET /api/admin/reports`)에서 제보 목록 쿼리 1번 뒤에 **제보마다 작성자 조회 쿼리가 하나씩 더** 실행됐습니다.

- **원인**: `Report.user`가 지연 로딩(`LAZY`)이라, 응답 DTO를 만들며 `report.getUser().getNickname()`을 부를 때마다 작성자를 따로 조회
- **해결**: 엔티티의 `LAZY`는 그대로 두고, 작성자가 필요한 이 조회에만 `@EntityGraph(attributePaths = "user")`로 함께 조회
  - `EAGER`는 목록 조회에서 같은 문제가 생기고 제보를 조회하는 모든 곳에 적용되어 제외
  - 캐시는 대기 목록이 제보·승인·거절 때마다 바뀌고 관리자만 호출해 효과가 적어 제외

**측정** (로컬, 서로 다른 작성자의 PENDING 제보 11건, Hibernate SQL 로그) — 출처: [perf/results/2026-10-22-admin-pending-n-plus-1.md](perf/results/2026-10-22-admin-pending-n-plus-1.md)

| 쿼리 | 수정 전 | 수정 후 |
|---|---|---|
| 관리자 확인 (인증 필터, N+1과 무관) | 1 | 1 |
| 제보 목록 | 1 (`reports`만) | 1 (`reports join users`) |
| 작성자 조회 `users where id=?` | **11** | **0** |
| **합계** | **13** | **2** |

</details>

<details>
<summary><b>마커 목록 Redis 캐싱: 평균 응답 8.95ms → 3.52ms (이후 반경 조회 전환으로 제거)</b></summary>
<br>

마커 목록은 모든 사용자가 지도를 열 때마다 조회하지만, 관리자 승인 때만 바뀝니다. 수정·삭제 API도 없어 캐시를 비워야 하는 시점이 승인 하나뿐이라 `@Cacheable("markers")`로 캐싱하고, 승인 시 `@CacheEvict(allEntries = true)`로 무효화했습니다.

**측정** (로컬, 마커 1,000개, ApacheBench, 워밍업 100건 후 요청 1,000건(동시 1)씩 3회 평균) — 출처: [perf/results/2026-11-06-marker-list-redis-cache.md](perf/results/2026-11-06-marker-list-redis-cache.md)

| | 캐싱 전 | 캐싱 후 |
|---|---|---|
| 평균 응답 시간 | 8.954ms | **3.524ms** (약 60.6% 단축) |
| 처리량 | 114.39 req/s | **291.40 req/s** (약 2.5배) |

- 두 상태 모두 회차가 갈수록 빨라졌습니다. JVM JIT 최적화가 워밍업 100건으로 끝나지 않은 영향으로 보고, 3회 평균으로 비교했습니다.
- 아직 검증하지 않은 것: 운영 서버(EC2)에서의 측정, 조회와 승인이 동시에 일어날 때 옛 목록이 캐시에 저장될 수 있는 경합

**이후: 반경 조회로 바꾸며 캐시 제거** — 지도 조회를 전체 목록에서 지정한 위치(`lat`, `lng`) 기준 반경(`radius`) 조회로 바꾸면서, 캐시 키가 위치마다 달라져 적중할 일이 거의 없어졌습니다. 캐시를 유지하면 Redis 왕복 비용과 위치 조합별 키만 쌓여 `@Cacheable`/`@CacheEvict`를 제거하고, 대신 `(latitude, longitude)` 인덱스로 필요한 범위만 읽도록 했습니다(이후 공간 인덱스로 교체, [설계 결정](#-설계-결정)).

</details>

<br>

<details>
<summary><b>반경 조회 부하 측정: OOM → 결과 500건 상한 → 공간 인덱스</b></summary>
<br>

**측정 조건**: 로컬 Docker, 운영 서버(EC2 2 vCPU·1GB)와 비슷하게 앱·MySQL이 2코어를 나눠 씀(앱 512MB·힙 128MB, MySQL 448MB). 마커 99,110건(실제 통계 기반 분포), k6로 동시 사용자(VU)를 단계별로 늘림. 모든 단계를 macOS 저전력 모드에서 측정
- **A**: 밀집 지점(에티엔 마르셀) 반경 3km, 반경 안 51,870건
- **B**: 파리 철도역 254곳 중 무작위 1곳, 반경 1km

| 단계 | 바꾼 것 | A (밀집 3km) | B (흩어진 1km) | 출처 |
|---|---|---|---|---|
| 1 | 기준점 | 동시 2개에서 OOM, 톰캣 연결 스레드가 죽어 재시작 전까지 멈춤 | MySQL 전체 스캔으로 2코어가 참, 초당 약 13건 | [측정](perf/results/2026-12-20-load-baseline.md), [후속](perf/results/2026-12-21-load-baseline-followup.md) |
| 2 | 결과 500건 상한 (SQL `ORDER BY … LIMIT`, `truncated`) | OOM 없음, 초당 1건 미만 → **약 7건** | 약 15% 증가, 병목은 그대로 MySQL 전체 스캔 | [측정](perf/results/2026-12-21-load-result-cap.md) |
| 3 | 공간 인덱스 (`MBRIntersects`) | 그대로(초당 약 7~8.6건), 51,870건을 읽고 정렬하는 일은 인덱스로 줄지 않음 | 초당 약 15건 → **약 72건**, 200 VU까지 에러 0건 | [측정](perf/results/2026-12-22-load-spatial-index.md) |

- 각 단계는 직전 측정에서 확인한 병목 하나만 고치고 같은 조건으로 다시 잼
- 공간 인덱스 적용 직후 측정용 MySQL이 한 번 OOM으로 종료됨. 임시 DB에서 재현되지 않아 원인은 확인 못 함 → 운영 적용 여부는 아직 판단하지 않음
- 남은 문제는 A(밀집 지역의 넓은 반경). 다음 후보는 구역 집계로 응답하기

</details>

<br>

## 🧪 테스트

단위 테스트 + MockMvc·DB 통합 테스트 **60개**, push마다 GitHub Actions에서 자동 실행됩니다. 자세한 작성 방식은 [`TESTING.md`](TESTING.md) 참고.

| 테스트 | 확인하는 것 |
|---|---|
| `UserServiceTest` | 회원가입·로그인·토큰 재발급 성공/실패 |
| `JwtTokenProviderTest` | 토큰 생성·검증·만료, 다른 종류(access/refresh) 토큰 거절 |
| `JwtAuthFilterTest` | 유효한 토큰일 때만 SecurityContext에 사용자·권한 등록 |
| `ReportServiceTest` | 승인 시 Marker 저장, 거절 시 저장 안 함, 재승인 차단 |
| `ReportApproveConcurrencyTest` | 실제 MySQL로 ① 같은 제보를 10개 스레드가 동시에 승인 → 성공 1·실패 9(낙관적 락·`PENDING` 검사·UNIQUE 위반만 허용)·마커 1개 ② 승인·거절 동시 요청 20회 → 하나만 성공, 최종 상태와 마커 일치 |
| `MarkerReportUniqueTest` | 실제 MySQL로 같은 제보로 마커를 두 번 저장하면 `uk_markers_report_id` 위반으로 거부 |
| `MarkerServiceTest` | 없는 마커 조회 시 404, 반경 조회 사각형 범위 계산 |
| `MarkerRadiusQueryTest` | 실제 MySQL로 반경 조회: 1/2.9km 포함·3.1/10km 제외, 사각형 모서리 제외, 정북·정동 2,998m 경계 포함, 상한(500) 이하면 전부·초과하면 가까운 순 500건과 `truncated`, 사각형 경계선 위 마커 포함, 위도 90도 조회 |
| `SecurityConfigTest` | URL별 접근 규칙(공개/401/403/통과, 지도 화면 `/map.html`만 공개), 세미콜론 주소 우회 차단, 회원 조회 관리자 전용, 범위 밖 좌표 제보 400 |
| `GlobalExceptionHandlerTest` | 예외별 JSON 에러 응답 (400·404·409, 검증 실패 메시지, 깨진 JSON, 반경 조회 파라미터 오류, 낙관적 락 충돌, 마커 중복 409·다른 제약 위반 500) |

<br>

## 🚀 로컬 실행

```bash
# 1. 프로젝트 루트에 .env 작성
DB_PASSWORD=원하는_비밀번호
JWT_SECRET_KEY=base64_인코딩된_키   # openssl rand -base64 64 로 생성

# 2. 운영과 같은 구성(앱 + MySQL + Redis)으로 실행
docker compose up -d --build

# 3. 테스트
./gradlew test
```

- 테스트는 개발 설정(`localhost:3306`의 `safetyparis` DB, `localhost:6379` Redis)으로 접속하므로 MySQL과 Redis를 따로 띄워야 함
  - 2번의 compose는 MySQL·Redis 포트를 외부에 열지 않아 테스트에서 접속할 수 없음
  - 개발 설정은 `root` 계정과 `.env`의 `DB_PASSWORD`로 접속하므로 **MySQL root 비밀번호를 `.env`의 `DB_PASSWORD`와 같게** 설정
  - 예: `docker run -d -p 3306:3306 -e MYSQL_ROOT_PASSWORD=$DB_PASSWORD -e MYSQL_DATABASE=safetyparis mysql:8.0` (Redis는 `docker run -d -p 6379:6379 redis:7`)
  - `MYSQL_DATABASE`로 `safetyparis` DB가 만들어지므로 `CREATE DATABASE`는 필요 없음 (이미 있는 MySQL을 쓰면 `CREATE DATABASE safetyparis;` 먼저 실행). 테이블은 앱·테스트 시작 시 Flyway가 생성

실행 후 Swagger UI: http://localhost:8080/swagger-ui/index.html

지도 화면(지도에서 클릭한 위치 반경(500m·1km·3km 중 선택, 처음 1km)의 제보를 보여 주는 화면): http://localhost:8080/map.html

<br>

## 📖 API 명세

전체 명세와 요청/응답 형식은 **Swagger UI**에서 확인하고 바로 호출해 볼 수 있습니다. springdoc이 컨트롤러·DTO(검증 어노테이션 포함)를 읽어 명세를 자동 생성하므로 코드와 문서가 항상 일치합니다.

| 기능 | Method | Endpoint | 인증 |
|---|---|---|---|
| 회원가입 | `POST` | `/api/users` | 불필요 |
| 로그인 | `POST` | `/api/users/login` | 불필요 |
| 토큰 재발급 | `POST` | `/api/users/recreate` | 불필요 (Refresh Token 제출) |
| 회원 조회 | `GET` | `/api/admin/users/{id}` | 관리자 |
| 반경 내 마커 | `GET` | `/api/markers?lat={위도}&lng={경도}&radius={미터}` | 불필요 |
| 마커 상세 | `GET` | `/api/markers/{id}` | 불필요 |
| 도움기관 목록 | `GET` | `/api/help-locations` | 불필요 |
| 제보 등록 | `POST` | `/api/reports` | 로그인 |
| 대기 제보 목록 | `GET` | `/api/admin/reports` | 관리자 |
| 제보 승인 | `PATCH` | `/api/admin/reports/{id}/approve` | 관리자 |
| 제보 거절 | `PATCH` | `/api/admin/reports/{id}/reject` | 관리자 |

- 인증 실패 401 `{"message": "인증이 필요합니다."}`, 권한 부족 403 `{"message": "관리자 권한이 필요합니다."}`
- 로그인이 필요한 요청은 `Authorization: Bearer <accessToken>` 헤더 사용

<details>
<summary>요청/응답 예시</summary>

**회원가입** — `POST /api/users`
```json
{ "email": "user@example.com", "password": "password123", "nickname": "닉네임" }
```

**로그인** — `POST /api/users/login`
```json
// Request
{ "email": "user@example.com", "password": "password123" }
// Response
{
  "user": { "id": 1, "email": "user@example.com", "nickname": "닉네임" },
  "accessToken": "eyJhbGciOiJIUzUxMiJ9... (15분 만료)",
  "refreshToken": "eyJhbGciOiJIUzUxMiJ9... (3일 만료, Redis에도 저장)"
}
```

**토큰 재발급** — `POST /api/users/recreate`
```json
// Request
{ "token": "Refresh Token" }
// Response
{ "accessToken": "새로 발급된 토큰", "refreshToken": "기존 값 그대로" }
```
Refresh Token은 서명 검증뿐 아니라 Redis에 저장된 값과 완전히 일치해야 재발급됩니다 (탈취 대응).

**제보 등록** — `POST /api/reports` (인상착의 필드는 전부 선택)
```json
// Request
{
  "latitude": 48.8584, "longitude": 2.2945,
  "ageGroup": "20대", "gender": "남성", "clothing": "검은 후드티, 청바지", "race": "백인",
  "headCount": 2, "height": "180cm대", "build": "마른 체형", "hasBeard": true, "hasGlasses": false,
  "locationDescription": "에펠탑 앞 광장", "stolenItems": "지갑",
  "storyContent": "사진을 찍는 사이 지갑을 빼감"
}
// Response 201
{ "reportId": 1, "status": "PENDING", "createdAt": "2026-10-07T16:32:57" }
```

**반경 내 마커** — `GET /api/markers?lat=48.8566&lng=2.3522&radius=3000`
- `lat`(-90~90), `lng`(-180 초과~180) 필수, `radius`는 선택(기본 3000, 1~5000m)
- 범위를 벗어나거나 누락되면 400 `{"message": "잘못된 요청입니다."}`
- 한 번에 최대 500건, 기준점에서 가까운 순. 반경 안 마커가 500건보다 많으면 `truncated: true` (지도를 확대하라는 안내에 사용)
```json
{ "markers": [{ "id": 1, "latitude": 48.8584, "longitude": 2.2945, "createdAt": "2026-10-07T16:32:57" }], "truncated": false }
```

**마커 상세** — `GET /api/markers/{id}`
```json
{
  "id": 1, "latitude": 48.8584, "longitude": 2.2945,
  "ageGroup": "20대", "gender": "남성", "clothing": "검은 후드티, 청바지", "race": "백인",
  "headCount": 2, "height": "180cm대", "build": "마른 체형", "hasBeard": true, "hasGlasses": false,
  "locationDescription": "에펠탑 앞 광장", "stolenItems": "지갑",
  "storyContent": "사진을 찍는 사이 지갑을 빼감", "createdAt": "2026-10-07T16:32:57"
}
```

**도움기관 목록** — `GET /api/help-locations`
```json
[{ "id": 1, "name": "주프랑스 한국 대사관", "latitude": 48.8738, "longitude": 2.304,
   "phoneNumber": "+33-1-4753-6996", "type": "EMBASSY" }]
```
</details>

<br>

## 🔜 향후 개선

- [ ] Swagger UI에 JWT 인증(Authorize) 설정: 로그인이 필요한 API도 브라우저에서 바로 호출
- [ ] 도메인 연결 + HTTPS (현재는 IP·HTTP라 토큰이 평문 전송됨)
- [ ] 예외별 상태 코드 세분화 (로그인 실패 401, 중복 이메일·이미 처리된 제보 409)
  - 현재 이미 처리된 제보: 순서대로 들어온 중복은 400(`PENDING` 검사), 동시에 들어온 중복만 409(낙관적 락)
- [ ] 제보 남용 방지를 위한 Rate Limiting
- [ ] N+1 쿼리 수를 고정하는 회귀 테스트
- [ ] 구역별 범죄 통계 비교 모듈을 별도로 구현: 2024년 구역별 범죄 통계와 구역 경계 폴리곤을 PostgreSQL + PostGIS에 적재해, 지표(건수, 주민 1인당, 면적당)를 바꿔 가며 OpenLayers 지도에 비교 표출 ([트러블슈팅 8](#-트러블슈팅))
  - 메인 서비스 DB는 바꾸지 않음: 반경 조회(제보)는 기존 MySQL 유지 ([설계 결정](#-설계-결정))

<br>

## 📚 데이터 출처

성능 측정용 데이터는 실제 공개 통계에 맞춰 만들었습니다. 무엇이 실제 통계이고 무엇이 가정인지, 원본에서 거른 조건은 [`perf/README.md`](perf/README.md)에 있습니다.

| 데이터 | 출처 | 라이선스 |
|---|---|---|
| 파리 구별 "신체 접촉 없는 절도" 건수 (2016~2025년, 단위: 진술을 받은 피해자 수) | 프랑스 내무부 통계국(SSMSI), [data.gouv.fr](https://www.data.gouv.fr/datasets/bases-statistiques-communale-departementale-et-regionale-de-la-delinquance-enregistree-par-la-police-et-la-gendarmerie-nationales), 2026-07-09 갱신 | Licence Ouverte 2.0 |
| 역별 2024년 검표 수 | Île-de-France Mobilités, [Historique des données de validation sur le réseau ferré](https://data.iledefrance-mobilites.fr/explore/dataset/histo-validations-reseau-ferre/) | ODbL ([`perf/data/README.md`](perf/data/README.md)) |
| 역 위치·소속 구 | Île-de-France Mobilités, [Référentiel des arrêts : Zones d'arrêts](https://data.iledefrance-mobilites.fr/explore/dataset/zones-d-arrets/), 2026-12-01 갱신 | Licence Ouverte 2.0 |

