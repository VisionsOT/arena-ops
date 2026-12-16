#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
ArenaOps 数据集生成器
=====================

设计目标（对应 docs/05-数据生成方案.md）：
1) 数据自带答案：每个玩家有真实技能 true_mmr，每个作弊样本有 cheat_type 标签；
2) 完全离线、固定种子、逐位可复现（同参数重跑，输出文件 SHA1 一致）；
3) 生成"像真的"数据：胜负由 Bradley-Terry 模型决定，而不是随机掷硬币。

产出（默认输出到 sql/data/）：
    players.csv         玩家主数据（系统观测值，不含真值）
    ground_truth.csv    真值表（true_mmr / cheat_type），仅评测使用
    matches.csv         对局主表
    match_players.csv   玩家-对局明细（反作弊特征来源）
    economy_tx.csv      经济流水
    manifest.json       版本、行数、SHA1 校验和
可选：
    --emit-sql          额外生成 import_data.sql（纯 SQL 导入，交付包免 Python）

用法：
    python tools/gen_dataset.py --seed 20260101 --players 500 --matches 5000 --cheat-rate 0.05
"""

import argparse
import csv
import hashlib
import json
import math
import os
import random
import sys
from datetime import datetime, timedelta

GENERATOR_VERSION = "1.0.0"

REGIONS = ["CN-EAST", "CN-NORTH", "CN-SOUTH"]
REGION_P = [0.5, 0.3, 0.2]
ROLES = ["TOP", "JUNGLE", "MID", "ADC", "SUPPORT"]
MODES = ["RANKED"]

# 作弊类型与占比（相对作弊样本内部）
CHEAT_TYPES = [("AIMBOT", 0.40), ("SUBTLE", 0.40), ("ACTOR", 0.20)]


# ----------------------------------------------------------------------
# 工具函数
# ----------------------------------------------------------------------
def clamp(x, lo, hi):
    return max(lo, min(hi, x))


def trunc_normal(rng, mu, sd, lo, hi):
    """截断正态：拒绝采样，保证落在 [lo, hi]。"""
    for _ in range(1000):
        v = rng.gauss(mu, sd)
        if lo <= v <= hi:
            return v
    return clamp(mu, lo, hi)


def percentile_of(value, sorted_values):
    """返回 value 在样本中的分位（0~1）。"""
    import bisect
    idx = bisect.bisect_left(sorted_values, value)
    return idx / max(len(sorted_values) - 1, 1)


def sha1_of(path):
    h = hashlib.sha1()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def win_prob(mu_a, mu_b):
    """Bradley-Terry / ELO 形式：A 队胜率。"""
    return 1.0 / (1.0 + 10 ** ((mu_b - mu_a) / 400.0))


# ----------------------------------------------------------------------
# 1) 玩家
# ----------------------------------------------------------------------
def build_players(rng, n, dataset_version, base_time):
    players = []
    for i in range(1, n + 1):
        true_mmr = trunc_normal(rng, 1500, 300, 600, 2800)
        # 系统观测值：初始有偏差（这正是评分算法要收敛的目标）
        visible = true_mmr + rng.gauss(0, 150)
        account_days = int(min(rng.expovariate(1 / 400) + 1, 1200))
        region = rng.choices(REGIONS, weights=REGION_P, k=1)[0]
        players.append({
            "id": i,
            "game_uid": "U%06d" % i,
            "nickname": "玩家%03d" % i,
            "region": region,
            "level": int(clamp(1 + account_days / 20, 1, 80)),
            "mmr": round(visible, 2),
            "mmr_sigma": round(clamp(350 - account_days * 0.2, 60, 350), 2),
            "account_days": account_days,
            "created_at": (base_time - timedelta(days=account_days)).strftime("%Y-%m-%d %H:%M:%S"),
            "true_mmr": round(true_mmr, 2),
            "dataset_version": dataset_version,
            "matches_played": 0,
            "win_count": 0,
            "report_count_30d": 0,
            "status": 1,
            "cheat_type": None,
        })
    return players


# ----------------------------------------------------------------------
# 2) 作弊标注
# ----------------------------------------------------------------------
def assign_cheats(rng, players, cheat_rate):
    """按比例挑选作弊者，并按 40/40/20 分配三种类型。"""
    n_cheat = int(round(len(players) * cheat_rate))
    pool = players[:]
    rng.shuffle(pool)
    cheaters = pool[:n_cheat]

    # 各类型名额
    n_aimbot = int(round(n_cheat * CHEAT_TYPES[0][1]))
    n_subtle = int(round(n_cheat * CHEAT_TYPES[1][1]))
    types = ["AIMBOT"] * n_aimbot + ["SUBTLE"] * n_subtle
    types += ["ACTOR"] * (n_cheat - len(types))
    rng.shuffle(types)

    for p, t in zip(cheaters, types):
        p["cheat_type"] = t
        # 作弊者通常是"小号/代练"，被举报密度显著更高
        p["report_count_30d"] = rng.randint(3, 12)
    for p in players:
        if p["cheat_type"] is None:
            # 正常玩家偶发被举报
            p["report_count_30d"] = 0 if rng.random() < 0.82 else rng.randint(1, 2)
    return n_cheat


# ----------------------------------------------------------------------
# 3) 对局与明细
# ----------------------------------------------------------------------
def build_matches(rng, players, n_matches, base_time, days=30, per_match=10):
    """
    排队模拟：每次从"当前活跃池"里挑 MMR 接近的 10 人，蛇形分队，
    胜负由 true_mmr 的 Bradley-Terry 决定。
    """
    sorted_true = sorted(p["true_mmr"] for p in players)
    matches = []
    details = []

    window_start = base_time - timedelta(days=days)
    total_slots = days * 24 * 60
    times = sorted(window_start + timedelta(minutes=rng.randrange(total_slots)) for _ in range(n_matches))

    for mi, start_time in enumerate(times, start=1):
        # 1) 选一个实力锚点，再从附近抽 10 人（模拟分段匹配）
        anchor = rng.choice(players)["mmr"]
        candidates = sorted(players, key=lambda p: abs(p["mmr"] - anchor))[:60]
        squad = rng.sample(candidates, k=min(per_match, len(candidates)))
        # 人数不足时补随机玩家
        while len(squad) < per_match:
            extra = rng.choice(players)
            if extra not in squad:
                squad.append(extra)

        # 2) 蛇形分队（按 true_mmr 排序后交替分配，模拟"系统尽量公平"）
        squad_sorted = sorted(squad, key=lambda p: -p["true_mmr"])
        team_a, team_b = [], []
        for idx, p in enumerate(squad_sorted):
            (team_a if idx % 4 in (0, 3) else team_b).append(p)

        mu_a = sum(p["true_mmr"] for p in team_a) / len(team_a)
        mu_b = sum(p["true_mmr"] for p in team_b) / len(team_b)
        p_a = win_prob(mu_a, mu_b)
        a_wins = rng.random() < p_a
        winning_team = 1 if a_wins else 2

        # 3) 质量分：用"系统观测 MMR"计算，模拟真实系统视角
        vis_a = sum(p["mmr"] for p in team_a) / len(team_a)
        vis_b = sum(p["mmr"] for p in team_b) / len(team_b)
        pred = win_prob(vis_a, vis_b)
        quality = round(2 * min(pred, 1 - pred), 4)
        gap = round(abs(vis_a - vis_b), 2)

        duration = int(clamp(rng.gauss(1200, 240), 300, 2400))
        matches.append({
            "id": mi,
            "match_uid": "M%07d" % mi,
            "mode": rng.choice(MODES),
            "start_time": start_time.strftime("%Y-%m-%d %H:%M:%S"),
            "duration_sec": duration,
            "winning_team": winning_team,
            "avg_mmr": round((vis_a + vis_b) / 2, 2),
            "mmr_gap": gap,
            "quality_score": quality,
            "anomaly_flag": 0,
        })

        # 4) 明细
        for team, members in ((1, team_a), (2, team_b)):
            won = (team == winning_team)
            for p in members:
                pct = percentile_of(p["true_mmr"], sorted_true)
                details.append(build_detail(rng, mi, p, pct, team, won, mi))

    return matches, details


def build_detail(rng, match_id, player, pct, team, won, match_seq):
    """
    单局表现：以真实实力分位为基准 + 噪声。
    作弊效果在这里注入（对应 docs/04 §2.1 的 8 维特征）。
    """
    ctype = player["cheat_type"]

    accuracy = clamp(0.28 + 0.30 * pct + (0.04 if won else 0) + rng.gauss(0, 0.05), 0.10, 0.97)
    apm_sd = 30
    apm = clamp(rng.gauss(120 + 120 * pct, apm_sd), 40, 500)
    kills = max(0, int(rng.gauss(4 + 8 * pct, 2.5)))
    deaths = max(0, int(rng.gauss(5 - 2 * pct, 1.8)))
    assists = max(0, int(rng.gauss(6 + 6 * pct, 2.5)))
    damage = max(1000, int(rng.gauss(18000 + 22000 * pct, 4000)))
    gold = max(3000, int(rng.gauss(11000 + 9000 * pct, 2500)))
    event_count = int(clamp(rng.gauss(70, 15), 10, 160))

    if ctype == "AIMBOT":
        # 暴力外挂：命中率跃升、操作极稳定（方差坍缩）、伤害提升
        accuracy = clamp(accuracy + 0.18, 0.10, 0.99)
        apm = clamp(rng.gauss(120 + 120 * pct, apm_sd * 0.35), 40, 600)
        damage = int(damage * 1.25)
        kills = int(kills * 1.3)

    elif ctype == "SUBTLE":
        # 隐蔽微调：只在"关键局"（每 5 局 1 次）发力，其余完全正常
        if match_seq % 5 == 0:
            accuracy = clamp(accuracy + 0.15, 0.10, 0.99)
            kills = int(kills * 1.4)
            assists = int(assists * 1.2)
            damage = int(damage * 1.35)
            apm = clamp(rng.gauss(120 + 120 * pct, apm_sd * 0.5), 40, 600)

    elif ctype == "ACTOR":
        # 演员/消极比赛：高死亡、低输出、低参团（f8 特征指向）
        deaths = int(deaths * 1.6) + 2
        damage = int(damage * 0.5)
        assists = int(assists * 0.4)
        event_count = int(event_count * 0.6)

    # 胜负对 KDA 的轻微影响（赢家数据普遍更好看）
    if won:
        kills = int(kills * 1.15) + 1
        deaths = max(0, int(deaths * 0.85))

    return {
        "match_id": match_id,
        "player_id": player["id"],
        "team": team,
        "role_name": rng.choice(ROLES),
        "hero_id": rng.randint(1, 60),
        "result": 1 if won else 0,
        "kills": kills,
        "deaths": deaths,
        "assists": assists,
        "accuracy": round(accuracy * 100, 2),
        "apm": int(apm),
        "damage": damage,
        "gold": gold,
        "event_count": event_count,
    }


# ----------------------------------------------------------------------
# 4) 经济流水
# ----------------------------------------------------------------------
def build_economy(rng, players, n_tx, base_time, days=30):
    """
    产出/消耗流水：活跃度 ~ Beta(2,5)，场次 ~ Poisson(活跃度×6)，
    掉落 ~ Bernoulli(drop_rate)，购买倾向 ~ LogNormal(0,1)。
    """
    tx = []
    drop_rate = 0.35
    item_value = 420
    for _ in range(n_tx):
        p = rng.choice(players)
        day = rng.randrange(days)
        ts = base_time - timedelta(days=days - day, seconds=rng.randrange(86400))
        r = rng.random()
        if r < 0.45:          # 对局奖励（产出）
            amount = rng.choice([120, 120, 200])
            direction, source = 1, "MATCH"
        elif r < 0.72:        # 掉落（产出）
            if rng.random() > drop_rate:
                continue
            amount = int(item_value * rng.uniform(0.5, 1.6))
            direction, source = 1, "DROP"
        elif r < 0.85:        # 任务（产出）
            amount = 300
            direction, source = 1, "QUEST"
        elif r < 0.97:        # 购买（消耗）
            amount = int(rng.choice([120, 260, 450, 650]) * rng.uniform(0.9, 1.1))
            direction, source = 0, "SHOP"
        else:                 # 手续费（消耗）
            amount = max(1, int(rng.gauss(30, 10)))
            direction, source = 0, "FEE"
        tx.append({
            "player_id": p["id"],
            "tx_time": ts.strftime("%Y-%m-%d %H:%M:%S"),
            "currency": "GOLD",
            "amount": amount,
            "direction": direction,
            "source_type": source,
            "ref_id": None,
        })
    return tx


# ----------------------------------------------------------------------
# 5) 写文件
# ----------------------------------------------------------------------
def write_csv(path, header, rows):
    with open(path, "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(header)
        for r in rows:
            w.writerow(r)
    return len(rows)


def sql_escape(v):
    if v is None:
        return "NULL"
    if isinstance(v, (int, float)):
        return str(v)
    return "'" + str(v).replace("\\", "\\\\").replace("'", "\\'") + "'"


def emit_sql(path, players, matches, details, tx):
    """生成纯 SQL 导入脚本（交付包用：老师机器上没有 Python 也能导）。"""
    with open(path, "w", encoding="utf-8") as f:
        f.write("-- ArenaOps 数据集导入（由 tools/gen_dataset.py 生成）\n")
        f.write("USE arena_ops;\nSET NAMES utf8mb4;\nSET FOREIGN_KEY_CHECKS=0;\n\n")

        def batched(table, cols, rows, batch=500):
            for i in range(0, len(rows), batch):
                chunk = rows[i:i + batch]
                f.write("INSERT IGNORE INTO %s (%s) VALUES\n" % (table, ",".join(cols)))
                vals = []
                for r in chunk:
                    vals.append("(" + ",".join(sql_escape(r.get(c)) for c in cols) + ")")
                f.write(",\n".join(vals) + ";\n")
                f.flush()

        batched("player",
                ["id", "game_uid", "nickname", "region", "level", "mmr", "mmr_sigma",
                 "matches_played", "win_count", "report_count_30d", "status",
                 "last_active_at", "dataset_version", "created_at"], players)
        f.write("\n")
        batched("player_ground_truth",
                ["player_id", "true_mmr", "cheat_type", "cheat_prob", "dataset_version"],
                [{"player_id": p["id"], "true_mmr": p["true_mmr"],
                  "cheat_type": p["cheat_type"],
                  "cheat_prob": 1.0 if p["cheat_type"] else 0.0,
                  "dataset_version": p["dataset_version"]} for p in players])
        f.write("\n")
        batched("game_match",
                ["id", "match_uid", "mode", "start_time", "duration_sec", "winning_team",
                 "avg_mmr", "mmr_gap", "quality_score", "anomaly_flag", "dataset_version"], matches)
        f.write("\n")
        batched("match_player",
                ["match_id", "player_id", "team", "role_name", "hero_id", "result",
                 "kills", "deaths", "assists", "accuracy", "apm", "damage", "gold", "event_count"],
                details, batch=1000)
        f.write("\n")
        batched("economy_tx",
                ["player_id", "tx_time", "currency", "amount", "direction", "source_type", "ref_id"],
                tx, batch=1000)
        f.write("\nSET FOREIGN_KEY_CHECKS=1;\n")


# ----------------------------------------------------------------------
def main():
    ap = argparse.ArgumentParser(description="ArenaOps 数据集生成器")
    ap.add_argument("--seed", type=int, default=20260101)
    ap.add_argument("--players", type=int, default=500)
    ap.add_argument("--matches", type=int, default=5000)
    ap.add_argument("--cheat-rate", type=float, default=0.05)
    ap.add_argument("--economy-tx", type=int, default=100000)
    ap.add_argument("--days", type=int, default=30)
    ap.add_argument("--out", default="sql/data")
    ap.add_argument("--emit-sql", action="store_true")
    args = ap.parse_args()

    out = os.path.abspath(args.out)
    os.makedirs(out, exist_ok=True)

    # 数据集版本：参数指纹，用于实验幂等与"数据换了旧实验标 STALE"
    fingerprint = "%s|%s|%s|%s|%s" % (args.seed, args.players, args.matches,
                                      args.cheat_rate, GENERATOR_VERSION)
    dataset_version = hashlib.sha1(fingerprint.encode()).hexdigest()[:8]

    base_time = datetime(2026, 1, 1, 0, 0, 0)
    rng_players = random.Random(args.seed)
    rng_cheat = random.Random(args.seed + 1)
    rng_match = random.Random(args.seed + 2)
    rng_econ = random.Random(args.seed + 3)

    print("[1/5] 生成玩家 ...", flush=True)
    players = build_players(rng_players, args.players, dataset_version, base_time)
    n_cheat = assign_cheats(rng_cheat, players, args.cheat_rate)
    print("      玩家 %d，作弊样本 %d（AIMBOT/SUBTLE/ACTOR）" % (len(players), n_cheat))

    print("[2/5] 生成对局 ...", flush=True)
    matches, details = build_matches(rng_match, players, args.matches, base_time, args.days)
    # 回填玩家的对局数与胜场（供列表页展示）
    stat = {}
    for d in details:
        s = stat.setdefault(d["player_id"], [0, 0])
        s[0] += 1
        s[1] += d["result"]
    last_seen = {}
    for d in details:
        mid = d["match_id"]
        t = matches[mid - 1]["start_time"]
        if d["player_id"] not in last_seen or t > last_seen[d["player_id"]]:
            last_seen[d["player_id"]] = t
    for p in players:
        s = stat.get(p["id"], [0, 0])
        p["matches_played"], p["win_count"] = s[0], s[1]
        p["last_active_at"] = last_seen.get(p["id"])
        p["dataset_version"] = dataset_version
    for m in matches:
        m["dataset_version"] = dataset_version
    print("      对局 %d，明细 %d" % (len(matches), len(details)))

    print("[3/5] 生成经济流水 ...", flush=True)
    tx = build_economy(rng_econ, players, args.economy_tx, base_time, args.days)
    print("      流水 %d 条" % len(tx))

    print("[4/5] 写 CSV ...", flush=True)
    files = {}
    files["players.csv"] = write_csv(
        os.path.join(out, "players.csv"),
        ["id", "game_uid", "nickname", "region", "level", "mmr", "mmr_sigma",
         "matches_played", "win_count", "report_count_30d", "status",
         "last_active_at", "dataset_version", "created_at"],
        [[p["id"], p["game_uid"], p["nickname"], p["region"], p["level"], p["mmr"],
          p["mmr_sigma"], p["matches_played"], p["win_count"], p["report_count_30d"],
          p["status"], p["last_active_at"], p["dataset_version"], p["created_at"]]
         for p in players])
    files["ground_truth.csv"] = write_csv(
        os.path.join(out, "ground_truth.csv"),
        ["player_id", "true_mmr", "cheat_type", "cheat_prob", "dataset_version"],
        [[p["id"], p["true_mmr"], p["cheat_type"] or "", 1.0 if p["cheat_type"] else 0.0,
          dataset_version] for p in players])
    files["matches.csv"] = write_csv(
        os.path.join(out, "matches.csv"),
        ["id", "match_uid", "mode", "start_time", "duration_sec", "winning_team",
         "avg_mmr", "mmr_gap", "quality_score", "anomaly_flag", "dataset_version"],
        [[m["id"], m["match_uid"], m["mode"], m["start_time"], m["duration_sec"],
          m["winning_team"], m["avg_mmr"], m["mmr_gap"], m["quality_score"],
          m["anomaly_flag"], m["dataset_version"]] for m in matches])
    files["match_players.csv"] = write_csv(
        os.path.join(out, "match_players.csv"),
        ["match_id", "player_id", "team", "role_name", "hero_id", "result", "kills",
         "deaths", "assists", "accuracy", "apm", "damage", "gold", "event_count"],
        [[d["match_id"], d["player_id"], d["team"], d["role_name"], d["hero_id"],
          d["result"], d["kills"], d["deaths"], d["assists"], d["accuracy"], d["apm"],
          d["damage"], d["gold"], d["event_count"]] for d in details])
    files["economy_tx.csv"] = write_csv(
        os.path.join(out, "economy_tx.csv"),
        ["player_id", "tx_time", "currency", "amount", "direction", "source_type", "ref_id"],
        [[t["player_id"], t["tx_time"], t["currency"], t["amount"], t["direction"],
          t["source_type"], t["ref_id"]] for t in tx])

    if args.emit_sql:
        print("[4/5] 生成 import_data.sql ...", flush=True)
        emit_sql(os.path.join(out, "import_data.sql"), players, matches, details, tx)

    print("[5/5] 写 manifest.json ...", flush=True)
    manifest = {
        "datasetVersion": dataset_version,
        "generatorVersion": GENERATOR_VERSION,
        "seed": args.seed,
        "params": {
            "players": args.players, "matches": args.matches,
            "cheatRate": args.cheat_rate, "economyTx": len(tx), "days": args.days,
        },
        "counts": {
            "players": len(players), "cheaters": n_cheat,
            "matches": len(matches), "matchPlayers": len(details), "economyTx": len(tx),
        },
        "cheatTypeCounts": {t: sum(1 for p in players if p["cheat_type"] == t)
                            for t, _ in CHEAT_TYPES},
        "files": {},
        "createdAt": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
    }
    for name in files:
        p = os.path.join(out, name)
        manifest["files"][name] = {"rows": files[name], "sha1": sha1_of(p),
                                   "bytes": os.path.getsize(p)}
    with open(os.path.join(out, "manifest.json"), "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)

    print("\n完成：datasetVersion = %s" % dataset_version)
    for k, v in manifest["files"].items():
        print("  %-22s %7d 行  %s" % (k, v["rows"], v["sha1"][:12]))
    print("  作弊类型分布：%s" % manifest["cheatTypeCounts"])
    return 0


if __name__ == "__main__":
    sys.exit(main())
