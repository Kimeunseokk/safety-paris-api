#!/usr/bin/env bash
# 컨테이너 메모리 상태 한 줄 (colima VM의 cgroup 파일을 읽음 - 컨테이너 안에서 프로세스를 띄우지 않아 측정 대상 메모리를 쓰지 않음)
#   perf/load/memsnap.sh <컨테이너 이름> <라벨>
# 출력: 시각 라벨 anon(MiB) file(MiB) 한계도달(memory.events max) oom_kill 메이저페이지폴트 파일재적재(workingset_refault_file)
set -euo pipefail
CID=$(docker inspect "$1" --format '{{.Id}}')
colima ssh -- sh -c "cat /sys/fs/cgroup/docker/$CID/memory.stat /sys/fs/cgroup/docker/$CID/memory.events" | awk -v t="$(date '+%F %T')" -v l="$2" '
  $1=="anon"{a=$2} $1=="file"{f=$2} $1=="max"{m=$2} $1=="oom_kill"{o=$2} $1=="pgmajfault"{p=$2} $1=="workingset_refault_file"{r=$2}
  END {printf "%s %s anon=%.1f file=%.1f max=%s oom_kill=%s pgmajfault=%s refault_file=%s\n", t, l, a/1048576, f/1048576, m, o, p, r}'
