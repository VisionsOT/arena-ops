package com.arenaops.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 管理员数据导入模板（统一 CSV 包）。
 */
@Data
public class ImportTemplateVO {

    private String gameCode;
    private String format = "CSV package（可直接上传 zip，也可分别上传 3 个 CSV）";
    private List<FileTemplate> files = new ArrayList<>();

    @Data
    public static class FileTemplate {
        private String fileName;
        private List<String> requiredColumns = new ArrayList<>();
        private List<String> optionalColumns = new ArrayList<>();
        private List<String> exampleRows = new ArrayList<>();
    }
}
