package com.arenaops.dto;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 一次风控打分的完整结果（用于扫描落库与证据展示）。
 */
@Data
public class RiskScoreResult {

    private String model;
    private double score;
    private boolean flagged;
    private String ruleCode;

    /** 原始特征（key 为 F1~F8） */
    private Map<String, Double> raw = new LinkedHashMap<>();
    /** 归一化特征分（0~100） */
    private Map<String, Double> normalized = new LinkedHashMap<>();
    /** 可解释贡献（加权为加权分，逻辑回归为 logit 贡献） */
    private Map<String, Double> contributions = new LinkedHashMap<>();

    public Map<String, Object> toFeaturePayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("raw", raw);
        payload.put("normalized", normalized);
        payload.put("contributions", contributions);
        return payload;
    }
}
