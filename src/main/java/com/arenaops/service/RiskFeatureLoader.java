package com.arenaops.service;

import com.arenaops.algo.risk.BehaviorMatch;
import com.arenaops.algo.risk.FeatureExtractor;
import com.arenaops.algo.risk.PlayerBehavior;
import com.arenaops.algo.risk.RiskFeatures;
import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.dto.RiskDataset;
import com.arenaops.dto.RiskMatchRow;
import com.arenaops.entity.Player;
import com.arenaops.mapper.RiskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 风控特征装载器：只读取 player / game_match / match_player 观测数据，
 * 不访问 player_ground_truth（真值只允许 ExperimentService 在评测时装载）。
 */
@Component
@RequiredArgsConstructor
public class RiskFeatureLoader {

    private final RiskMapper riskMapper;

    public RiskDataset load(String datasetVersion) {
        String version = datasetVersion == null || datasetVersion.trim().isEmpty()
                ? riskMapper.findLatestDatasetVersion() : datasetVersion.trim();
        if (version == null) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "没有可用对局数据，请先导入数据集");
        }
        List<Player> players = riskMapper.findPlayers(version);
        if (players.isEmpty()) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "数据集下没有玩家：" + version);
        }
        LocalDateTime latest = riskMapper.findLatestMatchTime(version);
        if (latest == null) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "数据集下没有对局：" + version);
        }
        LocalDate refDate = latest.toLocalDate();
        List<RiskMatchRow> rows = riskMapper.findMatchRows(version);

        Map<Long, List<BehaviorMatch>> byPlayer = new HashMap<>();
        for (RiskMatchRow row : rows) {
            BehaviorMatch m = new BehaviorMatch(
                    row.getResult() == null ? 0 : row.getResult(),
                    row.getAccuracy() == null ? 0.0 : row.getAccuracy().doubleValue(),
                    row.getApm() == null ? 0.0 : row.getApm(),
                    row.getEventCount() == null ? 0.0 : row.getEventCount(),
                    row.getDeaths() == null ? 0.0 : row.getDeaths(),
                    row.getDamage() == null ? 0.0 : row.getDamage());
            byPlayer.computeIfAbsent(row.getPlayerId(), k -> new ArrayList<>()).add(m);
        }

        List<PlayerBehavior> behaviors = new ArrayList<>(players.size());
        for (Player p : players) {
            int accountDays = 1;
            if (p.getCreatedAt() != null) {
                long days = ChronoUnit.DAYS.between(p.getCreatedAt().toLocalDate(), refDate);
                accountDays = (int) Math.max(1L, days);
            }
            behaviors.add(new PlayerBehavior(
                    p.getId(),
                    p.getMmr() == null ? 1500.0 : p.getMmr().doubleValue(),
                    accountDays,
                    p.getReportCount30d() == null ? 0 : p.getReportCount30d(),
                    byPlayer.getOrDefault(p.getId(), new ArrayList<>())));
        }
        List<RiskFeatures> features = FeatureExtractor.extractAll(behaviors);

        RiskDataset dataset = new RiskDataset();
        dataset.setDatasetVersion(version);
        dataset.setPlayers(players);
        dataset.setFeatures(features);
        for (Player p : players) {
            dataset.getPlayerMap().put(p.getId(), p);
        }
        return dataset;
    }
}
