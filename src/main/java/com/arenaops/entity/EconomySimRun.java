package com.arenaops.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 经济模拟批次（economy_sim_run）。
 */
@Data
public class EconomySimRun {

    private Long id;
    private String name;
    private Integer days;
    private Integer runs;
    private Long seed;
    private String paramsJson;
    private String paramsHash;
    private BigDecimal dropRate;
    private BigDecimal sinkScale;
    private BigDecimal inflationRate;
    private BigDecimal gini;
    private BigDecimal p99Share;
    private BigDecimal turnover;
    private String warnFlag;
    private String status;
    private Long createdBy;
    private LocalDateTime createdAt;
}
