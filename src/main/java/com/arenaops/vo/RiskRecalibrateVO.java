package com.arenaops.vo;

import lombok.Data;

/**
 * 阈值校准结果（幂等：同一数据集重复调用结果一致）。
 */
@Data
public class RiskRecalibrateVO {

    private String model;
    private String datasetVersion;
    private double threshold;
    private double f1;
    private double precision;
    private double recall;
    private boolean updated;
}
