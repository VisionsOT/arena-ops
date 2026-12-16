package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

@Data
public class ConfigUpdateDTO {

    @NotNull(message = "配置值不能为空")
    private BigDecimal value;
}
