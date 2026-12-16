package com.arenaops.entity;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 实验指标（对应 match_experiment_metric，长表设计便于新增指标不改造表结构）
 */
@Data
public class MatchExperimentMetric {

    private Long id;
    private Long experimentId;
    private String metricName;
    private BigDecimal metricValue;
    private String extraJson;
}
