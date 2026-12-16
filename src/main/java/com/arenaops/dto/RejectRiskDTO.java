package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * 风险任务复核驳回：理由 ≥10 字，并回流为人工标注。
 */
@Data
public class RejectRiskDTO {

    @NotBlank(message = "请填写驳回理由")
    @Size(min = 10, max = 200, message = "驳回理由需 10~200 字")
    private String reason;
}
