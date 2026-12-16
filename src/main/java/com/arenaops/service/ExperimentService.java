package com.arenaops.service;

import com.arenaops.dto.MatchExperimentDTO;
import com.arenaops.vo.ExperimentVO;
import com.arenaops.vo.RiskRecalibrateVO;
import com.arenaops.vo.RiskStatsVO;

import java.util.List;
import java.util.Map;

public interface ExperimentService {

    /** 跑一次（或一批）匹配实验，返回各组合结果 */
    List<ExperimentVO> runMatchExperiment(MatchExperimentDTO dto);

    /** 实验详情（含指标） */
    ExperimentVO detail(Long id);

    /** 实验列表 */
    List<ExperimentVO> list(String algorithm, String status);

    /** 对照：把若干实验的指标拼成一张表 */
    List<ExperimentVO> compare(String ids);

    /** E2 风控评测：真值标签仅在本服务中装载（混淆矩阵 / 分型召回 / 阈值曲线） */
    RiskStatsVO riskStats(String datasetVersion);

    /** 阈值校准（幂等）：model 为空时同时校准 WEIGHTED 与 LOGISTIC */
    List<RiskRecalibrateVO> recalibrateRisk(String model);

    /** 评测标签分布：AIMBOT/SUBTLE/ACTOR/NORMAL（真值只在本服务中装载） */
    Map<String, Long> cheatTypeStats();

    /** 评测集标签（仅 ANALYST/ADMIN）：playerId / trueMmr / cheatType */
    List<Map<String, Object>> labels();
}
