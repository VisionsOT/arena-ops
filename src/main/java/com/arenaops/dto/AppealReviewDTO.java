package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * 申诉二次复核：REVOKE（撤销处罚）或 MAINTAIN（维持原处罚）。
 */
@Data
public class AppealReviewDTO {

    @NotBlank(message = "请选择复核结论")
    private String decision;

    @NotBlank(message = "请填写复核理由")
    @Size(min = 10, max = 500, message = "复核理由需 10~500 字")
    private String reason;
}
