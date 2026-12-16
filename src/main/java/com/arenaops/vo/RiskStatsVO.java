package com.arenaops.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * E2 风控评测结果（由 ExperimentService 装载真值标签计算）。
 */
@Data
public class RiskStatsVO {

    private String datasetVersion;
    private int total;
    private int positive;
    private int negative;
    private int manualConfirmed;
    private int manualRejected;
    /** 本次评测实际采用的人工标注玩家数（同一玩家取最新结论，覆盖真值标签） */
    private int manualLabels;
    private List<ModelStat> models = new ArrayList<>();

    @Data
    public static class ModelStat {
        private String model;
        private double threshold;
        private Confusion confusion;
        /** 各作弊类型的召回率：AIMBOT/SUBTLE/ACTOR */
        private Map<String, Double> typeRecall = new LinkedHashMap<>();
        /** 阈值-F1 曲线（阈值 30~90 步长 5） */
        private List<ThresholdPoint> curve = new ArrayList<>();
        private double auc;
    }

    @Data
    public static class Confusion {
        private int tp;
        private int fp;
        private int fn;
        private int tn;
        private double precision;
        private double recall;
        private double f1;
    }

    @Data
    public static class ThresholdPoint {
        private int threshold;
        private double precision;
        private double recall;
        private double f1;
    }
}
