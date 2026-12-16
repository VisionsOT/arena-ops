package com.arenaops.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 匹配实验批次（对应 match_experiment）
 */
@Data
public class MatchExperiment {

    private Long id;
    private String name;
    private String datasetVersion;
    private String algorithm;
    private String teamSplit;
    private String paramsJson;
    private String paramsHash;
    private String status;
    private String errorMsg;
    private Integer matchCount;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private Long createdBy;
    private LocalDateTime createdAt;
}
