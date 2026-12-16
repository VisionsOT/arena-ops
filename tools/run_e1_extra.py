# -*- coding: utf-8 -*-
"""
E1-b / E1-c 补充实验
=====================
E1-b：HYBRID 在 ε ∈ {0, 0.05, 0.1, 0.2, 0.5, 1.0} 下的 Pareto 扫描
E1-c：RANDOM / ELO / TRUESKILL / HYBRID 在 SNAKE 与 ENUM_OPT 分队下的对照

依赖应用已启动、数据集已导入、管理员可登录。
输出 docs/e1-extra-results.json，并在控制台打印表格。

用法：python tools\\run_e1_extra.py [--base http://127.0.0.1:8080] [--seed 20260101] [--matches 20000]
"""
import argparse
import json
import os
import sys

import requests


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--base', default='http://127.0.0.1:8080')
    ap.add_argument('--seed', type=int, default=20260101)
    ap.add_argument('--matches', type=int, default=20000)
    args = ap.parse_args()
    base = args.base.rstrip('/')
    proj = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

    s = requests.Session()
    r = s.post(base + '/api/auth/login', json={'username': 'admin', 'password': 'Admin@123'}).json()
    if r.get('code') != 200:
        raise RuntimeError('登录失败：%s' % r)

    def run(algorithm, team_split, epsilon):
        payload = {
            'algorithm': algorithm, 'teamSplit': team_split,
            'matches': args.matches, 'seed': args.seed,
            'epsilon': epsilon, 'force': False,
        }
        res = s.post(base + '/api/experiments/match/run', json=payload).json()
        if res.get('code') != 200 or not res.get('data'):
            raise RuntimeError('实验失败：%s %s' % (payload, res))
        e = res['data'][0]
        m = e['metrics'] or {}
        return {
            'id': e['id'], 'algorithm': e['algorithm'], 'teamSplit': e['teamSplit'],
            'epsilon': epsilon, 'status': e['status'],
            'quality': m.get('quality_mean'), 'pool_gap': m.get('pool_gap'),
            'true_gap': m.get('true_gap'), 'stomp_pct': m.get('stomp_pct'),
            'mae': m.get('mae'), 'rmse': m.get('rmse'),
        }

    epsilons = [0.0, 0.05, 0.1, 0.2, 0.5, 1.0]
    scan = []
    print('=== E1-b eps scan (HYBRID / ENUM_OPT) ===')
    print('  id  eps    quality  pool_gap  true_gap  stomp%   mae')
    for eps in epsilons:
        x = run('HYBRID', 'ENUM_OPT', eps)
        scan.append(x)
        print('  %-3s %-5s %8.4f %8.1f %8.1f %7.2f %6.1f' % (
            x['id'], eps, x['quality'], x['pool_gap'], x['true_gap'], x['stomp_pct'], x['mae']))

    splits = []
    print('\n=== E1-c team split (SNAKE vs ENUM_OPT) ===')
    print('  algorithm  split     id   quality  pool_gap  true_gap  stomp%   mae')
    for alg in ['RANDOM', 'ELO', 'TRUESKILL', 'HYBRID']:
        for split in ['SNAKE', 'ENUM_OPT']:
            x = run(alg, split, 0.1)
            splits.append(x)
            print('  %-10s %-9s %-3s %8.4f %8.1f %8.1f %7.2f %6.1f' % (
                alg, split, x['id'], x['quality'], x['pool_gap'], x['true_gap'],
                x['stomp_pct'], x['mae']))

    out = {
        'datasetVersion': None,
        'seed': args.seed, 'matches': args.matches,
        'epsilonScan': scan, 'teamSplit': splits,
    }
    # scan[0] 没有 datasetVersion 字段，补查一次实验详情
    exp_id = scan[0]['id']
    detail = s.get('%s/api/experiments/match/%s' % (base, exp_id)).json().get('data') or {}
    out['datasetVersion'] = detail.get('datasetVersion')

    path = os.path.join(proj, 'docs', 'e1-extra-results.json')
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(out, f, ensure_ascii=False, indent=2)
    print('\n结果已写入', path)
    return 0


if __name__ == '__main__':
    sys.exit(main())
