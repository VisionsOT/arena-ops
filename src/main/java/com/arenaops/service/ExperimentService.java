package com.arenaops.service;

import com.arenaops.dto.MatchExperimentDTO;
import com.arenaops.vo.ExperimentVO;

import java.util.List;

public interface ExperimentService {

    /** 跑一次（或一批）匹配实验，返回各组合结果 */
    List<ExperimentVO> runMatchExperiment(MatchExperimentDTO dto);

    /** 实验详情（含指标） */
    ExperimentVO detail(Long id);

    /** 实验列表 */
    List<ExperimentVO> list(String algorithm, String status);

    /** 对照：把若干实验的指标拼成一张表 */
    List<ExperimentVO> compare(String ids);
}
