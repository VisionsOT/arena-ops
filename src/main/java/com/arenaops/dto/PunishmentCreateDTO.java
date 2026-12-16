package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

/**
 * 直接创建处罚（运营/管理员）：BAN 需给封禁天数（1/3/7/30 或 0=永久）。
 */
@Data
public class PunishmentCreateDTO {

    @NotNull(message = "请选择玩家")
    private Long playerId;

    @NotBlank(message = "请选择处罚类型")
    private String type;

    @NotBlank(message = "请填写处罚理由")
    @Size(max = 200, message = "处罚理由不能超过 200 字")
    private String reason;

    private Integer days;
}
