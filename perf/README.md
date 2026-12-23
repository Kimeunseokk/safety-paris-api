# 성능 측정용 데이터

반경 조회·구역 집계 성능을 **실제 공개 통계에 맞춘 분포**로 측정하기 위한 데이터와 생성 스크립트입니다.
이전 측정(마커 10만 건을 일드프랑스에 고르게)은 분포에 근거가 없어서, 파리 구별 실제 범죄 건수와 역별 이용객 수를 바탕으로 다시 만들었습니다.

| 파일 | 내용 |
|---|---|
| `data/ssmsi_paris_vols_sans_violence_2016_2025.csv` | 파리 20개 구 × 2016~2025년 "신체 접촉 없는 절도" 건수 (실제 통계) |
| `data/idfm_paris_station_validations_2024.csv` | 파리 철도역(지하철·RER·기차) 254곳의 좌표·소속 구·2024년 검표 수 (실제 통계) |
| `data/idfm_paris_arrondissement_bbox.csv` | 구별 정류 구역 좌표 범위 (20% 균등 분포용 구 범위 근사) |
| `data/README.md` | 출처 표기와 라이선스 (검표 데이터는 ODbL) |
| `generate_seed.py` | 위 CSV로 측정용 SQL 생성 (고정 시드, 같은 결과 재현) |

## 실제 통계와 가정

| 항목 | 값 | 구분 |
|---|---|---|
| 구별 건수 | SSMSI 2024년 "Vols sans violence contre des personnes" 그대로, 파리 합계 **99,110건** | 실제 통계 |
| 역 가중치 | 2024년 역별 검표 수 | 실제 통계 |
| 역의 위치와 소속 구 | IDFM 정류 구역 기준 데이터 | 실제 데이터 |
| 기간 | 2024년 1년치 (서비스 기준: 지도에는 최근 1년 제보만 표시) | 결정 |
| `created_at` | 2024년 안에 균등 분포 | **가정** (원본이 연 단위라 월·일 분포가 없음) |
| 구 안의 위치 80% | 그 구 철도역 중 하나를 검표 수 비율로 고르고, 역 주변에 정규분포 (표준편차 **300m**) | **가정** |
| 구 안의 위치 20% | 그 구 정류 구역들의 좌표 범위(사각형)에 균등 분포 | **가정** (역이 적은 곳도 비지 않게) |

## 원본에서 거른 조건

**`ssmsi_paris_vols_sans_violence_2016_2025.csv`**
- 원본: `donnee-data.gouv-2025-geographie2026-produit-le2026-06-25.csv.gz` (코뮌별 CSV, 2026-12-01 내려받음, SHA-256 `bb17d7c142c96da85297071c8505c1fde32779909cd1f7463c0421a43ec2ee74`)
- `CODGEO_2026`가 `75101`~`75120`(파리 20개 구)이고 `indicateur`가 `Vols sans violence contre des personnes`인 행 200개 (20개 구 × 10년)
- 컬럼은 `CODGEO_2026`, `annee`, `nombre`, `unite_de_compte`, `insee_pop`, `insee_pop_millesime`만 남김
- 20개 구 합계가 모든 연도에서 파리 전체(`75056`) 값과 같음을 확인

**`idfm_paris_station_validations_2024.csv`**
- 검표 원본: `histo-validations-reseau-ferre`의 `data-rf-2024.zip` (`2024_S1_NB_FER.txt`, `2024_T3_NB_FER.txt`, `2024_T4_NB_FER.txt`, 366일 전체)
  - `NB_VALD`를 `ID_ZDC`(환승 구역)별로 합산. 파일마다 날짜 형식, 숫자의 공백 구분, 인코딩(UTF-8/Latin-1)이 달라 정리 후 합산
- 역 원본: `zones-d-arrets`에서 `zdapostalregion`이 `751`로 시작(파리)하고 `zdatype`이 `metroStation` 또는 `railStation`인 정류 구역 280개 → 환승 구역 262곳
  - 좌표: Lambert-93(`zdaxepsg2154`, `zdayepsg2154`)을 WGS84로 변환해 환승 구역별 평균
  - 소속 구: 환승 구역에 속한 철도 정류 구역 중 가장 많은 `zdapostalregion`
- 검표 데이터가 **예전 환승 구역 ID**를 쓰는 파리 역 12곳은 역 이름으로 대조해 현재 ID로 바꿈:
  Montparnasse(74040→71139), Bastille(71743→463564), Magenta(74000→478733), Porte de Clignancourt(72059→478883), Auber(73792→478926), Bir-Hakeim(71219→473829), La Muette(71245→474150), Le Peletier(73616→478885), Porte Dauphine(73795→474152), Étienne Marcel(71282→479068), Pont de l'Alma(71271→492980), Château-Landon(73615→474149)
- 2024년 검표 수가 없는 8곳은 제외: Cluny - La Sorbonne, La Motte-Picquet - Grenelle, La Chapelle, Mirabeau, Funiculaire de Montmartre(아래역), Havre-Caumartin, Buzenval(479928), Châtelet - Les Halles(474151)
  - 마지막 세 곳은 같은 단지의 다른 환승 구역(Haussmann Saint-Lazare 73688, Buzenval 71697, Les Halles 73794)에 검표가 잡혀 있음. 나머지 다섯 곳의 검표가 다른 역에 합산됐는지는 확인 못 함
- 결과: 254곳, 2024년 검표 합계 1,108,828,934건. 20개 구 모두 역이 있음 (최소 2구 4곳)

**`idfm_paris_arrondissement_bbox.csv`**
- `zones-d-arrets`의 파리 정류 구역 1,437개(버스·트램 포함)를 구(`zdapostalregion`)별로 묶어 위도·경도의 최소·최대
- 실제 구 경계가 아니라 사각형 근사라서 이웃 구와 겹치고, 숲·강도 포함됨

## 해석할 때 주의할 점

- **단위는 사건 수가 아니라 "진술을 받은 피해자 수"**(`unite_de_compte` = `Victime entendue`)입니다. 사건 1건에 피해자가 여럿이면 여러 건으로 셉니다. 경찰·헌병대에 신고된 것만 잡히므로, 신고하지 않는 여행자 피해는 빠집니다.
- **2025년 구별 값은 쓰지 않았습니다.** 20개 구 모두 2024년 대비 0.9574~0.9583배로, 파리 전체 감소율(94,924 / 99,110 = 0.958)과 같습니다. 2023→2024는 구마다 0.72~1.00배로 제각각이어서, 2025년 구별 값은 구별 집계가 아니라 파리 전체 값을 2024년 비율로 나눈 것으로 판단했습니다. 공식 문서에는 설명이 없어 이유는 확인 못 함.
- **검표 수는 출퇴근 편향이 있습니다.** 검표가 가장 많은 역은 Saint-Lazare(8,106만), Châtelet(4,502만), Gare de Lyon(3,904만) 같은 통근 거점입니다. 에펠탑처럼 걸어서 찾는 관광지는 근처 역 검표가 적어, 이 데이터에서는 실제보다 덜 밀집하게 나올 수 있습니다(추정).
- **숲 확인**: 20% 균등 분포가 구 범위 사각형을 쓰기 때문에 숲에도 마커가 들어갑니다. OpenStreetMap 경계 기준으로 불로뉴 숲(16구) 안 420건, 뱅센 숲(12구) 안 562건이며, 각 구 생성분의 약 8%입니다. 대부분 균등 분포분에서 나왔습니다(16구 균등분의 31.7%, 12구 균등분의 34.7%. 역 주변분은 2.4%, 1.0%). 숲 안 마커는 전체의 약 1%입니다.
- 역 주변 정규분포는 구 경계를 넘을 수 있습니다. 마커의 `location_description`에는 생성 기준 구가 남지만, 실제 좌표는 이웃 구일 수 있습니다.

## 측정 결과

측정마다 `perf/results/`에 결과 파일을 남깁니다 (규칙: 저장소 루트 `CLAUDE.md`).

| 날짜 | 측정 | 결과 파일 |
|---|---|---|
| 2026-12-21 | 반경 조회 결과 개수 상한(500건) 적용 후 재측정: A OOM 사라짐(① 느려짐, 7 VU), B 처리량 약 15% 증가, 새 병목 MySQL 전체 스캔 | [2026-12-21-load-result-cap.md](results/2026-12-21-load-result-cap.md) |
| 2026-12-22 | 반경 조회 공간 인덱스 적용 후 재측정: 결과 같음(역 254곳), B 처리량 약 5배(초당 15→72건), A 그대로, V6 직후 MySQL OOM 1회(재현 안 됨) | [2026-12-22-load-spatial-index.md](results/2026-12-22-load-spatial-index.md) |
| 2026-12-21 | 위 부하 측정 후속: prod `/actuator` 차단, 앱 멈춤 조건 재현, B 쿼리 실행 계획, 힙 256MB | [2026-12-21-load-baseline-followup.md](results/2026-12-21-load-baseline-followup.md) |
| 2026-12-20 | 이 데이터로 2코어·1GB 제한 부하 측정 (밀집 3km / 무작위 역 1km, 동시 사용자 1~200) | [2026-12-20-load-baseline.md](results/2026-12-20-load-baseline.md) |
| 2026-12-02 | 이 데이터로 반경 500m·1km·3km 조회 | [2026-12-02-radius-stat-based.md](results/2026-12-02-radius-stat-based.md) |
| 2026-11-30 | 균등 분포 10만 건, 전체 목록(캐시 없음·Redis 캐시) vs 반경 3km | [2026-11-30-full-list-vs-radius.md](results/2026-11-30-full-list-vs-radius.md) |
| 2026-11-29 | 균등 분포 10만 건, 반경 조회 인덱스 효과 | [2026-11-29-radius-index-uniform.md](results/2026-11-29-radius-index-uniform.md) |
| 2026-11-06 | 마커 1,000개, 목록 Redis 캐싱 | [2026-11-06-marker-list-redis-cache.md](results/2026-11-06-marker-list-redis-cache.md) |
| 2026-10-22 | 관리자 대기 목록 N+1 쿼리 수 | [2026-10-22-admin-pending-n-plus-1.md](results/2026-10-22-admin-pending-n-plus-1.md) |

## CSV를 저장소에 남긴 이유

원본이 사라지거나 바뀌면 같은 데이터를 다시 만들 수 없기 때문입니다. 실제로 0단계 조사에서 쓰려던 RATP의 "Trafic annuel entrant par station"(역별 연간 진입 이용객)은 data.gouv.fr와 IDFM 포털에 2015년판까지만 남아 있었고, 2014·2015년판은 내려받으면 데이터가 0행, 2013년판 원본 링크(data.ratp.fr)는 HTML 페이지만 돌려줬습니다. 그래서 거른 결과 CSV를 출처·조건과 함께 저장소에 두고, 다운로드 스크립트는 두지 않았습니다.

## 재현

```bash
CREATE DATABASE safetyparis_perf_stat;          # MySQL에서 측정용 스키마 생성
./gradlew bootRun --args='--server.port=8081 --spring.datasource.url=jdbc:mysql://localhost:3306/safetyparis_perf_stat?serverTimezone=Asia/Seoul&characterEncoding=UTF-8'   # Flyway로 테이블 생성
python3 perf/generate_seed.py > /tmp/seed.sql   # 같은 시드면 같은 SQL (SHA-256 14fe03d6…)
mysql -uroot -p safetyparis_perf_stat < /tmp/seed.sql
```
