package com.arenaops.vo;

import com.arenaops.entity.EconomySimDaily;
import com.arenaops.entity.EconomySimRun;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 经济模拟详情：批次 + 参数快照 + 每日分位曲线。
 */
@Data
public class EconomyRunDetailVO {

    private EconomySimRun run;
    private List<EconomySimDaily> daily = new ArrayList<>();
    private Map<String, Object> params = new LinkedHashMap<>();
}
