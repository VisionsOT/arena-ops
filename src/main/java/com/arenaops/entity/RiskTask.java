package com.arenaops.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 风险任务（risk_task）。
 */
@Data
public class RiskTask {

    private Long id;
    private Long playerId;
    private String ruleCode;
    private BigDecimal score;
    private String modelType;
    private String featuresJson;
    private String evidenceJson;
    private String status;
    private Long handledBy;
    private LocalDateTime handledAt;
    private String handleReason;
    private Long punishmentId;
    private String datasetVersion;
    private LocalDateTime createdAt;
}
