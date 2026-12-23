#!/usr/bin/env bash
# 한 회차 실행: 앱 재시작 → 준비 확인 → docker stats 기록 시작 → k6 → 기록 종료
#   perf/load/run.sh <A|B> <회차 이름> <단계 예: 10,25,50,100,200> <원시 결과 폴더>
set -euo pipefail
SCENARIO=$1; NAME=$2; STAGES=$3; OUT=$4
HERE=$(cd "$(dirname "$0")" && pwd)
COMPOSE="docker compose -f $HERE/docker-compose.yml"
mkdir -p "$OUT"

$COMPOSE restart app >/dev/null
for i in $(seq 120); do curl -sf http://localhost:18080/api/help-locations >/dev/null && break; sleep 1; done
sleep 5  # 시작 직후 지표가 한 번 이상 스크랩되도록

# 컨테이너별 CPU·메모리 2초 간격 (docker stats 한 번에 약 2초 걸림)
( while true; do docker stats --no-stream --format '{{.Name}},{{.CPUPerc}},{{.MemUsage}}' \
    | sed "s/^/$(date +%s),/"; done ) > "$OUT/$NAME.stats.csv" &
STATS_PID=$!
trap 'kill $STATS_PID 2>/dev/null || true' EXIT

# 회차 시작·끝의 전원(AC/배터리), 배터리 잔량, 저전력 모드
power() { echo "$1 $(date '+%H:%M:%S') $(pmset -g batt | sed -n 's/.*from .\(.*\)./\1/p') $(pmset -g batt | grep -o '[0-9]*%') lowpowermode=$(pmset -g | awk '/lowpowermode/ {print $2}')" >> "$OUT/$NAME.power.txt"; }
power start
date '+%Y-%m-%d %H:%M:%S' > "$OUT/$NAME.start"
k6 run -q -e SCENARIO="$SCENARIO" -e STAGES="$STAGES" -e ABORT_ON_BREAK="${ABORT_ON_BREAK:-0}" --out csv="$OUT/$NAME.csv.gz" "$HERE/radius.js" > "$OUT/$NAME.k6.txt" 2>&1 || echo "k6 exit $?" >> "$OUT/$NAME.k6.txt"
date '+%Y-%m-%d %H:%M:%S' > "$OUT/$NAME.end"
power end
# 회차 직후 가벼운 요청 1건 (타임아웃 5초): 앱이 멈췄는지(1단계 A처럼) 느려졌을 뿐인지 구분
echo "post-check $(date '+%H:%M:%S') GET /api/help-locations -> $(curl -s -o /dev/null -m 5 -w '%{http_code} %{time_total}s' http://localhost:18080/api/help-locations || true)" >> "$OUT/$NAME.k6.txt"
docker inspect safetyparis-perf-app-1 --format 'app state={{.State.Status}} oom={{.State.OOMKilled}} restarts={{.RestartCount}}' >> "$OUT/$NAME.k6.txt"
docker inspect safetyparis-perf-mysql-1 --format 'mysql state={{.State.Status}} oom={{.State.OOMKilled}}' >> "$OUT/$NAME.k6.txt"
