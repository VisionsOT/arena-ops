package com.arenaops.vo;

import com.arenaops.entity.Player;
import com.arenaops.entity.RiskTask;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.beans.BeanUtils;

/**
 * 风险任务视图：任务字段 + 玩家昵称/游戏 ID。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RiskTaskVO extends RiskTask {

    private String playerNickname;
    private String playerGameUid;

    public static RiskTaskVO from(RiskTask t, Player p) {
        RiskTaskVO vo = new RiskTaskVO();
        BeanUtils.copyProperties(t, vo);
        if (p != null) {
            vo.playerNickname = p.getNickname();
            vo.playerGameUid = p.getGameUid();
        }
        return vo;
    }
}
