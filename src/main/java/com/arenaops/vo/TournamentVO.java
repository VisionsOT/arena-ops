package com.arenaops.vo;

import com.arenaops.entity.Tournament;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.beans.BeanUtils;

@Data
@EqualsAndHashCode(callSuper = true)
public class TournamentVO extends Tournament {

    private int currentRound;
    private int participantCount;

    public static TournamentVO from(Tournament t, int currentRound, int participantCount) {
        TournamentVO vo = new TournamentVO();
        BeanUtils.copyProperties(t, vo);
        vo.currentRound = currentRound;
        vo.participantCount = participantCount;
        return vo;
    }
}
