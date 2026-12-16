package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * 风险任务复核确认：理由 ≥10 字（BR-11），同时指定处罚类型与封禁时长。
 */
@Data
public class ConfirmRiskDTO {

    @NotBlank(message = "请填写复核理由")
    @Size(min = 10, max = 200, message = "复核理由需 10~200 字")
    private String reason;

    /** BAN/WARN/CREDIT，默认 BAN */
    private String type = "BAN";

    /** BAN 时的封禁天数：1/3/7/30，0 或空表示永久（仅 ADMIN） */
    private Integer days = 7;
}
