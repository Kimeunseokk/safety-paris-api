# 2026-12-21 부하 측정 1단계 후속 확인: actuator 차단, 앱 멈춤의 조건, 실행 계획, 힙 256MB

[2026-12-20 기준 측정](2026-12-20-load-baseline.md)의 핵심 주장 네 가지를 다시 확인했습니다. 기준 측정 파일과 그 수치는 바꾸지 않았고(`CLAUDE.md` 규칙), 달라진 판단은 아래 9번에 적었습니다.

## 1. 질문
1. 운영 구성(`prod` 프로필)에서 `/actuator`가 막혀 있는가? curl 출력으로 증거를 남긴다
2. "A 부하로 앱이 멈추면 재시작 전까지 회복 안 됨"이 항상 맞는가? A-fine-3은 일부 회복했다
3. B의 병목 근거로 쓴 "전체 스캔"이 이번 측정 DB(MySQL 8.0.46)에서도 맞는가? 기준 측정은 2026-12-02 `EXPLAIN`(다른 MySQL)을 가져다 쓴 추정이었다
4. 힙 128MB 조건 대신 운영과 비슷한 힙 256MB(추정)에서는 A가 어떻게 되는가?

## 2. 코드
- 브랜치 `perf/load-baseline`. 앱 이미지는 기준 측정과 같은 이미지 `6594588e2493`(커밋 `e065f46`의 코드)
- 측정용 변경 1건: `perf/load/docker-compose.yml`에 `JAVA_TOOL_OPTIONS: ${PERF_JAVA_OPTS:-}` 추가 (4번에서 `-Xmx256m`을 넘기려고). 비우면 기준 측정과 같은 JVM 자동값. 앱 코드 변경 없음

## 3. 데이터
- 기준 측정과 같은 측정 DB 볼륨 `safetyparis-perf_perf-mysql-data` (마커 99,110건, `SELECT COUNT(*)`로 확인. 2026-12-20에 가입시킨 확인용 회원 1명 포함)
- 3번의 쿼리 지점: 파리 철도역 254곳 각각의 1km 결과 건수를 DB에서 세어([`raw/station-counts.tsv`](2026-12-21-load-baseline-followup/raw/station-counts.tsv)) 건수 순서로 1·64·127·191·254번째 역을 고름

## 4. 환경
- 호스트, Docker, 컨테이너 제한, MySQL 8.0.46, 이미지, 프로필: 기준 측정과 같음 ([4번](2026-12-20-load-baseline.md#4-환경))
- **colima VM**
  - 1~3번 확인: VM 2 CPU·4GB, 측정 대상(app·mysql·redis)만 실행, 모니터링 없음. cpuset `0,1`이 VM 전체 코어라, 기준 측정보다 VM 자체 작업이 같은 코어에 더 섞임
  - 4번: 기준 측정과 같게 VM을 6 CPU·8GB로 올리고 모니터링 포함. 끝난 뒤 2 CPU·4GB로 되돌림 (사용자 확인 후)
- 프로필: 1번은 `prod`만, 2·3번은 `prod`(앱 실행 상태와 무관하게 DB에서 직접 실행한 3번 포함), 4번은 `prod,perf`

## 5. 방법

**1) actuator** — 앱을 `PERF_PROFILES=prod`로 띄우고 비로그인, USER 토큰으로 6개 경로를 curl로 요청. 지표 포트 8081은 같은 compose 네트워크의 redis 컨테이너에서 TCP 연결을 시도. 명령과 출력 전체는 [`raw/actuator-prod.txt`](2026-12-21-load-baseline-followup/raw/actuator-prod.txt)

**2) 앱 멈춤의 조건**
- 기준 측정의 앱 로그(`2026-12-20-load-baseline/raw/app-*.log.gz`)에서 톰캣 `Acceptor`·`Poller` 스레드가 OOM으로 죽은 줄을 회차별로 찾고, k6 결과에서 그 뒤 200 응답 수를 셈. 로그 형식은 두 가지: `Exception in thread "…"`, `Exception: java.lang.OutOfMemoryError thrown from the UncaughtExceptionHandler in thread "…"`
- 다시 재현: 앱 재시작 후 [`raw/probe.py`](2026-12-21-load-baseline-followup/raw/probe.py)를 5분 30초 동안 실행해 5초마다 ① 시작 때 연 keep-alive 연결 하나로 ② 새 연결로 가벼운 요청(`GET /api/help-locations`, 타임아웃 5초)을 보냄. 그사이 `k6 run -e SCENARIO=A -e STAGES=2 perf/load/radius.js`(워밍업 1 VU 30초 + 2 VU 60초). k6가 끝나고 60초 뒤 `kill -3 1`로 스레드 덤프. 앱 로그는 `docker logs -t`(Docker 시각 포함)로 저장

**3) 실행 계획** — 앱이 보내는 것과 같은 `SELECT *` 쿼리(사각형 + `ST_Distance_Sphere`, 반경 1km, 사각형 계산은 `MarkerService`와 같은 반지름)를 지점마다 `EXPLAIN` 1회, `EXPLAIN ANALYZE` 2회. 위도 띠 안 행 수, 사각형 안 행 수도 셈. SQL 전체: [`raw/explain-analyze.sql`](2026-12-21-load-baseline-followup/raw/explain-analyze.sql)

**4) 힙 256MB**
```bash
PERF_JAVA_OPTS=-Xmx256m docker compose -f perf/load/docker-compose.yml up -d
perf/load/run.sh A A-heap256-1 1,2,3,5,7 <원시 결과 폴더>    # 1회
```
- 적용 확인: 컨테이너 안 `java -XX:+PrintFlagsFinal` → `MaxHeapSize = 268435456 {command line}`, `UseSerialGC = true`(기준 측정과 같은 GC). Prometheus `jvm_memory_max_bytes{area="heap"}` 합계 247.5MB
- 앱 컨테이너 메모리 제한은 기준 측정과 같은 512m로 둠

## 6. 결과

### 1) prod에서 `/actuator` 차단 — 막혀 있음

| 경로 | 비로그인 | 로그인(USER) |
|---|---|---|
| `/actuator` | 401 | 404 |
| `/actuator/prometheus` | 401 | 404 |
| `/actuator/health` | 401 | 404 |
| `/actuator/env` | 401 | 404 |
| `/actuator/heapdump` | 401 | 404 |
| `/actuator/metrics` | 401 | 404 |

- 지표 포트 8081: `bash: connect: Connection refused` (prod에서는 지표 포트를 열지 않음)
- 호스트에 공개된 포트는 `8080/tcp -> 127.0.0.1:18080` 하나
- ADMIN 토큰으로는 curl을 하지 않음. ADMIN이 404인 것은 `SecurityConfigTest.actuator_notExposedOutsidePerf`로 확인 (기준 측정 때 55개 테스트 통과)

### 2) 앱 멈춤의 조건 — Poller가 죽으면 재시작 전까지 회복 안 됨, Acceptor만 죽은 경우는 회차마다 달랐음

**기준 측정 회차별** (스레드가 죽은 시각은 앞뒤 앱 로그 시각으로 짐작한 값이라 몇 초 차이가 날 수 있음)

| 회차 | 8080에서 죽은 스레드 (시각) | 그 뒤 200 응답 | 비고 |
|---|---|---|---|
| A-coarse-1 | Acceptor (14:48:09), Poller (14:48:32) | 0 | |
| A-coarse-2 | Acceptor (14:54:15), Poller (14:57:18) | 0 | |
| A-coarse-3 | Acceptor (15:00:28) | 0 | Poller는 살아 있었지만 회복 없음 |
| A-fine-1 | Acceptor (15:28:23) | 1 (15:28:24) | Poller는 살아 있었지만 1건 뒤 회복 없음 |
| A-fine-2 | Poller (시각 확인 못 함, 15:32:29~15:34:22 사이) | 0 | 표준 에러로 찍혀 앞뒤 시각이 회차 밖으로 잡힘 |
| A-fine-3 | Acceptor (15:40:54) | **100** (2 VU 2건, 3 VU 46건, 5 VU 52건, 마지막 15:43:04) | Poller가 살아 있음. 7 VU에서 다시 전부 타임아웃 |
| B 6회 | 8080 스레드 사망 없음 | — | B-coarse-1만 지표 포트 8081의 Acceptor·Poller가 15:12:23에 죽음 |

**다시 재현** (2026-12-21, [`raw/probe.log`](2026-12-21-load-baseline-followup/raw/probe.log), [`raw/live-app.log.gz`](2026-12-21-load-baseline-followup/raw/live-app.log.gz))

| 시각 | 일어난 일 |
|---|---|
| 14:59:44 ~ 15:00:20 | keep-alive·새 연결 모두 200 (10~439ms, 2 VU 들어간 뒤 점점 느려짐) |
| 15:00:25 | 두 연결 모두 5초 타임아웃 시작 |
| 15:00:45 | `Exception in thread "http-nio-8080-Acceptor" java.lang.OutOfMemoryError`, 0.01초 뒤 `"http-nio-8080-Poller"` (Docker 시각) |
| 15:01:46 | k6 끝 (부하 없음) |
| 15:02:46 | 스레드 덤프: 8080 관련 스레드는 `http-nio-8080-exec-*` 10개뿐, **Acceptor·Poller 없음**. 힙 old 영역 94% 사용 |
| 15:05:11 | 프로브 끝. 15:00:25부터 **keep-alive 20회, 새 연결 20회 모두 타임아웃** (부하가 끝나고 3분 25초가 지나도 응답 없음) |

- 컨테이너는 계속 `running`, `OOMKilled=false`. Docker가 보기에는 정상
- 15:00:25~15:00:45 사이(스레드가 죽기 전 20초)에도 응답이 없었음. 이때는 GC로 앱이 거의 멈춘 것으로 **추정** (이번 재현은 모니터링 없이 실행해 GC 지표 없음)
- **A-fine-3이 일부 회복한 이유 (추정)**: Acceptor는 새 연결을 받는 스레드이고 Poller는 이미 연결된 소켓의 읽기·쓰기를 처리하는 스레드(톰캣 NIO 구조). A-fine-3은 Acceptor만 죽고 Poller는 살아 있어, k6가 이미 열어 둔 keep-alive 연결로는 요청이 처리됨. 요청이 60초 타임아웃되면 k6가 그 연결을 끊고 새로 연결하는데, 새 연결은 받을 수 없어 VU가 하나씩 멈춘 것으로 봄. 같은 조건(Acceptor만 사망)인 A-coarse-3·A-fine-1은 거의 회복하지 못해, 회복 여부는 그때 살아 있던 연결 수에 달린 것으로 추정
- Acceptor만 죽은 상태에서 새 연결이 실제로 거부되는지는 **확인 못 함** (이번 재현에서는 둘 다 죽음)

### 3) B 쿼리의 실행 계획 — 5곳 모두 전체 스캔

| 지점 (254곳 중 순위) | 1km 결과 | 위도 띠 안 행 | 사각형 안 행 | `EXPLAIN` | 쿼리 전체 (`EXPLAIN ANALYZE` 2회) |
|---|---|---|---|---|---|
| Porte de Saint-Cloud (1, 최소) | 714 | 19,372 | 806 | `type=ALL`, key NULL | 141ms / 121ms |
| Varenne (64) | 2,105 | 25,901 | 2,806 | `type=ALL`, key NULL | 122ms / 122ms |
| Rue des Boulets (127, 중앙값) | 3,412 | 25,040 | 4,440 | `type=ALL`, key NULL | 120ms / 120ms |
| Goncourt (191) | 5,995 | 29,882 | 7,761 | `type=ALL`, key NULL | 127ms / 126ms |
| Étienne Marcel (254, 최대) | 9,311 | 28,329 | 11,249 | `type=ALL`, key NULL | 133ms / 135ms |

- 5곳 모두 `possible_keys=idx_markers_lat_lng`이지만 옵티마이저가 고르지 않고 `Table scan on markers ... rows=99110`. 테이블 스캔 자체가 약 62~83ms, 나머지는 거리 계산과 결과 전달
- 위도 띠 안 행이 19,372~29,882행(전체의 20~30%)이라 인덱스로 읽는 것보다 전체 스캔이 싸다고 판단한 것으로 보임 (2026-12-02와 같은 경향)
- 쿼리 하나가 DB에서 약 120~140ms → MySQL이 2코어를 다 써도 초당 약 15~17건이 한계(**추정**: 2 ÷ 0.12~0.135초). 기준 측정의 B 처리량(2 VU 이상에서 초당 약 13건, 앱도 같은 코어를 씀)과 맞음
- 원본 출력: [`raw/explain-analyze.txt`](2026-12-21-load-baseline-followup/raw/explain-analyze.txt)

### 4) 힙 256MB — 첫 요청 직후 컨테이너가 커널에 의해 종료됨

| 시각 | 일어난 일 |
|---|---|
| 15:14:25 | 앱 시작 완료 |
| 15:14:30 | k6 시작 (워밍업 1 VU) |
| 15:14:32 | 첫 요청 200 (A 응답 5,054,912 B) |
| 15:14:33 | 다음 요청들 `EOF` 36건, `connection reset by peer` 26건 → 커널 기록: `Memory cgroup out of memory: Killed process 2570 (java) total-vm:5011240kB, anon-rss:521036kB` |
| 15:14:33 ~ 15:20:02 | 컨테이너 `exited`, `OOMKilled=true`, 종료 코드 137. 이후 요청 7,149,758건 모두 `connection refused` (k6가 즉시 거부된 요청을 쉬지 않고 반복) |

- 단계별 값(p95 등)은 앱이 없는 상태의 값이라 의미 없음. 원시 집계: [`raw/heap256.jsonl`](2026-12-21-load-baseline-followup/raw/heap256.jsonl), 커널 기록: [`raw/dmesg-oom.txt`](2026-12-21-load-baseline-followup/raw/dmesg-oom.txt)
- 직전 `docker stats`(15:14:30): 앱 458.4MiB / 512MiB
- 기준 측정(힙 128MB)과 다른 실패: 128MB는 JVM 안에서 `OutOfMemoryError`가 나고 프로세스는 남음. 256MB는 힙이 다 차기 전에 **JVM 전체 메모리(힙 + 메타스페이스 약 99MB + 스레드·코드 캐시 등)가 컨테이너 제한 512MB를 넘어** 커널이 프로세스를 죽임
- k6 출력이 1.4GB(거부된 요청마다 경고 1줄)라 앞 20줄과 끝 3줄만 남김. k6 CSV(112MB)도 저장소에 넣지 않음

## 7. 걸린 시간
- 1) actuator: 2026-12-21 14:58:24
- 3) 실행 계획: 14:58:25 ~ 14:59:07 (역 254곳 건수 세기 포함)
- 2) 재현: 14:59:44 ~ 15:05:26
- colima 6 CPU로 다시 시작: 15:13:24 ~ 15:13:42
- 4) 힙 256MB: 15:14:30 ~ 15:20:02
- colima 2 CPU로 되돌림: 15:27:52
- 로그 분석(2번 기준 측정 회차별)은 측정 없이 저장된 로그로 함

## 8. 확인 못 한 것
- Acceptor만 죽은 상태에서 새 연결이 거부되는지: 확인 못 함 (위 2번 추정)
- 2번 재현 중 GC 지표: 모니터링 없이 실행해 확인 못 함
- 힙 256MB에서 컨테이너 제한을 늘렸을 때의 A 동작: 하지 않음 (지시: 제한을 몰래 올리지 않음)
- 운영 EC2에서 힙 256MB로 A를 받았을 때: 확인 못 함. 아래 9번은 추정
- 2번 재현은 1회뿐. 어떤 스레드가 먼저 죽는지는 회차마다 달랐음

## 9. 결론

**기준 측정의 주장 중 달라지는 것**
- "재시작 전까지 회복 안 됨"은 **Poller가 죽은 경우**에 맞는 말. 재현에서 Acceptor·Poller가 함께 죽었고, 부하가 끝나고 3분 넘게 기존 연결·새 연결 모두 응답이 없었으며 스레드 덤프에도 두 스레드가 없었음. Acceptor만 죽은 3회 중 1회(A-fine-3)는 이미 열린 연결로 일부 처리됨. Poller까지 죽은 4회(기준 측정 3회 + 재현 1회)는 모두 회복 없음, Acceptor만 죽은 3회 중 1회는 일부 처리. 앞으로는 "OOM이 톰캣의 연결 처리 스레드를 죽여, 프로세스는 살아 있는데 요청을 처리하지 못하는 상태가 됐다(Poller가 죽은 4회 모두 재시작 전까지 회복 안 됨)"처럼 조건을 붙여 말함
- B의 "전체 스캔" 판단은 추정이 아니라 **이번 측정 DB(MySQL 8.0.46)에서 확인됨**. 쿼리당 DB 시간 약 120~140ms와 2코어 한계로 처리량 초당 약 13건이 설명됨
- 기준 측정 4번의 "운영은 힙 약 256MB로 OOM이 더 늦을 수 있음(추정)"은 **근거가 약해짐**. 힙 256MB는 512MB 컨테이너 안에서 첫 요청 직후 프로세스가 죽었음. 운영 EC2(메모리 1GB)에서도 JVM이 약 520MB, MySQL이 약 430MB를 쓰면 합계가 1GB에 가까워, 커널이 프로세스를 죽일 수 있음(**추정**, 운영의 OS 사용량·swap은 확인 못 함). "힙이 크면 더 버틴다"가 아니라 **1GB 서버에서는 A 응답 하나(51,870건)를 메모리에 올리는 것 자체가 문제**라고 봄

**포트폴리오·면접에서 쓸 표현**
- A: "1GB·2코어 제한 환경(힙 128MB)에서 동시 요청 2개로 OOM이 나고, 톰캣 연결 처리 스레드가 죽어 앱이 멈췄다. 힙을 256MB로 늘리면 첫 요청 직후 컨테이너가 커널 OOM으로 종료됐다"처럼 **조건(힙 크기, 컨테이너 512MB)을 붙여** 말함
- B: "실행 계획을 확인하니 인덱스 대신 전체 스캔(쿼리당 약 120ms)이라 2코어에서 초당 약 13건이 한계였다"

**다음 단계 제안은 그대로**: 반경 조회 결과 개수 상한. 힙을 늘리는 것으로는 해결되지 않는다는 근거가 하나 더 생김
