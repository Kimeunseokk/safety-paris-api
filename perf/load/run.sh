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

date '+%Y-%m-%d %H:%M:%S' > "$OUT/$NAME.start"
k6 run -q -e SCENARIO="$SCENARIO" -e STAGES="$STAGES" --out csv="$OUT/$NAME.csv.gz" "$HERE/radius.js" > "$OUT/$NAME.k6.txt" 2>&1 || echo "k6 exit $?" >> "$OUT/$NAME.k6.txt"
date '+%Y-%m-%d %H:%M:%S' > "$OUT/$NAME.end"
docker inspect safetyparis-perf-app-1 --format 'app state={{.State.Status}} oom={{.State.OOMKilled}} restarts={{.RestartCount}}' >> "$OUT/$NAME.k6.txt"
docker inspect safetyparis-perf-mysql-1 --format 'mysql state={{.State.Status}} oom={{.State.OOMKilled}}' >> "$OUT/$NAME.k6.txt"
