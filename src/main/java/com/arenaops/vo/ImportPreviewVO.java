package com.arenaops.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 管理员数据导入预览/校验结果。
 */
@Data
public class ImportPreviewVO {

    private Long jobId;
    private String gameCode;
    private String datasetVersion;
    /** 包格式：UNIFIED（统一三表 CSV）/ LOL_RAW_MATCH（LoL Kaggle matches.csv 单表） */
    private String format;
    private boolean valid;
    private List<String> errors = new ArrayList<>();
    private FileSummary players;
    private FileSummary matches;
    private FileSummary matchPlayers;

    @Data
    public static class FileSummary {
        private String fileName;
        private int total;
        private int valid;
        private int duplicate;
        private int invalid;
        private List<String> missingColumns = new ArrayList<>();
        private List<String> rowErrors = new ArrayList<>();
    }
}
