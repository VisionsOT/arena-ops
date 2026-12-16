package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * 封禁请求：days 只能是 1/3/7/30，0 或 null 表示永久（永久需 ADMIN）。
 */
@Data
public class BanDTO {

    /** 封禁天数：1/3/7/30；0 或 null 表示永久 */
    private Integer days;

    @NotBlank(message = "请填写封禁理由")
    @Size(max = 200, message = "封禁理由不能超过 200 字")
    private String reason;
}
