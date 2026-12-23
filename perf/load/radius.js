// 반경 조회 부하 측정 (k6, 호스트에서 실행)
//   k6 run -e SCENARIO=A -e STAGES=10,25,50,100,200 --out csv=out.csv.gz perf/load/radius.js
// SCENARIO  A: 가장 밀집한 지점(에티엔 마르셀) 반경 3km / B: 파리 철도역 254곳 중 무작위 좌표, 반경 1km
// STAGES    동시 사용자(VU) 단계, 단계마다 1분 유지. 시작 전 워밍업 30초(1 VU)
// 요청마다 시작 시각 기준 단계를 stage 태그로 남겨, 결과 CSV에서 단계별로 집계한다 (perf/load/summarize.py)
import http from 'k6/http';
import exec from 'k6/execution';

const BASE = __ENV.BASE_URL || 'http://localhost:18080';
const SCENARIO = __ENV.SCENARIO || 'A';
const STAGES = (__ENV.STAGES || '10,25,50,100,200').split(',').map(Number);
const WARMUP_S = 30;
const STAGE_S = Number(__ENV.STAGE_S || 60); // 장시간 확인용으로만 바꿈 (기본 60초)

// 역 좌표: perf/data의 실제 데이터 (code_insee,zdc_id,station,latitude,longitude,validations_2024)
const STATIONS = open('../data/idfm_paris_station_validations_2024.csv')
  .trim().split('\n').slice(1)
  .map((line) => line.split(','))
  .map((c) => [c[c.length - 3], c[c.length - 2]]); // 역 이름에 쉼표가 없어도 뒤에서부터 읽어 안전하게

const steps = [{ duration: '0s', target: 1 }, { duration: `${WARMUP_S}s`, target: 1 }];
for (const vu of STAGES) {
  steps.push({ duration: '0s', target: vu }, { duration: `${STAGE_S}s`, target: vu });
}

// ABORT_ON_BREAK=1: 단계가 깨지면(에러율 1% 초과 또는 p95 1초 초과) 다음 단계로 가지 않고 멈춤 (2026-12-21 추가, 1단계는 끝까지 돌림)
// 판정은 그 단계가 끝나는 시각부터 (delayAbortEval은 테스트 시작 기준). 단계 중간 몇 초만 보고 멈추지 않도록
const thresholds = {};
if (__ENV.ABORT_ON_BREAK === '1') {
  STAGES.forEach((vu, i) => {
    const delayAbortEval = `${WARMUP_S + STAGE_S * (i + 1)}s`;
    thresholds[`http_req_failed{stage:${vu}}`] = [{ threshold: 'rate<=0.01', abortOnFail: true, delayAbortEval }];
    thresholds[`http_req_duration{stage:${vu}}`] = [{ threshold: 'p(95)<=1000', abortOnFail: true, delayAbortEval }];
  });
}

export const options = {
  discardResponseBodies: true, // 응답 본문은 받되 k6 메모리에 들고 있지 않음 (크기는 data_received로 잼)
  scenarios: {
    load: { executor: 'ramping-vus', startVUs: 1, stages: steps, gracefulRampDown: '0s', gracefulStop: '120s' },
  },
  thresholds,
};

function stageOf(elapsedS) {
  if (elapsedS < WARMUP_S) return 'warmup';
  const i = Math.floor((elapsedS - WARMUP_S) / STAGE_S);
  return i < STAGES.length ? String(STAGES[i]) : 'tail';
}

export default function () {
  const stage = stageOf((Date.now() - exec.scenario.startTime) / 1000);
  let url;
  if (SCENARIO === 'A') {
    url = `${BASE}/api/markers?lat=48.863703&lng=2.348976&radius=3000`;
  } else {
    const [lat, lng] = STATIONS[Math.floor(Math.random() * STATIONS.length)];
    url = `${BASE}/api/markers?lat=${lat}&lng=${lng}&radius=1000`;
  }
  http.get(url, { tags: { stage, name: `scenario-${SCENARIO}` } });
}
