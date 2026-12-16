package com.arenaops.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 风险扫描请求：datasetVersion 可空（取最新），model 为 RULE/WEIGHTED/LOGISTIC。
 */
@Data
public class RiskScanDTO {

    private String datasetVersion;
    private String model = "WEIGHTED";
    /** 可选：覆盖阈值（0~100） */
    private BigDecimal threshold;
}
