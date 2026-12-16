package com.arenaops.service.impl;

import com.arenaops.common.BusinessException;
import com.arenaops.common.Constants;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.PageResult;
import com.arenaops.entity.GameMatch;
import com.arenaops.entity.MatchPlayer;
import com.arenaops.entity.Player;
import com.arenaops.mapper.GameMatchMapper;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.service.MatchService;
import com.arenaops.vo.MatchDetailVO;
import com.arenaops.vo.MatchPlayerVO;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 对局查询业务实现。
 */
@Service
@RequiredArgsConstructor
public class MatchServiceImpl implements MatchService {

    /** 排序字段白名单（防 SQL 注入，BR-19） */
    private static final Map<String, String> SORT_COLUMNS = new HashMap<>();

    static {
        SORT_COLUMNS.put("startTime", "start_time");
        SORT_COLUMNS.put("qualityScore", "quality_score");
        SORT_COLUMNS.put("mmrGap", "mmr_gap");
        SORT_COLUMNS.put("avgMmr", "avg_mmr");
        SORT_COLUMNS.put("durationSec", "duration_sec");
        SORT_COLUMNS.put("id", "id");
    }

    private final GameMatchMapper gameMatchMapper;
    private final PlayerMapper playerMapper;

    @Override
    public PageResult<GameMatch> page(String mode, LocalDateTime from, LocalDateTime to,
                                      Integer anomaly, BigDecimal minQuality,
                                      String sort, String order, int page, int size) {
        int pageNum = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), Constants.MAX_PAGE_SIZE);
        String orderBy = resolveOrderBy(sort, order);
        Page<GameMatch> p = PageHelper.startPage(pageNum, pageSize);
        if (orderBy != null) {
            p.setOrderBy(orderBy);
        }
        List<GameMatch> rows = gameMatchMapper.page(trim(mode), from, to, anomaly, minQuality);
        PageInfo<GameMatch> info = new PageInfo<>(rows);
        return PageResult.of(info.getList(), info.getTotal(), pageNum, pageSize);
    }

    @Override
    public MatchDetailVO detail(Long id) {
        GameMatch match = gameMatchMapper.findById(id);
        if (match == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "对局不存在");
        }
        MatchDetailVO vo = new MatchDetailVO();
        vo.setMatch(match);
        List<MatchPlayer> rows = gameMatchMapper.findPlayers(id);
        List<MatchPlayerVO> players = new ArrayList<>(rows.size());
        for (MatchPlayer mp : rows) {
            Player player = playerMapper.findById(mp.getPlayerId());
            players.add(MatchPlayerVO.of(mp, player));
        }
        vo.setPlayers(players);
        return vo;
    }

    @Override
    public PageResult<GameMatch> anomalous(int page, int size) {
        return page(null, null, null, 1, null, null, null, page, size);
    }

    private String resolveOrderBy(String sort, String order) {
        String s = trim(sort);
        if (s == null) {
            return null;
        }
        String column = SORT_COLUMNS.get(s);
        if (column == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的排序字段：" + sort);
        }
        String dir = "asc".equalsIgnoreCase(trim(order)) ? "ASC" : "DESC";
        return column + " " + dir + ", id DESC";
    }

    private String trim(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
