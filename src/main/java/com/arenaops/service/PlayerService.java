package com.arenaops.service;

import com.arenaops.common.PageResult;
import com.arenaops.dto.BanDTO;
import com.arenaops.dto.StatusDTO;
import com.arenaops.vo.PlayerMatchVO;
import com.arenaops.vo.PlayerVO;

import java.util.List;

/**
 * 玩家管理：列表/详情/封禁解封。
 */
public interface PlayerService {

    PageResult<PlayerVO> page(String keyword, String region, Integer status,
                              Integer minMmr, Integer maxMmr,
                              String sort, String order, int page, int size);

    /** 玩家详情，含最近对局 */
    PlayerVO detail(Long id);

    /** 玩家最近对局（带对局信息） */
    List<PlayerMatchVO> matches(Long id, int limit);

    void updateStatus(Long id, StatusDTO dto);

    void ban(Long id, BanDTO dto);

    void unban(Long id);
}
