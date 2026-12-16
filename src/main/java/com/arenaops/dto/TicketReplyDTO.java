package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.Size;

@Data
public class TicketReplyDTO {

    @Size(max = 500, message = "回复不能超过 500 字")
    private String reply;
}
