package com.arenaops.algo.matching;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 匹配实验模拟器（E1）
 * ====================
 * 输入：同一批玩家（当前评分 + 真实技能）、匹配器、分队策略、对局数、随机种子。
 * 过程：模拟排队 → 匹配器挑 10 人 → 分队 → 用真实技能按 Bradley-Terry 掷胜负 →
 *      用估计评分预测胜率并记录质量分 → 赛后更新评分。
 * 输出：质量分、均衡占比、胜率偏离、评分误差等指标。
 *
 * 可复现：同 seed + 同参数 → 结果完全一致（随机来源只有一个 Random）。
 */
public final class MatchSimulator {

    private static final int PER_MATCH = 10;

    private MatchSimulator() {
    }

    public static SimulationResult run(List<SimPlayer> players,
                                       RatingModel model,
                                       Matcher matcher,
                                       TeamDivider.Mode splitMode,
                                       int matchCount,
                                       long seed) {
        return run(players, model, matcher, TeamSplitter.of(splitMode), matchCount, seed);
    }

    /** 允许注入自定义分队策略（游戏专属方法用法）；通用 SNAKE/ENUM_OPT 行为不变 */
    public static SimulationResult run(List<SimPlayer> players,
                                       RatingModel model,
                                       Matcher matcher,
                                       TeamSplitter splitter,
                                       int matchCount,
                                       long seed) {
        long start = System.currentTimeMillis();
        Random rng = new Random(seed);

        // 排队顺序：与 seed 绑定，保证可复现；每局结束后玩家回到队列尾部
        List<SimPlayer> pool = new ArrayList<>(players);
        Collections.shuffle(pool, rng);

        double sumQuality = 0;
        int balanced = 0;
        double sumPredicted = 0;
        int observedAWins = 0;
        double sumGap = 0;
        double sumSelectedGap = 0;
        double sumPoolSd = 0;
        double sumTrueGap = 0;
        int stomp = 0;
        int done = 0;
        Set<Long> participants = new HashSet<>();

        for (int i = 0; i < matchCount; i++) {
            if (pool.size() < PER_MATCH) {
                // 队列不足时补充（真实系统里就是等新玩家进池）
                List<SimPlayer> refill = new ArrayList<>(players);
                Collections.shuffle(refill, rng);
                for (SimPlayer p : refill) {
                    if (pool.size() >= PER_MATCH) {
                        break;
                    }
                    if (!pool.contains(p)) {
                        pool.add(p);
                    }
                }
            }
            List<Rating> chosen = matcher.select(new ArrayList<>(pool), PER_MATCH);
            List<List<Rating>> teams = splitter.split(chosen);
            List<Rating> teamA = teams.get(0);
            List<Rating> teamB = teams.get(1);

            // 1) 预测（用估计评分）
            double pPred = model.expectedWin(teamA, teamB);
            double quality = 2 * Math.min(pPred, 1 - pPred);
            sumQuality += quality;
            if (quality >= 0.9) {
                balanced++;
            }
            sumPredicted += pPred;

            // 2) 真实胜负（用真实技能，Bradley-Terry）
            double trueA = avgTrue(teamA);
            double trueB = avgTrue(teamB);
            double pTrue = 1.0 / (1.0 + Math.pow(10, (trueB - trueA) / 400.0));
            boolean aWins = rng.nextDouble() < pTrue;
            if (aWins) {
                observedAWins++;
            }

            sumGap += Math.abs(RatingModel.avgMu(teamA) - RatingModel.avgMu(teamB));
            sumSelectedGap += gapOf(chosen);
            sumPoolSd += sdOf(chosen);
            double trueGap = Math.abs(trueA - trueB);
            sumTrueGap += trueGap;
            if (trueGap > 150) {
                stomp++;
            }

            // 3) 赛后更新
            model.update(teamA, teamB, aWins);

            for (Rating r : chosen) {
                participants.add(r.getPlayerId());
            }
            // 回到池尾
            for (Rating r : new ArrayList<>(chosen)) {
                pool.remove(r);
            }
            for (Rating r : chosen) {
                pool.add((SimPlayer) r);
            }
            done++;
        }

        // 4) 评分误差（仅评测模式：真实技能可用）
        double absSum = 0, sqSum = 0;
        for (SimPlayer p : players) {
            double diff = p.getMu() - p.getTrueMu();
            absSum += Math.abs(diff);
            sqSum += diff * diff;
        }
        int n = Math.max(players.size(), 1);

        SimulationResult res = new SimulationResult();
        res.setAlgorithm(model.name());
        res.setMatcher(matcher.name());
        res.setTeamSplit(splitter.name());
        res.setMatches(done);
        res.setQualityMean(sumQuality / Math.max(done, 1));
        res.setBalancedPct(100.0 * balanced / Math.max(done, 1));
        res.setWinrateDev(Math.abs((double) observedAWins / Math.max(done, 1) - sumPredicted / Math.max(done, 1)));
        res.setMae(absSum / n);
        res.setRmse(Math.sqrt(sqSum / n));
        res.setAvgMmrGap(sumGap / Math.max(done, 1));
        res.setAvgSelectedGap(sumSelectedGap / Math.max(done, 1));
        res.setPoolSd(sumPoolSd / Math.max(done, 1));
        res.setTrueGapMean(sumTrueGap / Math.max(done, 1));
        res.setStompPct(100.0 * stomp / Math.max(done, 1));
        res.setDistinctPlayers(participants.size());
        res.setDurationMs(System.currentTimeMillis() - start);
        return res;
    }

    private static double avgTrue(List<Rating> team) {
        double sum = 0;
        for (Rating r : team) {
            sum += ((SimPlayer) r).getTrueMu();
        }
        return sum / team.size();
    }

    private static double gapOf(List<Rating> chosen) {
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (Rating r : chosen) {
            min = Math.min(min, r.getMu());
            max = Math.max(max, r.getMu());
        }
        return max - min;
    }

    private static double sdOf(List<Rating> chosen) {
        double mean = chosen.stream().mapToDouble(Rating::getMu).average().orElse(0);
        double var = 0;
        for (Rating r : chosen) {
            double d = r.getMu() - mean;
            var += d * d;
        }
        return Math.sqrt(var / chosen.size());
    }
}
