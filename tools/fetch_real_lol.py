# -*- coding: utf-8 -*-
"""
下载 Kaggle 真实 LoL Ranked Matches 数据集（不提交数据文件）
===========================================================
数据集：paololol/league-of-legends-ranked-matches
许可：Other (specified in description)，数据最终归属 Riot Games；仅用于外部佐证。

说明：
  - 全量压缩包约 195MB，解压后约 680MB；
  - 下载走 Kaggle 的公开 API，无需令牌；
  - 下载文件放在 .runtime/external-data/lol/（已被 .gitignore 忽略）；
  - 本仓库只提交本下载脚本，不提交任何真实数据文件。

用法：
  python tools\\fetch_real_lol.py                        # 只下 matches.csv（默认，用于时长验证）
  python tools\\fetch_real_lol.py --files participants.csv teamstats.csv
  python tools\\fetch_real_lol.py --all                  # 下全部（体积大，网络差时慎用）
"""
import argparse
import io
import os
import sys
import time
import zipfile

import requests

DATASET = 'paololol/league-of-legends-ranked-matches'
BASE = 'https://www.kaggle.com/api/v1/datasets/download/' + DATASET + '/'
ALL_FILES = ['champs.csv', 'matches.csv', 'participants.csv', 'stats1.csv', 'stats2.csv',
             'teamstats.csv', 'teambans.csv']
HEADERS = {'User-Agent': 'Mozilla/5.0'}


def download(name, out_dir, retries=3):
    target = os.path.join(out_dir, name)
    if os.path.exists(target) and os.path.getsize(target) > 0:
        print('skip %-16s already exists (%d bytes)' % (name, os.path.getsize(target)))
        return
    last = None
    for attempt in range(1, retries + 1):
        try:
            print('get  %-16s attempt %d/%d ...' % (name, attempt, retries), flush=True)
            with requests.get(BASE + name, headers=HEADERS, timeout=(15, 180), stream=True) as r:
                r.raise_for_status()
                buf = io.BytesIO()
                got = 0
                for chunk in r.iter_content(1024 * 256):
                    if chunk:
                        buf.write(chunk)
                        got += len(chunk)
                print('  zip bytes %d' % got, flush=True)
            raw = buf.getvalue()
            try:
                z = zipfile.ZipFile(io.BytesIO(raw))
                members = z.namelist()
                if name not in members:
                    raise IOError('zip 内没有 %s，实际成员：%s' % (name, members))
                z.extract(name, out_dir)
            except zipfile.BadZipFile:
                # Kaggle 对小文件/部分文件会直接返回原始 CSV；大文件才包一层 zip
                if raw.lstrip()[:1] == b'<':
                    raise IOError('下载返回的是 HTML 而不是数据文件')
                with open(target, 'wb') as f:
                    f.write(raw)
            print('  ok   %s -> %s (%d bytes)' % (name, target, os.path.getsize(target)), flush=True)
            return
        except Exception as e:  # 网络抖动时重试
            last = e
            print('  fail %s: %s' % (name, e), flush=True)
            if attempt < retries:
                time.sleep(3 * attempt)
    raise RuntimeError('下载失败 %s: %s' % (name, last))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--files', nargs='*', default=['matches.csv'],
                    help='要下载的文件，默认 matches.csv')
    ap.add_argument('--all', action='store_true', help='下载全部文件（约 195MB）')
    ap.add_argument('--out', default=None, help='输出目录，默认 .runtime/external-data/lol')
    args = ap.parse_args()
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    out_dir = args.out or os.path.join(root, '.runtime', 'external-data', 'lol')
    os.makedirs(out_dir, exist_ok=True)
    files = ALL_FILES if args.all else args.files
    for name in files:
        if name not in ALL_FILES:
            print('unknown file: %s (可选: %s)' % (name, ', '.join(ALL_FILES)))
            return 2
        download(name, out_dir)
    print('done ->', out_dir)
    return 0


if __name__ == '__main__':
    sys.exit(main())
