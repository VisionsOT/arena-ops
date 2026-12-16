package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * 举报/申诉工单创建。PLAYER 角色忽略 playerId（取绑定玩家），申诉必须带处罚 ID。
 */
@Data
public class TicketCreateDTO {

    /** REPORT/APPEAL/OTHER */
    @NotBlank(message = "请选择工单类型")
    private String type;

    @NotBlank(message = "请填写标题")
    @Size(max = 100, message = "标题不能超过 100 字")
    private String title;

    @NotBlank(message = "请填写内容")
    @Size(max = 1000, message = "内容不能超过 1000 字")
    private String content;

    /** 仅管理侧可指定提交玩家 */
    private Long playerId;
    private Long targetPlayerId;
    private Long matchId;
    /** APPEAL 必填 */
    private Long punishmentId;
    private String priority;
}
