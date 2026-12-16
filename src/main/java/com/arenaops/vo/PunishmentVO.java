package com.arenaops.vo;

import com.arenaops.entity.Player;
import com.arenaops.entity.Punishment;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.beans.BeanUtils;

@Data
@EqualsAndHashCode(callSuper = true)
public class PunishmentVO extends Punishment {

    private String playerNickname;
    private String playerGameUid;

    public static PunishmentVO from(Punishment p, Player player) {
        PunishmentVO vo = new PunishmentVO();
        BeanUtils.copyProperties(p, vo);
        if (player != null) {
            vo.playerNickname = player.getNickname();
            vo.playerGameUid = player.getGameUid();
        }
        return vo;
    }
}
