package com.arenaops.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理员数据导入任务（import_job）。
 */
@Data
public class ImportJob {

    private Long id;
    private String gameCode;
    private String datasetVersion;
    private String fileName;
    private Long fileSize;
    private String status;
    private String previewJson;
    private String resultJson;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime finishedAt;
}
