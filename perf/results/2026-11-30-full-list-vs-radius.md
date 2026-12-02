# 2026-11-30 전체 목록 vs 반경 조회 (균등 분포 10만 건)

> 이 파일은 2026-12-02에 측정 규칙을 만들면서 작성했습니다. README에는 이 측정이 인용돼 있지 않았고, 2026-11-30 측정 때 작성한 보고서와 ApacheBench 원본 출력으로 채웠습니다.

## 1. 질문
"전체 목록 → 반경 조회" 전환(PR #6, 커밋 `1b675c2`)의 근거로, 같은 마커 10만 건에서 전체 목록(캐시 없음 / Redis 캐시)과 반경 3km 조회의 응답 크기와 응답 시간은 얼마나 다른가?

## 2. 코드
- 전체 목록: 전환 직전 커밋 `d33d9df` (`1b675c2^`)를 `git worktree`로 따로 체크아웃해 포트 8082로 실행
  - 캐시 없음: 측정용으로 `MarkerService`의 `@Cacheable("markers")`와 `ReportService`의 `@CacheEvict` 두 줄을 주석 처리 (커밋 안 함, 측정 후 worktree 삭제)
  - Redis 캐시: 그대로 실행
- 반경 조회: 당시 `main` `c04183c`를 포트 8081로 실행 (V5 적용 전)

## 3. 데이터
- 측정용 스키마 2개: `safetyparis_perf_old`(전환 전 코드, Flyway V1~V2, 위도·경도 인덱스 없음), `safetyparis_perf_new`(전환 후 코드, V1~V4)
- 마커 10만 건을 한 번 생성해 id까지 그대로 두 스키마에 복사 (건수, id 1~100,000, 위도·경도 합계, 서로 다른 행 0건으로 같음을 확인)
- 분포: 일드프랑스 범위(위도 48.12~49.24, 경도 1.45~3.56)에 균등 — **가정** (근거 있는 분포가 아님)
- 생성: MySQL 재귀 CTE + `RAND()` (시드 없음, 재현 불가)

```sql
SET SESSION cte_max_recursion_depth = 100000;
INSERT INTO safetyparis_perf_old.markers (latitude, longitude, location_description, story_content, created_at)
WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 100000)
SELECT 48.12 + RAND() * 1.12, 1.45 + RAND() * 2.11, 'perf-seed', 'perf-seed', NOW(6) FROM seq;
INSERT INTO safetyparis_perf_new.markers SELECT * FROM safetyparis_perf_old.markers;
```

## 4. 환경
- 하드웨어: Apple M4 (10코어), 메모리 16GB / OS: macOS 15.7.4
- JVM: Temurin 21.0.9, `bootRun` 기본 힙 (같은 JDK 기본값 시작 256MB, 최대 4GB. 실행 중인 프로세스 확인은 못 함)
- DB: Docker Desktop `mysql--container` (`SELECT VERSION()` = 26.7.0)
- Redis: 로컬 Homebrew `redis-server` (6379)
- 프로필: `dev`, `show-sql: true`

## 5. 방법
```bash
ab -n 100 -c 1 <URL>            # 워밍업
ab -n <N> -c 1 <URL>  # × 3회
curl -s -o /dev/null -w '%{size_download}' <URL>   # 응답 크기 1회
```
- 전체 목록: `http://localhost:8082/api/markers`, 반경: `http://localhost:8081/api/markers?lat=48.8566&lng=2.3522&radius=3000`
- 요청 수: Redis 캐시·반경은 1,000건, 캐시 없음은 요청 1건에 약 1.4초라 200건으로 줄임

## 6. 결과

| 마커 10만 건 | 응답 크기 | 평균 응답 (1 / 2 / 3회) | 평균 | 처리량 평균 | 요청 수 | 실패 |
|---|---|---|---|---|---|---|
| 전체 목록 (캐시 없음) | 11,367,033 B | 1,390.789 / 1,453.112 / 1,424.381ms | 1,422.8ms | 0.70 req/s | 200 × 3 | 0 |
| 전체 목록 (Redis 캐시) | 11,367,033 B | 339.921 / 337.116 / 344.340ms | 340.5ms | 2.94 req/s | 1,000 × 3 | 0 |
| 반경 3km (146건) | 16,592 B | 10.237 / 9.902 / 10.027ms | 10.06ms | 99.5 req/s | 1,000 × 3 | 0 |

- 회차 간 최대 차이: 캐시 없음 4.5%, Redis 캐시 2.1%, 반경 3.4%
- Redis 캐시 값 1개(`markers::SimpleKey []`)의 크기: 약 7.1MB (`MEMORY USAGE`), TTL 없음
- 캐시 미스인 첫 요청: 2.44초 (앱 시작 직후, 표에는 넣지 않음)
- 캐시가 실제로 동작했는지: 캐시 있음은 마커 조회 SQL 1회뿐, 캐시 없음은 요청마다 SQL 실행(총 706회)으로 확인
- OOM, 타임아웃, Redis 직렬화 오류 없음

## 7. 걸린 시간
- ab 출력 파일 저장 시각 기준 2026-11-30 17:28:17(첫 워밍업 끝) ~ 18:03:28(마지막 측정 끝). 앱 실행은 17:26~17:27
- 정확한 시작 시각은 기록하지 않음 (확인 못 함)

## 8. 확인 못 한 것
- 캐시 상태에서 남은 340ms의 구간별 분해(Redis에서 7.1MB 읽기·역직렬화 / JSON 직렬화 / 전송): 확인 못 함
- 동시 2 이상, Redis에 큰 값이 있을 때 다른 요청(Refresh Token 조회)이 기다리는지: 확인 못 함
- 클라이언트가 11MB를 받아 마커 10만 개를 그리는 비용: 확인 못 함
- 반경 결과 146건이 [2026-11-29](2026-11-29-radius-index-uniform.md)의 154건과 다른 것은 데이터를 새로 무작위 생성했기 때문 (면적 비율 기대값 약 147건, **추정**)

## 9. 결론
- 반경 3km는 전체 목록보다 응답 크기가 약 685분의 1, 응답 시간이 캐시 없음 대비 약 141배, Redis 캐시 대비 약 34배 빠름
- 캐시는 DB 조회만 없애고 10만 건 직렬화·전송 비용은 남아 4.2배밖에 줄지 않음 → "필요한 범위만 조회"로 바꾼 근거
- 두 API는 기능이 다르므로 "같은 일을 빨리"가 아니라 "지도 화면에 필요한 만큼만 보냄"으로 설명해야 함
- 이후: 분포가 균등이라 근거가 약해, [2026-12-02](2026-12-02-radius-stat-based.md)에 실제 통계 기반 분포로 다시 측정
