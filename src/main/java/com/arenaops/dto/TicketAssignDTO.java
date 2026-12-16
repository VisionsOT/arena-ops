package com.arenaops.dto;

import lombok.Data;

@Data
public class TicketAssignDTO {

    /** 为空则分配给当前操作人 */
    private Long assigneeId;
}
