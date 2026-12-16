import os, sys, time, urllib.request

URL = "https://repo.huaweicloud.com/mysql/Downloads/MySQL-8.0/mysql-8.0.28-winx64.zip"
DEST_DIR = r"D:\deepharness\工作区\杂项\arena-ops\.runtime"
DEST = os.path.join(DEST_DIR, "mysql-8.0.28-winx64.zip")

os.makedirs(DEST_DIR, exist_ok=True)

if os.path.exists(DEST) and os.path.getsize(DEST) > 200 * 1024 * 1024:
    print("already downloaded:", os.path.getsize(DEST))
    sys.exit(0)

part = DEST + ".part"
start = time.time()
last = 0


def hook(blocks, block_size, total):
    global last
    done = blocks * block_size
    if total > 0 and (done - last > 8 * 1024 * 1024 or done >= total):
        last = done
        pct = done * 100.0 / total
        speed = done / max(time.time() - start, 0.1) / 1024 / 1024
        print(f"{pct:5.1f}%  {done/1024/1024:7.1f}MB / {total/1024/1024:.0f}MB  {speed:5.2f} MB/s", flush=True)


with urllib.request.urlopen(urllib.request.Request(URL, headers={"User-Agent": "curl/8.13.0"}), timeout=60) as r, open(part, "wb") as f:
    total = int(r.headers.get("Content-Length") or 0)
    print("content-length:", total, flush=True)
    blocks = 0
    while True:
        chunk = r.read(1024 * 512)
        if not chunk:
            break
        f.write(chunk)
        blocks += 1
        hook(blocks, 1024 * 512, total)

os.replace(part, DEST)
print("done:", DEST, os.path.getsize(DEST), "bytes")

