package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

/**
 * 经济模拟请求。seed 必填（BR-15）；dropRate/sinkScale 为空时取 economy_config 的值。
 */
@Data
public class EconomySimDTO {

    private String name;

    @Min(value = 1, message = "天数至少为 1")
    @Max(value = 365, message = "天数最多 365")
    private Integer days = 30;

    @Min(value = 1, message = "模拟次数至少为 1")
    @Max(value = 5000, message = "模拟次数最多 5000")
    private Integer runs = 1000;

    @NotNull(message = "必须显式指定 seed（可复现性要求）")
    private Long seed;

    @DecimalMin(value = "0.0", message = "dropRate 不能为负")
    @DecimalMax(value = "2.0", message = "dropRate 不能超过 2")
    private Double dropRate;

    @DecimalMin(value = "0.0", message = "sinkScale 不能为负")
    @DecimalMax(value = "3.0", message = "sinkScale 不能超过 3")
    private Double sinkScale;
}
