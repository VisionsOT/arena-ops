package com.arenaops.service.impl;

import com.arenaops.common.BusinessException;
import com.arenaops.common.Constants;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.PageResult;
import com.arenaops.common.UserContext;
import com.arenaops.dto.BanDTO;
import com.arenaops.dto.StatusDTO;
import com.arenaops.entity.GameMatch;
import com.arenaops.entity.MatchPlayer;
import com.arenaops.entity.Player;
import com.arenaops.mapper.GameMatchMapper;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.service.PlayerService;
import com.arenaops.vo.PlayerMatchVO;
import com.arenaops.vo.PlayerVO;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 玩家管理业务实现。
 * 注意：只读取 player 观测值，绝不访问 player_ground_truth。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlayerServiceImpl implements PlayerService {

    /** 排序字段白名单（防 SQL 注入，BR-19） */
    private static final Map<String, String> SORT_COLUMNS = new HashMap<>();

    static {
        SORT_COLUMNS.put("mmr", "mmr");
        SORT_COLUMNS.put("mmrSigma", "mmr_sigma");
        SORT_COLUMNS.put("level", "level");
        SORT_COLUMNS.put("matchesPlayed", "matches_played");
        SORT_COLUMNS.put("winCount", "win_count");
        SORT_COLUMNS.put("reportCount30d", "report_count_30d");
        SORT_COLUMNS.put("lastActiveAt", "last_active_at");
        SORT_COLUMNS.put("createdAt", "created_at");
        SORT_COLUMNS.put("id", "id");
    }

    /** BR-12：封禁时长枚举 1/3/7/30 天，0 表示永久 */
    private static final Set<Integer> BAN_DAYS = new HashSet<>(Arrays.asList(0, 1, 3, 7, 30));

    private final PlayerMapper playerMapper;
    private final GameMatchMapper gameMatchMapper;

    @Override
    public PageResult<PlayerVO> page(String keyword, String region, Integer status,
                                     Integer minMmr, Integer maxMmr,
                                     String sort, String order, int page, int size) {
        int pageNum = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), Constants.MAX_PAGE_SIZE);
        String orderBy = resolveOrderBy(sort, order);
        Page<Player> p = PageHelper.startPage(pageNum, pageSize);
        if (orderBy != null) {
            p.setOrderBy(orderBy);
        }
        List<Player> rows = playerMapper.page(trim(keyword), trim(region), status, minMmr, maxMmr);
        PageInfo<Player> info = new PageInfo<>(rows);
        List<PlayerVO> vos = new ArrayList<>(info.getList().size());
        for (Player player : info.getList()) {
            vos.add(PlayerVO.from(player));
        }
        return PageResult.of(vos, info.getTotal(), pageNum, pageSize);
    }

    @Override
    public PlayerVO detail(Long id) {
        Player player = requirePlayer(id);
        PlayerVO vo = PlayerVO.from(player);
        vo.setRecentMatches(loadMatches(id, 10));
        return vo;
    }

    @Override
    public List<PlayerMatchVO> matches(Long id, int limit) {
        requirePlayer(id);
        return loadMatches(id, Math.min(Math.max(limit, 1), Constants.MAX_PAGE_SIZE));
    }

    private List<PlayerMatchVO> loadMatches(Long playerId, int limit) {
        List<MatchPlayer> rows = gameMatchMapper.findRecentByPlayer(playerId, limit);
        List<PlayerMatchVO> result = new ArrayList<>(rows.size());
        for (MatchPlayer mp : rows) {
            GameMatch match = gameMatchMapper.findById(mp.getMatchId());
            result.add(PlayerMatchVO.of(mp, match));
        }
        return result;
    }

    @Override
    @Transactional
    public void updateStatus(Long id, StatusDTO dto) {
        requirePlayer(id);
        if (dto.getStatus() == Constants.STATUS_ENABLED) {
            playerMapper.updateStatus(id, Constants.STATUS_ENABLED, null);
            return;
        }
        LocalDateTime bannedUntil = dto.getBannedUntil();
        if (bannedUntil == null) {
            requireAdmin("永久封禁需要 ADMIN 操作");
        } else if (!bannedUntil.isAfter(LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "封禁到期时间必须晚于当前时间");
        }
        playerMapper.updateStatus(id, Constants.STATUS_DISABLED, bannedUntil);
    }

    @Override
    @Transactional
    public void ban(Long id, BanDTO dto) {
        requirePlayer(id);
        if (dto == null || dto.getDays() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请选择封禁时长");
        }
        int days = dto.getDays();
        if (!BAN_DAYS.contains(days)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "封禁时长只能是 1/3/7/30 天或永久");
        }
        LocalDateTime bannedUntil = null;
        if (days == 0) {
            requireAdmin("永久封禁需要 ADMIN 操作");
        } else {
            bannedUntil = LocalDateTime.now().plusDays(days);
        }
        playerMapper.updateStatus(id, Constants.STATUS_DISABLED, bannedUntil);
        log.info("玩家封禁 playerId={} days={} bannedUntil={} reason={}",
                id, days, bannedUntil, dto.getReason());
    }

    @Override
    @Transactional
    public void unban(Long id) {
        requirePlayer(id);
        playerMapper.updateStatus(id, Constants.STATUS_ENABLED, null);
        log.info("玩家解封 playerId={}", id);
    }

    private Player requirePlayer(Long id) {
        Player player = playerMapper.findById(id);
        if (player == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        }
        return player;
    }

    private void requireAdmin(String message) {
        if (!Constants.ROLE_ADMIN.equals(UserContext.role())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, message);
        }
    }

    /**
     * 把前端排序参数翻译成白名单 SQL；非法字段直接拒绝。
     */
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
        return column + " " + dir + ", id ASC";
    }

    private String trim(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
