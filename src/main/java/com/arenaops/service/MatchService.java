package com.arenaops.service;

import com.arenaops.common.PageResult;
import com.arenaops.entity.GameMatch;
import com.arenaops.entity.MatchEvent;
import com.arenaops.vo.MatchDetailVO;
import com.arenaops.vo.MatchImportResultVO;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 对局查询：分页/详情/异常对局/关键事件/CSV 导入。
 */
public interface MatchService {

    PageResult<GameMatch> page(String mode, LocalDateTime from, LocalDateTime to,
                               Integer anomaly, BigDecimal minQuality,
                               String sort, String order, int page, int size);

    MatchDetailVO detail(Long id);

    PageResult<GameMatch> anomalous(int page, int size);

    List<MatchEvent> events(Long id);

    /** CSV 导入：逐行校验 + match_uid 唯一键幂等（INSERT IGNORE） */
    MatchImportResultVO importCsv(MultipartFile file, String datasetVersion);
}
