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
