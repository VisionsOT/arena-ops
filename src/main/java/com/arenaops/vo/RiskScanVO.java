package com.arenaops.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 风险扫描结果摘要。
 */
@Data
public class RiskScanVO {

    private String datasetVersion;
    private String model;
    private double threshold;
    private int scanned;
    private int flagged;
    private int created;
    private int skipped;
    private List<RiskTaskVO> tasks = new ArrayList<>();
}
