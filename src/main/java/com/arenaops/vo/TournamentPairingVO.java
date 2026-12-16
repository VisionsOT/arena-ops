package com.arenaops.vo;

import com.arenaops.entity.Player;
import com.arenaops.entity.TournamentPairing;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.beans.BeanUtils;

@Data
@EqualsAndHashCode(callSuper = true)
public class TournamentPairingVO extends TournamentPairing {

    private String playerAName;
    private String playerBName;

    public static TournamentPairingVO from(TournamentPairing p, Player a, Player b) {
        TournamentPairingVO vo = new TournamentPairingVO();
        BeanUtils.copyProperties(p, vo);
        if (a != null) {
            vo.playerAName = a.getNickname();
        }
        if (b != null) {
            vo.playerBName = b.getNickname();
        }
        return vo;
    }
}
