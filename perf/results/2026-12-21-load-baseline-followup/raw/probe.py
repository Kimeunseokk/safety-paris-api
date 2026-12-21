# 5초마다: (1) 시작 때 연 keep-alive 연결 하나로 GET, (2) 새 연결로 GET. 둘 다 타임아웃 5초
import http.client, socket, sys, time
end = time.time() + float(sys.argv[1])
keep = http.client.HTTPConnection('localhost', 18080, timeout=5)
def get(conn):
    t = time.time()
    try:
        conn.request('GET', '/api/help-locations'); r = conn.getresponse(); r.read()
        return f'{r.status} {1000*(time.time()-t):.0f}ms'
    except Exception as e:
        return f'ERR {type(e).__name__} {1000*(time.time()-t):.0f}ms'
while time.time() < end:
    ts = time.strftime('%H:%M:%S')
    k = get(keep)
    if k.startswith('ERR'):
        keep.close(); keep = http.client.HTTPConnection('localhost', 18080, timeout=5)  # 끊기면 다음부터 새 연결이 keep 역할
        k += ' (keep 연결 다시 만듦)'
    n = get(http.client.HTTPConnection('localhost', 18080, timeout=5))
    print(ts, 'keep:', k, '| new:', n, flush=True)
    time.sleep(5)
