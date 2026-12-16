package com.arenaops.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 风控规则字典（risk_rule）。
 * 除 F1~F8 特征规则外，包含 THRESHOLD_WEIGHTED / THRESHOLD_LOGISTIC 两行全局阈值配置。
 */
@Data
public class RiskRule {

    private Long id;
    private String ruleCode;
    private String featureName;
    private BigDecimal weight;
    private BigDecimal threshold;
    private Integer scoreCap;
    private Integer enabled;
    private String description;
    private Long updatedBy;
    private LocalDateTime updatedAt;
}
