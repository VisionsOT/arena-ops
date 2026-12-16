package com.arenaops.entity;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 经济模拟每日结果（economy_sim_daily）。
 */
@Data
public class EconomySimDaily {

    private Long id;
    private Long runId;
    private Integer dayNo;
    private BigDecimal stockP05;
    private BigDecimal stockP50;
    private BigDecimal stockP95;
    private BigDecimal inflow;
    private BigDecimal outflow;
    private BigDecimal gini;
    private BigDecimal p99Share;
}
