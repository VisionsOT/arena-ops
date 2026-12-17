# -*- coding: utf-8 -*-
"""
真实 LoL 数据 × 合成数据：外部分布对照
=======================================
输入（不提交到仓库）：
    .runtime/external-data/lol/matches.csv   Kaggle paololol/league-of-legends-ranked-matches
    sql/data/matches.csv                      本项目合成数据集

当前已下载的 Kaggle matches.csv 只有 duration / queue / season 等字段，
没有 winner / KDA，因此本脚本只做“对局时长”分布对比；
胜率、KDA 需要后续下载 stats1.csv / teamstats.csv 后再做。

输出：docs/real-data-validation.json
用法：python tools\\validate_real_lol.py
"""
import json
import math
import os

import numpy as np
import pandas as pd

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REAL = os.path.join(ROOT, '.runtime', 'external-data', 'lol', 'matches.csv')
SYNTH = os.path.join(ROOT, 'sql', 'data', 'matches.csv')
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


def main():
    if not os.path.exists(REAL):
        raise SystemExit('缺少真实数据：%s（先运行下载脚本）' % REAL)
    real = pd.read_csv(REAL)
    synth = pd.read_csv(SYNTH)

    real_ranked = real[real['queueid'] == 420]['duration'].astype(float).values
    synth_all = synth['duration_sec'].astype(float).values
    d, p = ks_2sample(synth_all, real_ranked)

    # 合成数据按 5 分钟分箱，用于页面对照或画图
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
        'realFile': 'matches.csv (not committed, .runtime/external-data/lol/)',
        'synthFile': 'sql/data/matches.csv (dataset ced58c71)',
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
            '已下载的 matches.csv 不含 winner/KDA，因此这一步只比较对局时长；胜率与 KDA 需下载 stats1.csv、teamstats.csv 后补做。',
        ],
    }
    with open(OUT, 'w', encoding='utf-8') as f:
        json.dump(out, f, ensure_ascii=False, indent=2)

    print('== 合成 vs 真实（LoL 排位 queue 420）对局时长 ==')
    print('合成 n=%d  mean=%.1fs  median=%.1fs  p5=%.1fs  p95=%.1fs' % (
        len(synth_all), synth_all.mean(), np.median(synth_all),
        np.percentile(synth_all, 5), np.percentile(synth_all, 95)))
    print('真实 n=%d  mean=%.1fs  median=%.1fs  p5=%.1fs  p95=%.1fs' % (
        len(real_ranked), real_ranked.mean(), np.median(real_ranked),
        np.percentile(real_ranked, 5), np.percentile(real_ranked, 95)))
    print('KS D=%.4f  p=%.3g' % (d, p))
    print('\n5 分钟分箱占比（合成 / 真实）：')
    for h in hist:
        print('  %4d-%4ds  %5.1f%%  %5.1f%%' % (
            h['binStartSec'], h['binEndSec'], h['synthPct'], h['realPct']))
    print('\n结果已写入', OUT)
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
