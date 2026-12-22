package com.arenaops.vo;

import lombok.Data;

/**
 * 管理员正式导入结果：各表写入/跳过/非法行数。
 */
@Data
public class ImportResultVO {

    private Long jobId;
    private String gameCode;
    private String datasetVersion;
    /** 包格式：UNIFIED（统一三表 CSV）/ LOL_RAW_MATCH（LoL Kaggle matches.csv 单表） */
    private String format;
    private boolean success;
    private FileResult players;
    private FileResult matches;
    private FileResult matchPlayers;

    @Data
    public static class FileResult {
        private String fileName;
        private int total;
        private int inserted;
        private int skipped;
        private int invalid;
    }
}
