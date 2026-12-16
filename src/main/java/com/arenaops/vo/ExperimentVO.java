package com.arenaops.vo;

import com.arenaops.entity.MatchExperiment;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 实验视图：主体信息 + 指标打平（前端直接喂 ECharts）
 */
@Data
public class ExperimentVO {

    private Long id;
    private String name;
    private String datasetVersion;
    private String algorithm;
    private String teamSplit;
    private String status;
    private String errorMsg;
    private Integer matchCount;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;

    private Map<String, Double> metrics = new LinkedHashMap<>();

    public static ExperimentVO from(MatchExperiment e) {
        ExperimentVO vo = new ExperimentVO();
        vo.id = e.getId();
        vo.name = e.getName();
        vo.datasetVersion = e.getDatasetVersion();
        vo.algorithm = e.getAlgorithm();
        vo.teamSplit = e.getTeamSplit();
        vo.status = e.getStatus();
        vo.errorMsg = e.getErrorMsg();
        vo.matchCount = e.getMatchCount();
        vo.startedAt = e.getStartedAt();
        vo.finishedAt = e.getFinishedAt();
        return vo;
    }
}
