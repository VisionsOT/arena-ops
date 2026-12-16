package com.arenaops.service;

import com.arenaops.common.PageResult;
import com.arenaops.dto.ConfirmRiskDTO;
import com.arenaops.dto.RejectRiskDTO;
import com.arenaops.dto.RiskRuleUpdateDTO;
import com.arenaops.dto.RiskScanDTO;
import com.arenaops.entity.RiskRule;
import com.arenaops.vo.RiskScanVO;
import com.arenaops.vo.RiskTaskDetailVO;
import com.arenaops.vo.RiskTaskVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * 风控业务：扫描 → 风险任务 → 人工复核 → 处罚。
 */
public interface RiskService {

    RiskScanVO scan(RiskScanDTO dto);

    PageResult<RiskTaskVO> page(String status, String modelType, BigDecimal minScore,
                                Long playerId, int page, int size);

    RiskTaskDetailVO detail(Long id);

    void confirm(Long id, ConfirmRiskDTO dto);

    void reject(Long id, RejectRiskDTO dto);

    List<RiskRule> rules();

    RiskRule updateRule(Long id, RiskRuleUpdateDTO dto);
}
