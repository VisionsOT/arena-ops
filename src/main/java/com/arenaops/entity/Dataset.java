package com.arenaops.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据集元数据（dataset）：通用/专属方法的数据上下文。
 */
@Data
public class Dataset {

    private Long id;
    private String datasetVersion;
    private String gameCode;
    private String name;
    private String sourceType;
    private String sourceUri;
    private String manifestJson;
    private String status;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
