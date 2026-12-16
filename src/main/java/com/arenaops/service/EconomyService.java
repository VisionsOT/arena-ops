package com.arenaops.service;

import com.arenaops.common.PageResult;
import com.arenaops.dto.EconomySimDTO;
import com.arenaops.entity.EconomyConfig;
import com.arenaops.entity.EconomySimDaily;
import com.arenaops.entity.EconomySimRun;
import com.arenaops.vo.EconomyRunDetailVO;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 经济模拟业务：参数配置 → 蒙特卡洛 → 结果查询/对照。
 */
public interface EconomyService {

    List<EconomyConfig> configs();

    void updateConfigs(Map<String, BigDecimal> values);

    EconomyRunDetailVO simulate(EconomySimDTO dto);

    PageResult<EconomySimRun> runs(int page, int size);

    EconomyRunDetailVO runDetail(Long id);

    List<EconomySimDaily> daily(Long id);

    List<EconomyRunDetailVO> compare(String ids);
}
