package com.arenaops.dto;

import com.arenaops.algo.risk.RiskFeatures;
import com.arenaops.entity.Player;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一次风控扫描/评测装载的数据集：玩家观测值 + 特征向量（不含真值标签）。
 */
@Data
public class RiskDataset {

    private String datasetVersion;
    private List<Player> players = new ArrayList<>();
    private List<RiskFeatures> features = new ArrayList<>();
    private Map<Long, Player> playerMap = new LinkedHashMap<>();
}
