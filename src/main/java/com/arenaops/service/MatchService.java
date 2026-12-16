package com.arenaops.service;

import com.arenaops.common.PageResult;
import com.arenaops.entity.GameMatch;
import com.arenaops.vo.MatchDetailVO;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 对局查询：分页/详情/异常对局。
 */
public interface MatchService {

    PageResult<GameMatch> page(String mode, LocalDateTime from, LocalDateTime to,
                               Integer anomaly, BigDecimal minQuality,
                               String sort, String order, int page, int size);

    MatchDetailVO detail(Long id);

    PageResult<GameMatch> anomalous(int page, int size);
}
