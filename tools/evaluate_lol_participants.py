#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
评估真实 LoL 原始数据 participants/stats1/stats2/teamstats 映射到平台
match_player（匿名 participant）的可行性。

数据文件（不提交）：.runtime/external-data/lol/
输出：docs/lol-participant-evaluation.json

用法：
    python tools/evaluate_lol_participants.py
    python tools/evaluate_lol_participants.py --dir .runtime/external-data/lol \
        --out docs/lol-participant-evaluation.json
"""
import argparse
import csv
import json
from array import array
from collections import Counter
from pathlib import Path

FILES = ("matches.csv", "participants.csv", "stats1.csv", "stats2.csv", "teamstats.csv")
STATS_FIELDS = ("win", "kills", "deaths", "assists", "totdmgtochamp", "goldearned")


def ensure(part_match, part_player, stats_state, n):
    if n < len(part_match):
        return
    add = n + 1 - len(part_match)
    part_match.extend(array("I", [0]) * add)
    part_player.extend(bytes(add))
    stats_state.extend(bytes(add))


def ensure_match(match_n, m100_n, m100_wins, m200_n, m200_wins, n):
    if n < len(match_n):
        return
    add = n + 1 - len(match_n)
    match_n.extend(bytes(add))
    m100_n.extend(bytes(add))
    m100_wins.extend(bytes(add))
    m200_n.extend(bytes(add))
    m200_wins.extend(bytes(add))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dir", default=".runtime/external-data/lol")
    ap.add_argument("--out", default="docs/lol-participant-evaluation.json")
    args = ap.parse_args()
    base = Path(args.dir)
    for f in FILES:
        if not (base / f).exists():
            raise SystemExit("缺少真实数据文件：%s" % (base / f))

    # ---------- matches.csv：Kaggle 行 id -> gameid / queueid ----------
    match_queue = {}
    match_gameid = {}
    gameid_set = set()
    match_rows = 0
    matches_min_id = None
    matches_max_id = 0
    with open(base / "matches.csv", encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            match_rows += 1
            mid = int(row["id"])
            gid = row["gameid"].strip()
            queue = int(row["queueid"])
            match_queue[mid] = queue
            match_gameid[mid] = gid
            gameid_set.add(int(gid))
            matches_min_id = mid if matches_min_id is None else min(matches_min_id, mid)
            matches_max_id = max(matches_max_id, mid)

    part_match = array("I", [0])
    part_player = bytearray(1)
    stats_state = bytearray(1)  # 0 无 stats，1 负，2 胜
    match_n = bytearray(matches_max_id + 1)
    m100_n = bytearray(matches_max_id + 1)
    m100_wins = bytearray(matches_max_id + 1)
    m200_n = bytearray(matches_max_id + 1)
    m200_wins = bytearray(matches_max_id + 1)

    # ---------- participants.csv ----------
    participants_rows = 0
    distinct_participants = 0
    max_pid = 0
    match_mask = array("H", [0]) * (matches_max_id + 1)
    duplicate_match_player = 0
    player_counter = Counter()
    role_counter = Counter()
    position_counter = Counter()
    champion_present = 0
    match_participant_count = Counter()
    samples = []
    with open(base / "participants.csv", encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            participants_rows += 1
            pid = int(row["id"])
            mid = int(row["matchid"])
            player = int(row["player"])
            if pid > max_pid:
                max_pid = pid
            ensure(part_match, part_player, stats_state, pid)
            part_match[pid] = mid
            part_player[pid] = player
            if mid >= len(match_mask):
                match_mask.extend(array("H", [0]) * (mid + 1 - len(match_mask)))
                ensure_match(match_n, m100_n, m100_wins, m200_n, m200_wins, mid)
            bit = 1 << (player - 1)
            if match_mask[mid] & bit:
                duplicate_match_player += 1
            else:
                match_mask[mid] |= bit
                match_n[mid] += 1
            player_counter[player] += 1
            role_counter[(row.get("role") or "").strip()] += 1
            position_counter[(row.get("position") or "").strip()] += 1
            if (row.get("championid") or "").strip():
                champion_present += 1
            match_participant_count[mid] += 1
            if len(samples) < 2:
                samples.append({
                    "participant_id": pid,
                    "kaggle_match_id": mid,
                    "player": player,
                    "championid": row.get("championid"),
                    "role": (row.get("role") or "").strip(),
                    "position": (row.get("position") or "").strip(),
                })
    distinct_participants = sum(1 for pid in range(1, max_pid + 1) if part_match[pid] != 0)
    participant_matchids = [mid for mid in range(1, len(match_n)) if match_n[mid] > 0]
    matches_with_participants = len(participant_matchids)
    in_matches = sum(1 for mid in participant_matchids if mid in match_queue)
    in_gameids = sum(1 for mid in participant_matchids if mid in gameid_set)

    # ---------- stats1/stats2 ----------
    stats_rows = 0
    stats_seen = bytearray(1)
    non_empty = Counter()
    sample_stats = {}
    sample_ids = {s["participant_id"] for s in samples}
    for name in ("stats1.csv", "stats2.csv"):
        with open(base / name, encoding="utf-8", newline="") as f:
            for row in csv.DictReader(f):
                stats_rows += 1
                sid = int(row["id"])
                ensure(part_match, part_player, stats_state, sid)
                if len(stats_seen) <= sid:
                    stats_seen.extend(bytes(sid + 1 - len(stats_seen)))
                stats_seen[sid] = 1
                win = (row.get("win") or "").strip()
                if win == "1":
                    stats_state[sid] = 2
                elif win == "0":
                    stats_state[sid] = 1
                for field in STATS_FIELDS:
                    if (row.get(field) or "").strip():
                        non_empty[field] += 1
                if sid in sample_ids and sid not in sample_stats:
                    sample_stats[sid] = {
                        "win": win,
                        "kills": row.get("kills"),
                        "deaths": row.get("deaths"),
                        "assists": row.get("assists"),
                        "damage_totdmgtochamp": row.get("totdmgtochamp"),
                        "gold_goldearned": row.get("goldearned"),
                    }

    # 补充：participants 有但 stats 没有的 id
    missing_stats_ids = []
    for pid in range(1, max_pid + 1):
        if part_match[pid] != 0 and (len(stats_seen) <= pid or not stats_seen[pid]):
            missing_stats_ids.append(pid)

    # ---------- 按队伍统计胜者 ----------
    for pid in range(1, max_pid + 1):
        mid = part_match[pid]
        if mid == 0:
            continue
        if mid >= len(match_n):
            ensure_match(match_n, m100_n, m100_wins, m200_n, m200_wins, mid)
        player = part_player[pid]
        state = stats_state[pid]
        if player <= 5:
            m100_n[mid] += 1
            if state == 2:
                m100_wins[mid] += 1
        else:
            m200_n[mid] += 1
            if state == 2:
                m200_wins[mid] += 1

    complete10 = 0
    derivable = 0
    conflicts = 0
    missing_stats_matches = 0
    team100_wins_all = 0
    team200_wins_all = 0
    q420_derivable = 0
    q420_team100_wins = 0
    q420_team200_wins = 0
    winners_by_match = {}
    for mid in participant_matchids:
        n100 = m100_n[mid]
        n200 = m200_n[mid]
        if match_n[mid] == 10 and n100 == 5 and n200 == 5:
            complete10 += 1
            w100 = m100_wins[mid]
            w200 = m200_wins[mid]
            if w100 in (0, 5) and w200 in (0, 5) and w100 + w200 == 5:
                derivable += 1
                winner = 1 if w100 == 5 else 2
                winners_by_match[mid] = winner
                if winner == 1:
                    team100_wins_all += 1
                else:
                    team200_wins_all += 1
                if match_queue.get(mid) == 420:
                    q420_derivable += 1
                    if winner == 1:
                        q420_team100_wins += 1
                    else:
                        q420_team200_wins += 1
            else:
                conflicts += 1
        if n100 + n200 < 10:
            missing_stats_matches += 1

    # ---------- teamstats ----------
    teamstats_rows = 0
    teamstats_teamids = Counter()
    ts_mask = array("B", [0]) * (matches_max_id + 1)
    with open(base / "teamstats.csv", encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            teamstats_rows += 1
            mid = int(row["matchid"])
            team = int(row["teamid"])
            teamstats_teamids[team] += 1
            if mid >= len(ts_mask):
                ts_mask.extend(bytes(mid + 1 - len(ts_mask)))
            ts_mask[mid] |= 1 if team == 100 else (2 if team == 200 else 4)
    teamstats_both = sum(1 for mid in range(1, len(ts_mask)) if ts_mask[mid] == 3)

    # ---------- 样本映射 ----------
    sample_map = []
    for s in samples:
        pid = s["participant_id"]
        mid = s["kaggle_match_id"]
        st = sample_stats.get(pid, {})
        sample_map.append({
            "participant_id": pid,
            "kaggle_match_id": mid,
            "match_uid(gameid)": match_gameid.get(mid),
            "queueid": match_queue.get(mid),
            "player_slot": s["player"],
            "team": 1 if s["player"] <= 5 else 2,
            "championid": s["championid"],
            "role_name(position)": s["position"],
            "role": s["role"],
            "kills": st.get("kills"),
            "deaths": st.get("deaths"),
            "assists": st.get("assists"),
            "result(win)": st.get("win"),
            "damage(totdmgtochamp)": st.get("damage_totdmgtochamp"),
            "gold(goldearned)": st.get("gold_goldearned"),
        })

    report = {
        "source": {
            "dir": str(base),
            "files": {f: (base / f).stat().st_size for f in FILES},
        },
        "participants": {
            "rows": participants_rows,
            "distinct_participants": distinct_participants,
            "distinct_matches_with_participants": matches_with_participants,
            "duplicate_match_player_pairs": duplicate_match_player,
            "players_per_match": dict(sorted(Counter(match_participant_count.values()).items())),
            "player_slot_counts": dict(sorted(player_counter.items())),
            "position_counts": dict(position_counter.most_common()),
            "role_counts": dict(role_counter.most_common()),
            "champion_present_rows": champion_present,
        },
        "stats": {
            "rows": stats_rows,
            "participants_with_stats": None,
            "participants_missing_stats": len(missing_stats_ids),
            "missing_stats_ids_sample": missing_stats_ids[:10],
            "field_non_empty_rows": dict(non_empty),
        },
        "matches": {
            "rows": match_rows,
            "id_min": matches_min_id,
            "id_max": matches_max_id,
            "participant_matchid_found_in_matches_id": in_matches,
            "participant_matchid_found_in_matches_gameid": in_gameids,
            "matches_without_participants": match_rows - in_matches,
        },
        "winner_derivation": {
            "matches_with_10_participants": complete10,
            "matches_winner_derivable": derivable,
            "matches_with_conflicting_win_flags": conflicts,
            "matches_with_incomplete_participants_or_stats": missing_stats_matches,
            "team100_wins_all": team100_wins_all,
            "team200_wins_all": team200_wins_all,
            "team100_win_rate_all": round(team100_wins_all / derivable, 6) if derivable else None,
            "queue420_matches_derivable": q420_derivable,
            "queue420_team100_wins": q420_team100_wins,
            "queue420_team100_win_rate": round(q420_team100_wins / q420_derivable, 6) if q420_derivable else None,
        },
        "teamstats": {
            "rows": teamstats_rows,
            "teamid_counts": dict(teamstats_teamids),
            "matches_with_both_teams": teamstats_both,
            "has_winner_column": False,
        },
        "mapping": {
            "join": "participants.matchid -> matches.id -> matches.gameid -> game_match.match_uid（需要同时上传/保留 matches.csv 的 id 交叉表）",
            "player": "匿名 participant：无跨局玩家标识，不能填长期 player 表；只能逐局匿名或每次生成一次性玩家",
            "team": "player 1~5 -> team 1（team100），player 6~10 -> team 2（team200）",
            "result": "stats.win（1 胜 / 0 负）",
            "role_name": "participants.position（无 position 时回退 role，NONE 置空）",
            "hero_id": "participants.championid",
            "kills/deaths/assists": "stats.kills / stats.deaths / stats.assists",
            "damage": "stats.totdmgtochamp",
            "gold": "stats.goldearned",
        },
        "samples": sample_map,
        "limitations": [
            "participants.player 只是每局 1~10 的位置编号，没有跨局 summoner/account 标识，无法建立长期玩家实体",
            "participants.matchid 关联的是 Kaggle matches.csv 行 id，不是 gameid（match_uid）；当前 LOL_RAW_MATCH 导入未保留该行 id，匿名映射需同包上传 matches.csv 或持久化 id→gameid 交叉表",
            "stats1/stats2 按 id 关联 participants；stats 共 1,834,517 行，participants 共 1,834,520 行，存在 3 条缺 stats 的 participant",
            "teamstats.csv 没有 winner 字段，winner 只能由 stats.win 按 player 1~5 / 6~10 推导；teamstats 其他字段平台无对应列，本期无法映射",
            "participants.csv（94.9MB）/stats1.csv（313.1MB）/stats2.csv（261.6MB）远超当前管理员上传上限（单文件 20MB），全量映射需要服务端批处理/流式导入，不能走现有 multipart 接口",
            "如果映射 match_player，需要为每局参与者生成匿名 player 记录或单独存放匿名 participant，会污染长期 player 表；建议只用于统计/演示",
        ],
    }
    # participants_with_stats：participants 中能在 stats1/stats2 找到 id 的数量
    report["stats"]["participants_with_stats"] = sum(
        1 for pid in range(1, max_pid + 1)
        if part_match[pid] != 0 and len(stats_seen) > pid and stats_seen[pid]
    )

    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

    print(json.dumps({
        "participants_rows": participants_rows,
        "stats_rows": stats_rows,
        "matches_rows": match_rows,
        "distinct_matches_with_participants": matches_with_participants,
        "in_matches_id": in_matches,
        "in_gameids": in_gameids,
        "matches_without_participants": match_rows - in_matches,
        "missing_stats_participants": len(missing_stats_ids),
        "complete10_matches": complete10,
        "winner_derivable_matches": derivable,
        "winner_conflicts": conflicts,
        "team100_win_rate_all": report["winner_derivation"]["team100_win_rate_all"],
        "queue420_team100_win_rate": report["winner_derivation"]["queue420_team100_win_rate"],
        "teamstats_rows": teamstats_rows,
        "teamstats_matches_both_teams": teamstats_both,
        "out": str(out),
    }, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
