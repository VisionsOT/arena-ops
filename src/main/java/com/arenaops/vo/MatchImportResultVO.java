package com.arenaops.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 对局 CSV 导入结果：逐行校验 + 唯一键幂等。
 */
@Data
public class MatchImportResultVO {

    private int total;
    private int inserted;
    private int skipped;
    private int invalid;
    private List<String> errors = new ArrayList<>();
}
