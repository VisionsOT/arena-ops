package com.arenaops.vo;

import com.arenaops.entity.GameMatch;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 对局详情：主表信息 + 参与者明细。
 */
@Data
public class MatchDetailVO {

    private GameMatch match;
    private List<MatchPlayerVO> players = new ArrayList<>();
}
