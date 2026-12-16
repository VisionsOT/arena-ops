package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import java.time.LocalDateTime;

/**
 * 玩家状态变更请求：1 正常 / 0 封禁。
 * 封禁时可指定 bannedUntil；不指定且 status=0 视为永久封禁，需要 ADMIN。
 */
@Data
public class StatusDTO {

    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态只能是 0 或 1")
    @Max(value = 1, message = "状态只能是 0 或 1")
    private Integer status;

    /** 封禁到期时间，空表示永久 */
    private LocalDateTime bannedUntil;
}
