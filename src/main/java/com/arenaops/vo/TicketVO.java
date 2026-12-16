package com.arenaops.vo;

import com.arenaops.entity.Player;
import com.arenaops.entity.Ticket;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.beans.BeanUtils;

@Data
@EqualsAndHashCode(callSuper = true)
public class TicketVO extends Ticket {

    private String playerNickname;
    private String targetPlayerNickname;

    public static TicketVO from(Ticket t, Player player, Player target) {
        TicketVO vo = new TicketVO();
        BeanUtils.copyProperties(t, vo);
        if (player != null) {
            vo.playerNickname = player.getNickname();
        }
        if (target != null) {
            vo.targetPlayerNickname = target.getNickname();
        }
        return vo;
    }
}
