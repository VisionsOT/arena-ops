package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.NotEmpty;
import java.math.BigDecimal;
import java.util.Map;

/**
 * 经济参数批量更新：{ "values": { "income.match_base": 130 } }。
 */
@Data
public class EconomyConfigUpdateDTO {

    @NotEmpty(message = "请至少提交一个参数")
    private Map<String, BigDecimal> values;
}
