"""회차별 k6 CSV + Prometheus + docker stats를 단계별로 집계해 JSON 한 줄씩 출력.
    python3 perf/load/summarize.py <원시 결과 폴더> <회차 이름>...
"""
import csv, datetime, gzip, json, math, sys, urllib.parse, urllib.request
from collections import defaultdict

PROM = 'http://localhost:9090/api/v1/query'


def pct(xs, p):
    if not xs:
        return None
    xs = sorted(xs)
    k = max(0, math.ceil(p / 100 * len(xs)) - 1)
    return round(xs[k], 1)


def prom(expr, t):
    url = PROM + '?' + urllib.parse.urlencode({'query': expr, 'time': t})
    r = json.load(urllib.request.urlopen(url))['data']['result']
    return round(float(r[0]['value'][1]), 4) if r else None


def summarize(folder, name):
    dur, reqs, fail, size, ts = defaultdict(list), defaultdict(int), defaultdict(lambda: defaultdict(int)), defaultdict(float), defaultdict(list)
    received = []  # data_received에는 요청 태그(stage)가 붙지 않아 시각으로 단계에 배정
    with gzip.open(f'{folder}/{name}.csv.gz', 'rt') as f:
        for row in csv.DictReader(f):
            if row['metric_name'] == 'data_received':
                received.append((int(row['timestamp']), float(row['metric_value'])))
                continue
            tags = dict(kv.split('=', 1) for kv in row['extra_tags'].split('&') if '=' in kv)
            st = tags.get('stage')
            if not st:
                continue
            m = row['metric_name']
            if m == 'http_req_duration':
                dur[st].append(float(row['metric_value']))
            elif m == 'http_reqs':
                reqs[st] += 1
                ts[st].append(int(row['timestamp']))
                if row['expected_response'] != 'true':
                    kind = f"status {row['status']}" + (f" / {row['error']} ({row['error_code']})" if row['error'] else '')
                    fail[st][kind] += 1
    stats = defaultdict(list)  # name -> [(t, cpu%, mem MiB)]
    with open(f'{folder}/{name}.stats.csv') as f:
        for line in f:
            t, cname, cpu, mem = line.strip().split(',', 3)
            used = mem.split('/')[0].strip()
            mib = float(used[:-3]) * (1024 if used.endswith('GiB') else 1 / 1024 if used.endswith('KiB') else 1)
            stats[cname.replace('safetyparis-perf-', '').replace('-1', '')].append((int(t), float(cpu.rstrip('%')), mib))
    # 단계 구간은 k6 일정으로 정함: 시작 + 워밍업 30초 + 단계마다 60초
    # (CSV의 시각은 요청이 끝난 시각이라, 응답이 느리면 다음 단계 안으로 넘어가 구간이 늘어남)
    start = int(datetime.datetime.strptime(open(f'{folder}/{name}.start').read().strip(), '%Y-%m-%d %H:%M:%S').timestamp())
    end = int(datetime.datetime.strptime(open(f'{folder}/{name}.end').read().strip(), '%Y-%m-%d %H:%M:%S').timestamp())
    stages = sorted((s for s in ts if s.isdigit()), key=int)
    windows = {'warmup': (start, start + 30)}
    windows.update({s: (start + 30 + 60 * i, start + 90 + 60 * i) for i, s in enumerate(stages)})
    for t, v in received:
        for st, (a, b) in windows.items():
            if a <= t <= b:
                size[st] += v
                break
    out = []
    for st in sorted(reqs, key=lambda s: (not s.isdigit(), int(s) if s.isdigit() else 0)):
        if st not in windows:
            continue
        t0, t1 = windows[st]
        # 지표는 단계 양 끝 5초씩을 빼고 봄 - 스크랩 간격(5초) 때문에 이웃 단계 값이 섞이는 것을 막음
        pt, win = t1 - 5, max(t1 - t0 - 10, 5)
        n = reqs[st]
        nfail = sum(fail[st].values())
        rec = {
            'run': name, 'stage': st, 'requests': n,
            'rps': round(n / 60, 2) if st.isdigit() else None,
            # ABORT_ON_BREAK로 회차가 단계 중간에 멈췄으면 false (그 단계의 rps는 60초로 나눈 값이라 의미 없음)
            'stage_complete': t1 <= end,
            'p50_ms': pct(dur[st], 50), 'p95_ms': pct(dur[st], 95), 'p99_ms': pct(dur[st], 99),
            'error_rate_pct': round(100 * nfail / n, 2), 'errors': dict(fail[st]),
            'avg_response_bytes': round(size[st] / n) if n else None,
            'hikari_active_max': prom(f'max_over_time(hikaricp_connections_active[{win}s])', pt),
            'hikari_pending_max': prom(f'max_over_time(hikaricp_connections_pending[{win}s])', pt),
            'tomcat_busy_max': prom(f'max_over_time(tomcat_threads_busy_threads[{win}s])', pt),
            'heap_used_max_mb': (lambda v: round(v / 2**20, 1) if v else v)(prom(f'max_over_time(sum(jvm_memory_used_bytes{{area="heap"}})[{win}s:5s])', pt)),
            'gc_pause_s_per_s': prom(f'sum(increase(jvm_gc_pause_seconds_sum[{win}s])) / {win}', pt),
            'gc_count': prom(f'sum(increase(jvm_gc_pause_seconds_count[{win}s]))', pt),
            'app_process_cpu_avg': prom(f'avg_over_time(process_cpu_usage[{win}s])', pt),
        }
        for c in ('app', 'mysql', 'redis'):
            s = [x for x in stats[c] if t0 <= x[0] <= t1]
            rec[f'{c}_cpu_pct_max'] = max((x[1] for x in s), default=None)
            rec[f'{c}_mem_mib_max'] = round(max((x[2] for x in s), default=0), 1) if s else None
        out.append(rec)
    return out


if __name__ == '__main__':
    for name in sys.argv[2:]:
        for rec in summarize(sys.argv[1], name):
            print(json.dumps(rec, ensure_ascii=False))
