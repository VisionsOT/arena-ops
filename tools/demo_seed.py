# -*- coding: utf-8 -*-
"""
ArenaOps 演示数据一键准备（E2 / E3 / E4）
==========================================
需要应用已启动（http://127.0.0.1:8080）且数据集已导入。

  1) E2：按 WEIGHTED 扫描生成 PENDING 风险任务（幂等：已有 PENDING 会跳过）
  2) E3：baseline(drop=1.0,sink=1.0) 与 tuned(drop=0.8,sink=1.1)，seed=20260101，30 天 × 1000 次
  3) E4：创建 32 人 5 轮瑞士轮，逐轮生成配对并按确定性规则录赛果

用法：python tools\\demo_seed.py [--base http://127.0.0.1:8080]
"""
import argparse
import sys

import requests


def login(base, username, password):
    s = requests.Session()
    r = s.post(base + '/api/auth/login', json={'username': username, 'password': password})
    body = r.json()
    if body.get('code') != 200:
        raise RuntimeError('登录失败：%s' % body)
    return s


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--base', default='http://127.0.0.1:8080')
    args = ap.parse_args()
    base = args.base.rstrip('/')
    admin = login(base, 'admin', 'Admin@123')

    # ---- E2：扫描（幂等） ----
    r = admin.post(base + '/api/risk/scan', json={'model': 'WEIGHTED'}).json()
    print('E2 scan:', r.get('code'), r.get('data') and {
        k: r['data'].get(k) for k in ['datasetVersion', 'model', 'threshold', 'scanned', 'flagged', 'created', 'skipped']
    })

    # ---- E3：baseline + tuned（幂等键 seed + paramsHash） ----
    runs = []
    for name, drop, sink in [('baseline', 1.0, 1.0), ('tuned', 0.8, 1.1)]:
        body = {'name': name, 'days': 30, 'runs': 1000, 'seed': 20260101,
                'dropRate': drop, 'sinkScale': sink}
        r = admin.post(base + '/api/economy/simulate', json=body).json()
        if r.get('code') != 200:
            raise RuntimeError('经济模拟失败：%s' % r)
        run = r['data']['run']
        runs.append(run)
        print('E3 %-8s id=%s inflation=%s%% gini=%s p99=%s turnover=%s warn=%s' % (
            name, run['id'], run['inflationRate'], run['gini'], run['p99Share'],
            run['turnover'], run.get('warnFlag')))
    if runs[1]['inflationRate'] >= runs[0]['inflationRate']:
        raise RuntimeError('tuned 通胀未低于 baseline')

    # ---- E4：32 人 5 轮瑞士轮 ----
    tournaments = admin.get(base + '/api/tournaments').json().get('data') or []
    target = next((t for t in tournaments
                   if t['name'] == 'ArenaOps 公开赛 S1' and t['participantCount'] == 32
                   and t['totalRounds'] == 5), None)
    if target is None:
        r = admin.post(base + '/api/tournaments',
                       json={'name': 'ArenaOps 公开赛 S1', 'totalRounds': 5,
                             'playerCount': 32, 'format': 'SWISS'}).json()
        if r.get('code') != 200:
            raise RuntimeError('创建赛事失败：%s' % r)
        target = r['data']
    tid = target['id']
    if target['status'] != 'FINISHED':
        while True:
            cur = admin.get('%s/api/tournaments/%s' % (base, tid)).json()['data']
            if cur['status'] == 'FINISHED' or cur['currentRound'] >= cur['totalRounds']:
                break
            rr = admin.post('%s/api/tournaments/%s/rounds' % (base, tid)).json()
            if rr.get('code') != 200:
                raise RuntimeError('生成轮次失败：%s' % rr)
            for p in rr['data']:
                if p.get('playerB') is None:
                    continue
                result = 1 if p['playerA'] < p['playerB'] else 2
                res = admin.post('%s/api/tournaments/%s/pairings/%s/result' % (
                    base, tid, p['id']), json={'result': result}).json()
                if res.get('code') != 200:
                    raise RuntimeError('录入赛果失败：%s' % res)
    cur = admin.get('%s/api/tournaments/%s' % (base, tid)).json()['data']
    standings = admin.get('%s/api/tournaments/%s/standings' % (base, tid)).json()['data']
    pairings = admin.get('%s/api/tournaments/%s/pairings' % (base, tid)).json()['data']
    print('E4 tournament id=%s status=%s rounds=%s pairings=%s champion=%s pts=%s' % (
        tid, cur['status'], cur['currentRound'], len(pairings),
        standings[0]['nickname'], standings[0]['points']))
    return 0


if __name__ == '__main__':
    sys.exit(main())
