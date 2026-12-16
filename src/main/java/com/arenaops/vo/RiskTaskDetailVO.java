package com.arenaops.vo;

import com.arenaops.entity.Punishment;
import lombok.Data;

import java.util.Map;

/**
 * 风险任务详情：任务 + 特征快照 + 证据 + 关联处罚。
 */
@Data
public class RiskTaskDetailVO {

    private RiskTaskVO task;
    private Map<String, Object> features;
    private Map<String, Object> evidence;
    private Punishment punishment;
}
