package com.arenaops.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 风控规则更新（ADMIN）：未传字段保持原值。
 */
@Data
public class RiskRuleUpdateDTO {

    private BigDecimal weight;
    private BigDecimal threshold;
    private Integer scoreCap;
    private Integer enabled;
    private String description;
}
