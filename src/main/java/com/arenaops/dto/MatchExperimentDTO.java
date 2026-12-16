package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import java.util.List;

/**
 * 匹配实验跑批请求
 */
@Data
public class MatchExperimentDTO {

    /** 算法：RANDOM / ELO / GLICKO / TRUESKILL / HYBRID；传 ALL 表示四种全跑 */
    @NotBlank(message = "请选择算法")
    private String algorithm;

    /** 分队策略：SNAKE / ENUM_OPT */
    private String teamSplit = "ENUM_OPT";

    /** 对局场次 */
    @Min(value = 50, message = "至少 50 场")
    @Max(value = 50000, message = "最多 50000 场")
    private Integer matches = 2000;

    /** 随机种子（决定可复现性） */
    private Long seed = 20260101L;

    /** HYBRID 的探索率 ε（0=纯利用，1=纯随机） */
    @DecimalMin(value = "0.0", message = "ε 不能小于 0")
    @DecimalMax(value = "1.0", message = "ε 不能大于 1")
    private Double epsilon = 0.1;

    /** 数据集版本，为空则取表中最新 */
    private String datasetVersion;

    /** 已存在同参数实验时是否强制重跑 */
    private Boolean force = false;

    /** 批量对照：一次提交多个组合，例如 ["RANDOM:ENUM_OPT","ELO:SNAKE"] */
    private List<String> combos;
}
