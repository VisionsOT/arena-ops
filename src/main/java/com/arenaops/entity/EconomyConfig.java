package com.arenaops.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 经济参数（economy_config）。
 */
@Data
public class EconomyConfig {

    private Long id;
    private String configKey;
    private BigDecimal configValue;
    private String configGroup;
    private String description;
    private Long updatedBy;
    private LocalDateTime updatedAt;
}
