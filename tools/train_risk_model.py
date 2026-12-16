# -*- coding: utf-8 -*-
"""
ArenaOps · E2 风控离线训练脚本
================================
读取 sql/data 下的数据集（players / ground_truth / match_players / matches），
按与 Java 端 FeatureExtractor 完全一致的口径提取 8 维特征，然后：
  1) 复算规则基线（R1：f1_z>3 或 (f3>0.25 且 accountDays<30)）
  2) 复算可解释加权模型（权重与 risk_rule 初始值一致；阈值网格 30~90 步长 5）
  3) 用 numpy 训练逻辑回归（标准化 -> L2 逻辑回归），5 折交叉验证 + 全量系数导出
  4) 写出 src/main/resources/risk_model.json 与 docs/e2-results.json

依赖：仅 numpy（bundled Python 自带）。
运行：python tools/train_risk_model.py
可复现：固定 seed、固定遍历顺序；重复运行输出一致（JSON 中浮点按固定精度写出）。
"""
import csv
import json
import math
import os
import sys
from datetime import date, datetime

import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(ROOT, "sql", "data")
RESOURCES = os.path.join(ROOT, "src", "main", "resources")
DOCS = os.path.join(ROOT, "docs")

# 与 sql/seed_core.sql 中 risk_rule 初始权重一致
WEIGHTS = {"F1": 20.0, "F2": 10.0, "F3": 15.0, "F4": 15.0,
           "F5": 8.0, "F6": 10.0, "F7": 12.0, "F8": 10.0}

# 加权模型归一化参数（与 RiskScorer 保持一致）
Z_K = 4.0
WIN_JUMP_SD = 0.11
F7_DENSITY_MAX = 0.08

FEATURE_NAMES = [
    "f1_hit_z", "f2_stability_z", "f3_win_jump", "f4_clutch_lift",
    "f5_event_entropy_z", "f6_account_days", "f7_report_density", "f8_efficiency_z",
]


def read_csv(name):
    with open(os.path.join(DATA, name), "r", encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f))


def median(vals):
    return float(np.median(vals)) if len(vals) else 0.0


def mad(vals, med):
    if not len(vals):
        return 0.0
    return float(np.median(np.abs(np.asarray(vals) - med)))


def std_fallback(vals):
    if len(vals) < 2:
        return 0.0
    return float(np.std(vals, ddof=1))


def robust_z(vals, med, md, signed=1.0):
    if md is None or md < 1e-9:
        md = std_fallback(vals)
    if md is None or md < 1e-9:
        md = 1.0
    return signed * 0.6745 * (np.asarray(vals) - med) / md


def load_dataset():
    players = read_csv("players.csv")
    gt_rows = read_csv("ground_truth.csv")
    gt = {int(r["player_id"]): (r["cheat_type"] or None) for r in gt_rows}
    matches = read_csv("matches.csv")
    match_time = {int(r["id"]): r["start_time"] for r in matches}
    match_rows = read_csv("match_players.csv")

    by_player = {}
    for r in match_rows:
        pid = int(r["player_id"])
        by_player.setdefault(pid, []).append({
            "match_id": int(r["match_id"]),
            "start_time": match_time[int(r["match_id"])],
            "result": int(r["result"]),
            "accuracy": float(r["accuracy"]),
            "apm": float(r["apm"]),
            "deaths": float(r["deaths"]),
            "damage": float(r["damage"]),
            "event_count": float(r["event_count"]),
        })
    for rows in by_player.values():
        rows.sort(key=lambda x: (x["start_time"], x["match_id"]))

    ref_date = max(match_time.values())[:10]
    ref_dt = datetime.strptime(ref_date, "%Y-%m-%d").date()

    out = []
    for p in players:
        pid = int(p["id"])
        rows = by_player.get(pid, [])
        created = datetime.strptime(p["created_at"][:10], "%Y-%m-%d").date()
        account_days = max(1, (ref_dt - created).days)
        out.append({
            "id": pid,
            "mmr": float(p["mmr"]),
            "report_count_30d": int(p["report_count_30d"]),
            "account_days": account_days,
            "matches": rows,
            "cheat_type": gt.get(pid),
        })
    # 玩家按 id 升序（与数据库查询一致）
    out.sort(key=lambda x: x["id"])
    return out


def compute_raw_features(players):
    """第一步：与 Java 一致地计算每个玩家的原始统计量。"""
    stats = []
    for p in players:
        rows = p["matches"]
        n = len(rows)
        accs = [r["accuracy"] for r in rows]
        apms = [r["apm"] for r in rows]
        events = [r["event_count"] for r in rows]
        deaths = [r["deaths"] for r in rows]
        damages = [r["damage"] for r in rows]
        recent = rows[-20:] if n > 20 else rows
        hist = rows[:-20] if n > 20 else []
        recent_acc = sorted(r["accuracy"] for r in recent)
        recent_win = sum(r["result"] for r in recent) / max(len(recent), 1)
        hist_win = (sum(r["result"] for r in hist) / len(hist)) if hist else recent_win
        top4 = recent_acc[-4:] if len(recent_acc) >= 4 else recent_acc
        med = median(recent_acc)
        stats.append({
            "id": p["id"],
            "bucket": int(math.floor(p["mmr"] / 200.0)),
            "acc_mean": float(np.mean(accs)) if accs else 0.0,
            "apm_std": float(np.std(apms, ddof=1)) if len(apms) >= 2 else 0.0,
            "event_mean": float(np.mean(events)) if events else 0.0,
            "death_mean": float(np.mean(deaths)) if deaths else 0.0,
            "damage_mean": float(np.mean(damages)) if damages else 0.0,
            "death_damage_ratio": (float(np.mean(deaths)) /
                                   (float(np.mean(damages)) / 1000.0 + 1.0)) if damages else 0.0,
            "recent_win": recent_win,
            "hist_win": hist_win,
            "clutch_lift": (float(np.mean(top4)) - med) if recent_acc else 0.0,
            "report_count": p["report_count_30d"],
            "account_days": p["account_days"],
            "n": n,
            "cheat_type": p["cheat_type"],
            "matches": rows,
        })

    # 统一算 z：f1/f8 按 mmr 桶（段位），f2/f5 全局，f4 全局（仅用于加权归一）
    by_bucket = {}
    for s in stats:
        by_bucket.setdefault(s["bucket"], []).append(s)

    acc_z = {}
    ratio_z = {}
    for b, group in by_bucket.items():
        acc_vals = [g["acc_mean"] for g in group]
        med = median(acc_vals)
        md = mad(acc_vals, med)
        zs = robust_z(acc_vals, med, md)
        for g, z in zip(group, zs):
            acc_z[g["id"]] = float(z)
        ratio_vals = [g["death_damage_ratio"] for g in group]
        med = median(ratio_vals)
        md = mad(ratio_vals, med)
        zs = robust_z(ratio_vals, med, md)
        for g, z in zip(group, zs):
            ratio_z[g["id"]] = float(z)

    apm_vals = [s["apm_std"] for s in stats]
    med = median(apm_vals)
    md = mad(apm_vals, med)
    apm_z = robust_z(apm_vals, med, md, signed=-1.0)

    event_vals = [s["event_mean"] for s in stats]
    med = median(event_vals)
    md = mad(event_vals, med)
    event_z = robust_z(event_vals, med, md, signed=-1.0)

    clutch_vals = [s["clutch_lift"] for s in stats]
    med = median(clutch_vals)
    md = mad(clutch_vals, med)
    clutch_z = robust_z(clutch_vals, med, md)

    for i, s in enumerate(stats):
        s["f1"] = acc_z[s["id"]]
        s["f2"] = float(apm_z[i])
        s["f3"] = s["recent_win"] - s["hist_win"]
        s["f4"] = s["clutch_lift"]
        s["f4_z"] = float(clutch_z[i])
        s["f5"] = float(event_z[i])
        s["f6"] = float(s["account_days"])
        s["f7"] = s["report_count"] / max(s["n"], 1)
        s["f8"] = ratio_z[s["id"]]
    return stats


def feature_matrix(stats):
    X = np.array([[s["f1"], s["f2"], s["f3"], s["f4"], s["f5"],
                   s["f6"], s["f7"], s["f8"]] for s in stats], dtype=float)
    y = np.array([1.0 if s["cheat_type"] else 0.0 for s in stats], dtype=float)
    return X, y


def clamp(x, lo, hi):
    return max(lo, min(hi, x))


def zcenter(z):
    return clamp(50.0 + 50.0 * z / Z_K, 0.0, 100.0)


def norm_f3(jump):
    return clamp(50.0 + 50.0 * (jump / WIN_JUMP_SD) / Z_K, 0.0, 100.0)


def norm_f6(account_days):
    return clamp((30.0 - account_days) / 15.0 * 100.0, 0.0, 100.0)


def norm_f7(density):
    return clamp(density / F7_DENSITY_MAX * 100.0, 0.0, 100.0)


def weighted_scores(stats):
    scores = []
    contributions = []
    for s in stats:
        norms = {
            "F1": zcenter(s["f1"]), "F2": zcenter(s["f2"]), "F3": norm_f3(s["f3"]),
            "F4": zcenter(s["f4_z"]), "F5": zcenter(s["f5"]),
            "F6": norm_f6(s["f6"]), "F7": norm_f7(s["f7"]), "F8": zcenter(s["f8"]),
        }
        score = sum(WEIGHTS[k] * norms[k] / 100.0 for k in WEIGHTS)
        scores.append(score)
        contributions.append({k: round(WEIGHTS[k] * norms[k] / 100.0, 4) for k in WEIGHTS})
    return np.array(scores), contributions


def rule_flags(stats, f1_th=3.0, f3_th=0.25, age_th=30):
    return np.array([1 if (s["f1"] > f1_th or (s["f3"] > f3_th and s["f6"] < age_th)) else 0
                     for s in stats], dtype=int)


def confusion(pred, y):
    pred = np.asarray(pred).astype(int)
    y = np.asarray(y).astype(int)
    tp = int(((pred == 1) & (y == 1)).sum())
    fp = int(((pred == 1) & (y == 0)).sum())
    fn = int(((pred == 0) & (y == 1)).sum())
    tn = int(((pred == 0) & (y == 0)).sum())
    p = tp / (tp + fp) if (tp + fp) else 0.0
    r = tp / (tp + fn) if (tp + fn) else 0.0
    f1 = 2 * p * r / (p + r) if (p + r) else 0.0
    return {"tp": tp, "fp": fp, "fn": fn, "tn": tn,
            "precision": round(p, 4), "recall": round(r, 4), "f1": round(f1, 4)}


def auc(score, y):
    y = np.asarray(y).astype(int)
    ranks = np.argsort(np.argsort(np.asarray(score))) + 1.0
    # average ranks for ties
    order = np.argsort(np.asarray(score))
    sorted_scores = np.asarray(score)[order]
    avg_ranks = np.empty(len(score), dtype=float)
    i = 0
    while i < len(sorted_scores):
        j = i
        while j + 1 < len(sorted_scores) and sorted_scores[j + 1] == sorted_scores[i]:
            j += 1
        rank = (i + j) / 2.0 + 1.0
        for t in range(i, j + 1):
            avg_ranks[order[t]] = rank
        i = j + 1
    n1 = y.sum()
    n0 = len(y) - n1
    if n1 == 0 or n0 == 0:
        return 0.5
    return float((avg_ranks[y == 1].sum() - n1 * (n1 + 1) / 2.0) / (n1 * n0))


def sigmoid(z):
    z = np.asarray(z, dtype=float)
    out = np.empty_like(z)
    pos = z >= 0
    out[pos] = 1.0 / (1.0 + np.exp(-z[pos]))
    ez = np.exp(z[~pos])
    out[~pos] = ez / (1.0 + ez)
    return out


def fit_logistic(X, y, lam=1.0, iters=20000, lr=0.5):
    mean = X.mean(axis=0)
    std = X.std(axis=0, ddof=0)
    std[std < 1e-9] = 1.0
    Xs = (X - mean) / std
    n, d = Xs.shape
    w = np.zeros(d)
    b = 0.0
    for _ in range(iters):
        p = sigmoid(Xs @ w + b)
        gw = Xs.T @ (p - y) / n + lam * w / n
        gb = float((p - y).mean())
        w -= lr * gw
        b -= lr * gb
    return mean, std, w, b


def predict_logistic(X, mean, std, w, b):
    return sigmoid(((X - mean) / std) @ w + b)


def scan_threshold(scores, y, lo=30, hi=90, step=5):
    best = None
    for th in range(lo, hi + 1, step):
        m = confusion((scores >= th).astype(int), y)
        if best is None or m["f1"] > best[1]["f1"] or (
                m["f1"] == best[1]["f1"] and m["precision"] > best[1]["precision"]):
            best = (th, m)
    return best


def type_recall(stats, y_pred):
    out = {}
    for t in ["AIMBOT", "SUBTLE", "ACTOR"]:
        idx = [i for i, s in enumerate(stats) if s["cheat_type"] == t]
        out[t] = round(float(np.mean([y_pred[i] for i in idx])) if idx else 0.0, 4)
    return out


def fmt(v):
    return round(float(v), 8)


def main():
    players = load_dataset()
    stats = compute_raw_features(players)
    X, y = feature_matrix(stats)

    # 1) 规则基线
    rule_pred = rule_flags(stats)
    rule_metrics = confusion(rule_pred, y)

    # 2) 加权
    w_scores, contributions = weighted_scores(stats)
    w_th, w_metrics = scan_threshold(w_scores, y)
    w_at_60 = confusion((w_scores >= 60).astype(int), y)

    # 3) 逻辑回归（5 折交叉验证 + 全量训练）
    rng = np.random.RandomState(20260101)
    idx = rng.permutation(len(y))
    folds = np.array_split(idx, 5)
    oof = np.zeros(len(y))
    for k in range(5):
        test_idx = folds[k]
        train_idx = np.concatenate([folds[j] for j in range(5) if j != k])
        mean_k, std_k, w_k, b_k = fit_logistic(X[train_idx], y[train_idx])
        oof[test_idx] = predict_logistic(X[test_idx], mean_k, std_k, w_k, b_k)
    oof_scores = oof * 100.0
    oof_th, oof_metrics = scan_threshold(oof_scores, y)
    oof_auc = auc(oof, y)

    mean, std, w, b = fit_logistic(X, y)
    train_prob = predict_logistic(X, mean, std, w, b)
    train_th, train_metrics = scan_threshold(train_prob * 100.0, y)
    train_auc = auc(train_prob, y)

    # 4) 导出
    model = {
        "model": "LOGISTIC",
        "version": "1.0",
        "datasetVersion": "ced58c71",
        "featureNames": FEATURE_NAMES,
        "mean": [fmt(v) for v in mean],
        "std": [fmt(v) for v in std],
        "coef": [fmt(v) for v in w],
        "intercept": fmt(b),
        "threshold": float(train_th) / 100.0,
        "auc": round(train_auc, 4),
        "cvAuc": round(oof_auc, 4),
        "cvF1": oof_metrics["f1"],
        "trainedAt": "2026-12-16",
    }
    os.makedirs(RESOURCES, exist_ok=True)
    with open(os.path.join(RESOURCES, "risk_model.json"), "w", encoding="utf-8") as f:
        json.dump(model, f, ensure_ascii=False, indent=2)
        f.write("\n")

    # 人类可读的 E2 结果
    results = {
        "datasetVersion": "ced58c71",
        "samples": len(stats),
        "positive": int(y.sum()),
        "rule": {"metrics": rule_metrics},
        "weighted": {
            "threshold": w_th,
            "metrics": w_metrics,
            "at60": w_at_60,
            "typeRecall": type_recall(stats, (w_scores >= w_th).astype(int)),
            "maxScore": round(float(w_scores.max()), 4),
        },
        "logistic": {
            "cvThreshold": oof_th,
            "cvMetrics": oof_metrics,
            "cvAuc": round(oof_auc, 4),
            "trainThreshold": train_th,
            "trainMetrics": train_metrics,
            "trainAuc": round(train_auc, 4),
            "typeRecallCv": type_recall(stats, (oof_scores >= oof_th).astype(int)),
        },
        "featureSummary": {},
    }
    for i, name in enumerate(FEATURE_NAMES):
        results["featureSummary"][name] = {
            "normalMean": round(float(X[y == 0, i].mean()), 4),
            "cheatMean": round(float(X[y == 1, i].mean()), 4),
            "auc": round(auc(X[:, i], y), 4),
        }
    os.makedirs(DOCS, exist_ok=True)
    with open(os.path.join(DOCS, "e2-results.json"), "w", encoding="utf-8") as f:
        json.dump(results, f, ensure_ascii=False, indent=2)
        f.write("\n")

    print("E2 规则基线:", json.dumps(rule_metrics, ensure_ascii=False))
    print("E2 加权: th=%d %s" % (w_th, json.dumps(w_metrics, ensure_ascii=False)))
    print("E2 加权@60:", json.dumps(w_at_60, ensure_ascii=False))
    print("E2 逻辑回归 CV: th=%d %s auc=%.4f" % (oof_th, json.dumps(oof_metrics, ensure_ascii=False), oof_auc))
    print("E2 逻辑回归 全量: th=%d %s auc=%.4f" % (train_th, json.dumps(train_metrics, ensure_ascii=False), train_auc))
    print("导出:", os.path.join(RESOURCES, "risk_model.json"))
    print("coef:", [round(float(v), 5) for v in w], "intercept:", round(float(b), 5))
    return 0


if __name__ == "__main__":
    sys.exit(main())
