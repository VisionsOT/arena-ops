package com.arenaops.algo.risk;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

/**
 * tools/train_risk_model.py 导出的逻辑回归系数（risk_model.json）。
 * Java 端只做 sigmoid(w·x + b) 推理，不引入任何 ML 运行时。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class LogisticModel {

    private String model;
    private String version;
    private String datasetVersion;
    private List<String> featureNames;
    private double[] mean;
    private double[] std;
    private double[] coef;
    private double intercept;
    private double threshold;
    private double auc;
    private double cvAuc;
    private double cvF1;
    private String trainedAt;
}
