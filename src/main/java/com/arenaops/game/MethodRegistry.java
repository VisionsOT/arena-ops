package com.arenaops.game;

import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.entity.Dataset;
import com.arenaops.mapper.DatasetMapper;
import com.arenaops.vo.GameVO;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 方法目录与跨游戏校验。
 * 通用方法由代码注册表统一提供；游戏专属方法由各 GameAdapter 注册。
 */
@Component
public class MethodRegistry {

    public static final String SCOPE_GENERAL = "GENERAL";
    public static final String SCOPE_GAME_SPECIFIC = "GAME_SPECIFIC";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_PLANNED = "PLANNED";
    public static final String GAME_GENERIC = "GENERIC";

    private final List<MethodDescriptor> generalMethods;
    private final Map<String, GameAdapter> adapters;
    private final List<GameAdapter> adapterOrder;
    private final DatasetMapper datasetMapper;

    public MethodRegistry(List<GameAdapter> gameAdapters, DatasetMapper datasetMapper) {
        this.datasetMapper = datasetMapper;
        this.adapterOrder = gameAdapters == null ? Collections.emptyList() : gameAdapters;
        Map<String, GameAdapter> map = new LinkedHashMap<>();
        if (gameAdapters != null) {
            for (GameAdapter adapter : gameAdapters) {
                map.put(adapter.code().toUpperCase(Locale.ROOT), adapter);
            }
        }
        this.adapters = map;
        this.generalMethods = Collections.unmodifiableList(buildGeneralMethods());
    }

    public List<GameVO> games() {
        List<GameVO> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (GameAdapter adapter : adapterOrder) {
            String code = adapter.code().toUpperCase(Locale.ROOT);
            if (!seen.add(code)) {
                continue;
            }
            out.add(gameVO(code, adapter.displayName(), adapter.methods().size()));
        }
        if (!seen.contains(GAME_GENERIC)) {
            out.add(gameVO(GAME_GENERIC, "通用（GENERIC）", 0));
        }
        return out;
    }

    public List<MethodDescriptor> methodsFor(String gameCode) {
        String code = normalizeGame(gameCode);
        if (!GAME_GENERIC.equals(code) && !adapters.containsKey(code)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "不支持的游戏编码：" + gameCode);
        }
        List<MethodDescriptor> out = new ArrayList<>(generalMethods);
        GameAdapter adapter = adapters.get(code);
        if (adapter != null) {
            out.addAll(adapter.methods());
        }
        return out;
    }

    public MethodDescriptor findByCode(String methodCode) {
        if (methodCode == null || methodCode.trim().isEmpty()) {
            return null;
        }
        String code = methodCode.trim().toUpperCase(Locale.ROOT);
        for (MethodDescriptor d : generalMethods) {
            if (d.getCode().equalsIgnoreCase(code)) {
                return d;
            }
        }
        for (GameAdapter adapter : adapterOrder) {
            for (MethodDescriptor d : adapter.methods()) {
                if (d.getCode().equalsIgnoreCase(code)) {
                    return d;
                }
            }
        }
        return null;
    }

    /**
     * 通用方法不限制数据集；游戏专属方法必须 ACTIVE，且 datasetVersion 所属 gameCode 与方法的 gameCode 一致。
     * 未知方法不在本方法内处理（由各业务入口自己校验）。
     */
    public void assertMethodAllowed(String methodCode, String datasetVersion) {
        MethodDescriptor d = findByCode(methodCode);
        if (d == null || !SCOPE_GAME_SPECIFIC.equals(d.getScope())) {
            return;
        }
        if (!STATUS_ACTIVE.equalsIgnoreCase(d.getStatus())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "方法 " + d.getCode() + " 尚未启用（计划中）");
        }
        if (datasetVersion == null || datasetVersion.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "使用游戏专属方法 " + d.getCode() + " 时必须指定 datasetVersion");
        }
        Dataset ds = datasetMapper.findByVersion(datasetVersion.trim());
        if (ds == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "数据集不存在：" + datasetVersion);
        }
        if (!d.getGameCode().equalsIgnoreCase(ds.getGameCode())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "方法 " + d.getCode() + " 仅适用于 " + d.getGameCode() + " 数据集，当前数据集 "
                            + ds.getDatasetVersion() + " 的游戏为 " + ds.getGameCode());
        }
    }

    private GameVO gameVO(String code, String name, int specificCount) {
        GameVO vo = new GameVO();
        vo.setCode(code);
        vo.setName(name);
        vo.setStatus("ACTIVE");
        vo.setGeneralMethodCount(generalMethods.size());
        vo.setGameSpecificMethodCount(specificCount);
        vo.setMethodCount(generalMethods.size() + specificCount);
        return vo;
    }

    private String normalizeGame(String gameCode) {
        String code = gameCode == null ? "" : gameCode.trim().toUpperCase(Locale.ROOT);
        if (code.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "游戏编码不能为空");
        }
        return code;
    }

    private List<MethodDescriptor> buildGeneralMethods() {
        List<MethodDescriptor> list = new ArrayList<>();
        // 匹配算法
        list.add(desc("RANDOM", "随机匹配基线", "MATCHING", "随机选人 + 枚举分队，作为 E1 基线",
                Arrays.asList("matches", "seed")));
        list.add(desc("ELO", "ELO 最近邻匹配", "MATCHING", "按 MMR 最近邻选人，通用匹配基线",
                Arrays.asList("matches", "seed")));
        list.add(desc("GLICKO", "Glicko 最近邻匹配", "MATCHING", "带评分不确定度的最近邻匹配",
                Arrays.asList("matches", "seed")));
        list.add(desc("TRUESKILL", "TrueSkill 最近邻匹配", "MATCHING", "TrueSkill 评分 + 队伍平均简化版",
                Arrays.asList("matches", "seed")));
        list.add(desc("HYBRID", "ELO + ε-greedy 探索", "MATCHING", "以 ε 概率随机探索，其余按 ELO 匹配",
                Arrays.asList("matches", "seed", "epsilon")));
        // 分队策略
        list.add(desc("ENUM_OPT", "枚举最优分队", "TEAM_SPLIT", "枚举 5v5 分队组合取 MMR 差最小",
                Arrays.asList("team_size")));
        list.add(desc("SNAKE", "蛇形分队", "TEAM_SPLIT", "按评分排序后蛇形分到两队",
                Arrays.asList("team_size")));
        // 风控
        list.add(desc("RULE", "规则基线", "RISK", "F1~F8 规则阈值判定，风控基线",
                Arrays.asList("features", "rules")));
        list.add(desc("WEIGHTED", "加权模型", "RISK", "规则权重加权求和并归一化到 0~100",
                Arrays.asList("features", "rules", "threshold")));
        list.add(desc("LOGISTIC", "逻辑回归模型", "RISK", "标准化特征线性打分（logit）",
                Arrays.asList("features", "coefficients", "threshold")));
        // 经济
        list.add(desc("ECONOMY_MC", "经济蒙特卡洛", "ECONOMY", "存量递推 + 1000 次蒙特卡洛、P5/P50/P95、Gini",
                Arrays.asList("seed", "days", "runs", "dropRate", "sinkScale")));
        // 赛制
        list.add(desc("SWISS_PAIRING", "瑞士轮配对", "TOURNAMENT", "约束配对、轮空、Buchholz/SB 破同分",
                Arrays.asList("players", "rounds", "seed")));
        return list;
    }

    private MethodDescriptor desc(String code, String name, String category, String description,
                                  List<String> params) {
        return MethodDescriptor.builder()
                .code(code)
                .name(name)
                .scope(SCOPE_GENERAL)
                .gameCode(null)
                .category(category)
                .version("1.0")
                .description(description)
                .status(STATUS_ACTIVE)
                .params(params)
                .build();
    }
}
