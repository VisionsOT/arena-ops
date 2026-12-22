# -*- coding: utf-8 -*-
"""
真实 LoL 数据 × 合成数据：外部分布对照
=======================================
输入（不提交到仓库，放在 .runtime/external-data/lol/）：
    matches.csv / participants.csv / stats1.csv / stats2.csv
    Kaggle: paololol/league-of-legends-ranked-matches

合成侧：
    sql/data/matches.csv, sql/data/match_players.csv（数据集 ced58c71）

输出：docs/real-data-validation.json
用法：python tools\\validate_real_lol.py
"""
import json
import math
import os

import numpy as np
import pandas as pd

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REAL_DIR = os.path.join(ROOT, '.runtime', 'external-data', 'lol')
REAL = os.path.join(REAL_DIR, 'matches.csv')
REAL_PARTICIPANTS = os.path.join(REAL_DIR, 'participants.csv')
REAL_STATS1 = os.path.join(REAL_DIR, 'stats1.csv')
REAL_STATS2 = os.path.join(REAL_DIR, 'stats2.csv')
SYNTH = os.path.join(ROOT, 'sql', 'data', 'matches.csv')
SYNTH_PLAYERS = os.path.join(ROOT, 'sql', 'data', 'match_players.csv')
OUT = os.path.join(ROOT, 'docs', 'real-data-validation.json')


def describe(x):
    x = np.asarray(x, dtype=float)
    x = x[np.isfinite(x)]
    return {
        'n': int(len(x)),
        'mean': round(float(x.mean()), 4),
        'std': round(float(x.std(ddof=1)), 4),
        'min': round(float(x.min()), 4),
        'p05': round(float(np.percentile(x, 5)), 4),
        'p25': round(float(np.percentile(x, 25)), 4),
        'median': round(float(np.median(x)), 4),
        'p75': round(float(np.percentile(x, 75)), 4),
        'p95': round(float(np.percentile(x, 95)), 4),
        'max': round(float(x.max()), 4),
    }


def ks_2sample(a, b):
    """双样本 KS 统计量与渐近 p 值（不依赖 scipy）。"""
    a = np.sort(np.asarray(a, dtype=float))
    b = np.sort(np.asarray(b, dtype=float))
    n1, n2 = len(a), len(b)
    grid = np.concatenate([a, b])
    cdf1 = np.searchsorted(a, grid, side='right') / n1
    cdf2 = np.searchsorted(b, grid, side='right') / n2
    d = float(np.max(np.abs(cdf1 - cdf2)))
    en = math.sqrt(n1 * n2 / (n1 + n2))
    lam = (en + 0.12 + 0.11 / en) * d
    if lam <= 0:
        return d, 1.0
    s = 0.0
    for k in range(1, 101):
        term = math.exp(-2.0 * k * k * lam * lam)
        s += (-1) ** (k - 1) * term
    p = max(0.0, min(1.0, 2.0 * s))
    return d, p


def kda_values(kills, deaths, assists):
    return (kills + assists) / np.maximum(deaths, 1)


def main():
    if not os.path.exists(REAL):
        raise SystemExit('缺少真实数据：%s（先运行下载脚本）' % REAL)
    real = pd.read_csv(REAL)
    synth = pd.read_csv(SYNTH)
    synth_players = pd.read_csv(SYNTH_PLAYERS, usecols=['result', 'kills', 'deaths', 'assists'])

    real_ranked = real[real['queueid'] == 420]['duration'].astype(float).values
    synth_all = synth['duration_sec'].astype(float).values
    d, p = ks_2sample(synth_all, real_ranked)

    bins = list(range(0, 3601, 300))
    synth_hist, _ = np.histogram(synth_all, bins=bins)
    real_hist, _ = np.histogram(real_ranked, bins=bins)
    hist = [{
        'binStartSec': bins[i], 'binEndSec': bins[i + 1],
        'synthPct': round(100.0 * int(synth_hist[i]) / len(synth_all), 2),
        'realPct': round(100.0 * int(real_hist[i]) / len(real_ranked), 2),
    } for i in range(len(synth_hist))]

    out = {
        'source': 'Kaggle: paololol/league-of-legends-ranked-matches',
        'sourceUrl': 'https://www.kaggle.com/datasets/paololol/league-of-legends-ranked-matches',
        'licenseNote': 'Other (specified in description); data ultimately belongs to Riot Games',
        'realFile': 'matches.csv / participants.csv / stats1.csv / stats2.csv (not committed, .runtime/external-data/lol/)',
        'synthFile': 'sql/data/matches.csv, sql/data/match_players.csv (dataset ced58c71)',
        'realRows': int(len(real)),
        'realRankedRows': int(len(real_ranked)),
        'synthRows': int(len(synth)),
        'comparison': '对局时长 duration_sec / duration（秒）；真实侧取 queueid=420 排位',
        'realDuration': describe(real_ranked),
        'synthDuration': describe(synth_all),
        'ks': {'statistic': round(d, 4), 'pValue': float('%.6g' % p)},
        'histogram300s': hist,
        'realDistributions': {
            'platformTop': {str(k): int(v) for k, v in real['platformid'].value_counts().head(5).items()},
            'queueTop': {str(k): int(v) for k, v in real['queueid'].value_counts().head(5).items()},
            'season': {str(k): int(v) for k, v in real['seasonid'].value_counts().sort_index().items()},
        },
        'notes': [
            '文档 05 原文写“9 万场”，当前 Kaggle 版本实际有 184,069 场、其中排位队列 420 共 %d 场。' % len(real_ranked),
            '真实 KDA/胜率需要 stats1+stats2+participants 联合；participants 没有稳定的跨局玩家身份（player 仅为每局 1~10）。',
            'KDA 定义：(kills+assists)/max(1,deaths)；真实侧只取 queue 420。',
        ],
    }

    # ---- KDA / 胜率（如果缺失 stats/participants 就跳过并注明） ----
    if os.path.exists(REAL_STATS1) and os.path.exists(REAL_STATS2) and os.path.exists(REAL_PARTICIPANTS):
        parts = pd.read_csv(REAL_PARTICIPANTS, usecols=['id', 'matchid', 'player'])
        s1 = pd.read_csv(REAL_STATS1, usecols=['id', 'win', 'kills', 'deaths', 'assists'])
        s2 = pd.read_csv(REAL_STATS2, usecols=['id', 'win', 'kills', 'deaths', 'assists'])
        stats = pd.concat([s1, s2], ignore_index=True)
        joined = parts.merge(stats, on='id', how='inner')
        joined = joined.merge(real[['id', 'queueid']], left_on='matchid', right_on='id',
                              how='inner', suffixes=('', '_match'))
        ranked = joined[joined['queueid'] == 420].copy()
        ranked['kda'] = kda_values(ranked['kills'].astype(float), ranked['deaths'].astype(float),
                                   ranked['assists'].astype(float))
        synth_kda = kda_values(synth_players['kills'].astype(float),
                               synth_players['deaths'].astype(float),
                               synth_players['assists'].astype(float))
        kd, kp = ks_2sample(synth_kda.values, ranked['kda'].values)

        real_win = {
            'participants': round(float(ranked['win'].mean()), 4),
            'team100': round(float(ranked.loc[ranked['player'] <= 5, 'win'].mean()), 4),
            'team200': round(float(ranked.loc[ranked['player'] > 5, 'win'].mean()), 4),
            'matches': int(ranked['matchid'].nunique()),
            'rows': int(len(ranked)),
        }
        synth_win = {
            'participants': round(float(synth_players['result'].mean()), 4),
            'team1': round(float((synth['winning_team'] == 1).mean()), 4),
            'team2': round(float((synth['winning_team'] == 2).mean()), 4),
            'matches': int(len(synth)),
            'rows': int(len(synth_players)),
        }
        out['realKda'] = describe(ranked['kda'].values)
        out['synthKda'] = describe(synth_kda.values)
        out['kdaKs'] = {'statistic': round(kd, 4), 'pValue': float('%.6g' % kp)}
        out['winRate'] = {
            'real': real_win, 'synth': synth_win,
            'note': '真实 team100/200 按 participant player 1~5 / 6~10 分组；合成按 winning_team 1/2',
        }
        out['statsCoverage'] = {
            'statsRows': int(len(stats)),
            'participantRows': int(len(parts)),
            'joinedRows': int(len(joined)),
            'rankedRows': int(len(ranked)),
        }
        print('== KDA / 胜率（真实 queue 420 vs 合成） ==')
        print('真实 KDA n=%d mean=%.3f median=%.3f p95=%.3f' % (
            len(ranked), ranked['kda'].mean(), ranked['kda'].median(), ranked['kda'].quantile(.95)))
        print('合成 KDA n=%d mean=%.3f median=%.3f p95=%.3f' % (
            len(synth_kda), synth_kda.mean(), synth_kda.median(), synth_kda.quantile(.95)))
        print('KDA KS D=%.4f p=%.3g' % (kd, kp))
        print('真实胜率', real_win)
        print('合成胜率', synth_win)
    else:
        out['kdaKs'] = None
        out['winRate'] = None
        out['statsCoverage'] = None
        out['notes'].append('stats1/stats2/participants 未齐，KDA/胜率尚未计算。')

    with open(OUT, 'w', encoding='utf-8') as f:
        json.dump(out, f, ensure_ascii=False, indent=2)

    print('\n== 合成 vs 真实（LoL 排位 queue 420）对局时长 ==')
    print('合成 n=%d  mean=%.1fs  median=%.1fs  p5=%.1fs  p95=%.1fs' % (
        len(synth_all), synth_all.mean(), np.median(synth_all),
        np.percentile(synth_all, 5), np.percentile(synth_all, 95)))
    print('真实 n=%d  mean=%.1fs  median=%.1fs  p5=%.1fs  p95=%.1fs' % (
        len(real_ranked), real_ranked.mean(), np.median(real_ranked),
        np.percentile(real_ranked, 5), np.percentile(real_ranked, 95)))
    print('时长 KS D=%.4f  p=%.3g' % (d, p))
    print('\n5 分钟分箱占比（合成 / 真实）：')
    for h in hist:
        print('  %4d-%4ds  %5.1f%%  %5.1f%%' % (
            h['binStartSec'], h['binEndSec'], h['synthPct'], h['realPct']))
    print('\n结果已写入', OUT)
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
