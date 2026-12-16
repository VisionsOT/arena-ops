package com.arenaops.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 仪表盘数据（按角色返回不同内容）。
 */
@Data
public class DashboardVO {

    private String role;
    private Map<String, Object> cards = new LinkedHashMap<>();

    private List<Map<String, Object>> qualityTrend = new ArrayList<>();
    private List<Map<String, Object>> banTrend = new ArrayList<>();
    private Map<String, Long> cheatTypes = new LinkedHashMap<>();

    private Object latestExperiment;
    private Object latestEconomyRun;

    /** PLAYER 角色：我的玩家档案与处罚 */
    private Object player;
    private List<PunishmentVO> punishments = new ArrayList<>();
}
