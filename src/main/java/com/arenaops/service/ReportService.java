package com.arenaops.service;

import com.arenaops.common.Constants;
import com.arenaops.common.UserContext;
import com.arenaops.entity.EconomySimRun;
import com.arenaops.mapper.EconomySimRunMapper;
import com.arenaops.mapper.GameMatchMapper;
import com.arenaops.mapper.NotificationMapper;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.mapper.ReportMapper;
import com.arenaops.mapper.RiskTaskMapper;
import com.arenaops.vo.DashboardVO;
import com.arenaops.vo.ExperimentVO;
import com.arenaops.vo.PlayerVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 报表与仪表盘：预聚合查询，不在页面做全表统计。
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportMapper reportMapper;
    private final PlayerMapper playerMapper;
    private final GameMatchMapper gameMatchMapper;
    private final RiskTaskMapper riskTaskMapper;
    private final NotificationMapper notificationMapper;
    private final EconomySimRunMapper economySimRunMapper;
    private final ExperimentService experimentService;
    private final AuthService authService;
    private final PlayerService playerService;
    private final PunishmentService punishmentService;

    public DashboardVO dashboardSummary() {
        DashboardVO vo = new DashboardVO();
        String role = UserContext.role();
        vo.setRole(role);
        Long userId = UserContext.userId();
        if (Constants.ROLE_PLAYER.equals(role)) {
            com.arenaops.vo.UserVO user = authService.current();
            Long playerId = user.getPlayerId();
            long unread = notificationMapper.countUnread(userId);
            vo.getCards().put("unreadNotifications", unread);
            if (playerId != null) {
                PlayerVO p = playerService.detail(playerId);
                vo.setPlayer(p);
                vo.getPunishments().addAll(punishmentService.listByPlayer(playerId));
                vo.getCards().put("mmr", p.getMmr());
                vo.getCards().put("matchesPlayed", p.getMatchesPlayed());
                vo.getCards().put("winRate", p.getWinRate());
                long active = punishmentService.listByPlayer(playerId).stream()
                        .filter(x -> "ACTIVE".equals(x.getStatus())).count();
                vo.getCards().put("activePunishments", active);
            }
            return vo;
        }
        vo.getCards().put("playerCount", playerMapper.countAll());
        vo.getCards().put("bannedCount", reportMapper.countBannedPlayers());
        vo.getCards().put("matchCount", gameMatchMapper.countAll());
        vo.getCards().put("pendingRisk", riskTaskMapper.countByStatus("PENDING"));
        vo.getCards().put("activePunishments", reportMapper.countActivePunishments());
        vo.getCards().put("openTickets", reportMapper.countOpenTickets());
        vo.getCards().put("experiments", reportMapper.countExperiments());
        vo.getCards().put("economyRuns", reportMapper.countEconomyRuns());
        vo.getCards().put("unreadNotifications", notificationMapper.countUnread(userId));
        vo.setQualityTrend(reportMapper.matchQualityTrend(30));
        vo.setBanTrend(reportMapper.banTrend(30));
        vo.setCheatTypes(experimentService.cheatTypeStats());
        List<ExperimentVO> experiments = experimentService.list(null, "SUCCESS");
        if (!experiments.isEmpty()) {
            vo.setLatestExperiment(experiments.get(0));
        }
        EconomySimRun latestEconomy = economySimRunMapper.findLatest();
        vo.setLatestEconomyRun(latestEconomy);
        return vo;
    }

    public List<Map<String, Object>> matchQualityTrend(int days) {
        return reportMapper.matchQualityTrend(clampDays(days));
    }

    public List<Map<String, Object>> banTrend(int days) {
        return reportMapper.banTrend(clampDays(days));
    }

    public Map<String, Long> cheatTypeStats() {
        return experimentService.cheatTypeStats();
    }

    private int clampDays(int days) {
        return Math.min(Math.max(days, 1), 365);
    }
}
