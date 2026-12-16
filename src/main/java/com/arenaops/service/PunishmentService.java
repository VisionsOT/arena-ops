package com.arenaops.service;

import com.arenaops.common.PageResult;
import com.arenaops.dto.PunishmentCreateDTO;
import com.arenaops.entity.Punishment;
import com.arenaops.vo.PunishmentVO;

import java.util.List;

/**
 * 处罚业务：创建/撤销/查询/到期解除。
 */
public interface PunishmentService {

    /** 创建处罚；riskTaskId 可为空（直接处罚） */
    Punishment create(PunishmentCreateDTO dto, Long riskTaskId);

    void revoke(Long id, String reason);

    PageResult<PunishmentVO> page(Long playerId, String status, String type, int page, int size);

    List<PunishmentVO> listByPlayer(Long playerId);

    PunishmentVO detail(Long id);

    /** 到期自动解除，返回解除条数 */
    int expireOverdue();
}
