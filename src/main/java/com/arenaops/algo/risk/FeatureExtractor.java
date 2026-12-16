package com.arenaops.algo.risk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 8 维风控特征提取（纯算法，不依赖数据库与业务）。
 *
 * 口径必须与 tools/train_risk_model.py 的 compute_raw_features 完全一致：
 *   - 对局按 (start_time, match_id) 升序；最近 20 场为 tail(20)
 *   - f1/f8 用 MMR 200 分桶内的 robust z：0.6745*(x-median)/MAD；MAD=0 时退化为样本标准差
 *   - f2/f5 用全量玩家 robust z（方向取负：越低越可疑）
 *   - f4 = 最近 20 场命中率 top4 均值 - 中位数（百分点）
 *   - f5 在数据集无 match_event 时，用每局关键事件数均值的负 z 作为"事件间隔熵"代理
 *   - f6 = 账号天数（由数据集最新对局日期倒推，避免依赖服务器当前时间）
 */
public final class FeatureExtractor {

    private static final int RECENT = 20;
    private static final double BUCKET_WIDTH = 200.0;
    private static final double MAD_SCALE = 0.6745;

    private FeatureExtractor() {
    }

    public static RiskFeatures extractOneForTest(PlayerBehavior player) {
        // 单个样本没有同组统计意义；仅用于与手算值对照的测试场景
        return extractAll(java.util.Collections.singletonList(player)).get(0);
    }

    /**
     * 对一批玩家（建议整库/整数据集）提取特征：f1/f2/f5/f8 需要群体统计量。
     */
    public static List<RiskFeatures> extractAll(List<PlayerBehavior> players) {
        int n = players.size();
        if (n == 0) {
            return new ArrayList<>();
        }
        Stats[] stats = new Stats[n];
        for (int i = 0; i < n; i++) {
            stats[i] = computeStats(players.get(i));
        }

        double[] accMean = new double[n];
        double[] apmStd = new double[n];
        double[] eventMean = new double[n];
        double[] ratio = new double[n];
        double[] clutch = new double[n];
        for (int i = 0; i < n; i++) {
            accMean[i] = stats[i].accMean;
            apmStd[i] = stats[i].apmStd;
            eventMean[i] = stats[i].eventMean;
            ratio[i] = stats[i].deathDamageRatio;
            clutch[i] = stats[i].clutchLift;
        }

        // f1 / f8：按 MMR 桶做 robust z
        Map<Integer, List<Integer>> buckets = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            buckets.computeIfAbsent(stats[i].bucket, k -> new ArrayList<>()).add(i);
        }
        double[] f1 = new double[n];
        double[] f8 = new double[n];
        for (List<Integer> idxs : buckets.values()) {
            double[] accVals = pick(accMean, idxs);
            double med = median(accVals);
            double mad = mad(accVals, med);
            double[] accZ = robustZ(accVals, med, mad, 1.0);
            double[] ratioVals = pick(ratio, idxs);
            double medR = median(ratioVals);
            double madR = mad(ratioVals, medR);
            double[] ratioZ = robustZ(ratioVals, medR, madR, 1.0);
            for (int j = 0; j < idxs.size(); j++) {
                f1[idxs.get(j)] = accZ[j];
                f8[idxs.get(j)] = ratioZ[j];
            }
        }

        // f2：APM 跨局标准差取负
        double medApm = median(apmStd);
        double madApm = mad(apmStd, medApm);
        double[] f2 = robustZ(apmStd, medApm, madApm, -1.0);
        // f5：关键事件数均值取负（无 match_event 时的熵代理）
        double medEvt = median(eventMean);
        double madEvt = mad(eventMean, medEvt);
        double[] f5 = robustZ(eventMean, medEvt, madEvt, -1.0);
        // f4 的 robust z（用于加权模型归一化；逻辑回归使用原始百分点）
        double medClutch = median(clutch);
        double madClutch = mad(clutch, medClutch);
        double[] f4z = robustZ(clutch, medClutch, madClutch, 1.0);

        List<RiskFeatures> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            Stats s = stats[i];
            RiskFeatures f = new RiskFeatures();
            f.setPlayerId(s.playerId);
            f.setMatches(s.matches);
            f.setHitRateZ(f1[i]);
            f.setStabilityZ(f2[i]);
            f.setWinRateJump(s.winRateJump);
            f.setClutchLift(s.clutchLift);
            f.setClutchLiftZ(f4z[i]);
            f.setEventEntropyZ(f5[i]);
            f.setAccountDays(s.accountDays);
            f.setReportDensity(s.reportDensity);
            f.setEfficiencyZ(f8[i]);
            out.add(f);
        }
        return out;
    }

    private static Stats computeStats(PlayerBehavior p) {
        Stats s = new Stats();
        s.playerId = p.getPlayerId();
        s.bucket = (int) Math.floor(p.getMmr() / BUCKET_WIDTH);
        s.accountDays = p.getAccountDays();
        s.reportCount30d = p.getReportCount30d();
        List<BehaviorMatch> ms = p.getMatches();
        int n = ms.size();
        s.matches = n;
        s.reportDensity = s.reportCount30d / (double) Math.max(n, 1);

        if (n == 0) {
            return s;
        }
        double sumAcc = 0, sumEvent = 0, sumDeath = 0, sumDamage = 0;
        double[] apm = new double[n];
        for (int i = 0; i < n; i++) {
            BehaviorMatch m = ms.get(i);
            sumAcc += m.getAccuracy();
            sumEvent += m.getEventCount();
            sumDeath += m.getDeaths();
            sumDamage += m.getDamage();
            apm[i] = m.getApm();
        }
        s.accMean = sumAcc / n;
        s.apmStd = sampleStd(apm);
        s.eventMean = sumEvent / n;
        s.deathMean = sumDeath / n;
        s.damageMean = sumDamage / n;
        s.deathDamageRatio = s.deathMean / (s.damageMean / 1000.0 + 1.0);

        // 最近 20 场 / 历史场
        int recentStart = Math.max(0, n - RECENT);
        int recentCount = n - recentStart;
        double recentWin = 0;
        double[] recentAcc = new double[recentCount];
        for (int i = recentStart; i < n; i++) {
            BehaviorMatch m = ms.get(i);
            recentWin += m.getResult();
            recentAcc[i - recentStart] = m.getAccuracy();
        }
        recentWin /= recentCount;
        double histWin;
        if (recentStart > 0) {
            double histSum = 0;
            for (int i = 0; i < recentStart; i++) {
                histSum += ms.get(i).getResult();
            }
            histWin = histSum / recentStart;
        } else {
            histWin = recentWin;
        }
        s.recentWin = recentWin;
        s.histWin = histWin;
        s.winRateJump = recentWin - histWin;

        double[] sortedAcc = recentAcc.clone();
        Arrays.sort(sortedAcc);
        double recentMedian = median(sortedAcc);
        int topN = Math.min(4, sortedAcc.length);
        double topSum = 0;
        for (int i = sortedAcc.length - topN; i < sortedAcc.length; i++) {
            topSum += sortedAcc[i];
        }
        double topMean = topSum / topN;
        s.clutchLift = topMean - recentMedian;
        return s;
    }

    private static double[] pick(double[] src, List<Integer> idxs) {
        double[] out = new double[idxs.size()];
        for (int i = 0; i < idxs.size(); i++) {
            out[i] = src[idxs.get(i)];
        }
        return out;
    }

    static double median(double[] values) {
        if (values.length == 0) {
            return 0.0;
        }
        double[] a = values.clone();
        Arrays.sort(a);
        int n = a.length;
        if (n % 2 == 1) {
            return a[n / 2];
        }
        return (a[n / 2 - 1] + a[n / 2]) / 2.0;
    }

    static double mad(double[] values, double med) {
        if (values.length == 0) {
            return 0.0;
        }
        double[] dev = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            dev[i] = Math.abs(values[i] - med);
        }
        return median(dev);
    }

    static double sampleStd(double[] values) {
        int n = values.length;
        if (n < 2) {
            return 0.0;
        }
        double sum = 0;
        for (double v : values) {
            sum += v;
        }
        double mean = sum / n;
        double sq = 0;
        for (double v : values) {
            double d = v - mean;
            sq += d * d;
        }
        return Math.sqrt(sq / (n - 1));
    }

    static double[] robustZ(double[] values, double med, double mad, double sign) {
        double md = mad;
        if (md < 1e-9) {
            md = sampleStd(values);
        }
        if (md < 1e-9) {
            md = 1.0;
        }
        double[] out = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            out[i] = sign * MAD_SCALE * (values[i] - med) / md;
        }
        return out;
    }

    private static final class Stats {
        long playerId;
        int bucket;
        int matches;
        int accountDays;
        int reportCount30d;
        double accMean;
        double apmStd;
        double eventMean;
        double deathMean;
        double damageMean;
        double deathDamageRatio;
        double recentWin;
        double histWin;
        double winRateJump;
        double clutchLift;
        double reportDensity;
    }
}
