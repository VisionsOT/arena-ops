package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Data
public class PunishmentRevokeDTO {

    @NotBlank(message = "请填写撤销理由")
    @Size(max = 255, message = "撤销理由不能超过 255 字")
    private String reason;
}
