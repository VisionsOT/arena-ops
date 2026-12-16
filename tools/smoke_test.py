# -*- coding: utf-8 -*-
"""
ArenaOps 端到端冒烟验收脚本（真实 HTTP 请求）
==============================================
用法（应用已启动、demo_seed.py 已执行）：
    python tools\\smoke_test.py [--base http://127.0.0.1:8080]

覆盖：健康检查、角色权限、玩家/对局、风控 E2、经济 E3 幂等、瑞士轮 E4、导入幂等、报表。
"""
import argparse
import io
import os
import sys

import requests


def check(cond, msg):
    if not cond:
        raise AssertionError(msg)
    print('  [PASS]', msg)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--base', default='http://127.0.0.1:8080')
    args = ap.parse_args()
    base = args.base.rstrip('/')
    proj = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

    print('1) 健康检查')
    r = requests.get(base + '/api/health', timeout=10).json()
    check(r.get('data') == 'UP', '/api/health = UP')

    print('2) 登录与角色权限')
    admin = requests.Session()
    r = admin.post(base + '/api/auth/login', json={'username': 'admin', 'password': 'Admin@123'}).json()
    check(r.get('code') == 200 and r['data']['role'] == 'ADMIN', 'admin 登录成功')
    player = requests.Session()
    r = player.post(base + '/api/auth/login', json={'username': 'player01', 'password': 'Pl@123456'}).json()
    check(r.get('code') == 200 and r['data']['role'] == 'PLAYER', 'player01 登录成功')
    check(r['data'].get('playerId') == 2, 'player01 已绑定玩家 #2')
    r = player.get(base + '/api/players').json()
    check(r.get('code') == 403, 'PLAYER 访问 /api/players 返回 403')
    r = admin.get(base + '/api/players', params={'page': 1, 'size': 1}).json()
    check(r.get('code') == 200 and r['data']['total'] == 500, '玩家总数 = 500')
    r = admin.get(base + '/api/matches', params={'page': 1, 'size': 1}).json()
    check(r.get('code') == 200 and r['data']['total'] == 5000, '对局总数 = 5000')
    r = admin.get(base + '/api/players/2').json()
    check(r.get('code') == 200 and len(r['data'].get('recentMatches') or []) > 0, '玩家详情含最近对局')

    print('3) 风控 E2')
    r = admin.post(base + '/api/risk/scan', json={'model': 'WEIGHTED'}).json()
    check(r.get('code') == 200 and r['data']['scanned'] == 500, 'WEIGHTED 扫描 500 人')
    stats = admin.get(base + '/api/risk/stats').json()['data']
    models = {m['model']: m for m in stats['models']}
    check(stats['positive'] == 25 and stats['total'] == 500, 'E2 评测集 25/500')
    check(models['WEIGHTED']['confusion']['f1'] >= 0.75,
          'WEIGHTED F1 = %s (>=0.75)' % models['WEIGHTED']['confusion']['f1'])
    check(models['LOGISTIC']['confusion']['f1'] >= 0.82,
          'LOGISTIC F1 = %s (>=0.82)' % models['LOGISTIC']['confusion']['f1'])
    r = admin.get(base + '/api/risk/tasks', params={'status': 'PENDING', 'page': 1, 'size': 5}).json()
    check(r.get('code') == 200 and r['data']['total'] > 0, '存在 PENDING 风险任务：%s' % r['data']['total'])
    r = admin.post(base + '/api/risk/recalibrate').json()
    check(r.get('code') == 200 and len(r['data']) == 2, '阈值校准返回 WEIGHTED/LOGISTIC 两项')
    r2 = admin.post(base + '/api/risk/recalibrate').json()
    check(all(x['updated'] is False for x in r2['data']), '阈值校准幂等（重复调用 updated=false）')

    print('4) 经济 E3')
    body = {'name': 'baseline', 'days': 30, 'runs': 1000, 'seed': 20260101,
            'dropRate': 1.0, 'sinkScale': 1.0}
    b = admin.post(base + '/api/economy/simulate', json=body).json()['data']
    b2 = admin.post(base + '/api/economy/simulate', json=body).json()['data']
    check(b['run']['id'] == b2['run']['id'], '同 seed 同参数命中幂等（返回同一 runId）')
    tbody = {'name': 'tuned', 'days': 30, 'runs': 1000, 'seed': 20260101,
             'dropRate': 0.8, 'sinkScale': 1.1}
    t = admin.post(base + '/api/economy/simulate', json=tbody).json()['data']
    check(len(b['daily']) == 30 and len(t['daily']) == 30, '每日结果 30 行')
    check(float(t['run']['inflationRate']) < float(b['run']['inflationRate']),
          'tuned 通胀 %s%% < baseline %s%%' % (t['run']['inflationRate'], b['run']['inflationRate']))
    check(b['daily'][0].get('stockP05') is not None and b['daily'][0].get('stockP95') is not None,
          '含 P5 / P50 / P95 分位结果')

    print('5) 瑞士轮 E4')
    tournaments = admin.get(base + '/api/tournaments').json()['data']
    t0 = next(x for x in tournaments if x['name'] == 'ArenaOps 公开赛 S1')
    check(t0['status'] == 'FINISHED' and t0['participantCount'] == 32 and t0['currentRound'] == 5,
          '32 人 5 轮赛事已完成')
    ps = admin.get(base + '/api/tournaments/%s/pairings' % t0['id']).json()['data']
    keys = set()
    for p in ps:
        if p.get('playerB'):
            k = tuple(sorted([p['playerA'], p['playerB']]))
            keys.add(k)
    check(len(ps) == 80 and len(keys) == 80, '80 场配对无重复')
    standings = admin.get(base + '/api/tournaments/%s/standings' % t0['id']).json()['data']
    check(len(standings) == 32, '积分榜 32 人')
    check(max(abs(x['sideBalance']) for x in standings) <= 1, '所有选手先后手差 <= 1')

    print('6) 对局 CSV 导入幂等')
    with open(os.path.join(proj, 'sql', 'data', 'matches.csv'), 'rb') as f:
        r = admin.post(base + '/api/matches/import',
                       files={'file': ('matches.csv', f, 'text/csv')}).json()
    check(r.get('code') == 200 and r['data']['skipped'] == 5000 and r['data']['inserted'] == 0,
          '重复导入 5000 场：inserted=0, skipped=5000')
    r = admin.get(base + '/api/experiments/match/latest').json()
    check(r.get('code') == 200 and len(r['data']) > 0, 'E1 实验台有历史成功结果')
    r = admin.get(base + '/api/dashboard/summary').json()
    check(r.get('code') == 200 and r['data']['cards']['playerCount'] == 500, '仪表盘摘要正常')

    print('\n全部冒烟检查通过 OK')
    return 0


if __name__ == '__main__':
    sys.exit(main())
