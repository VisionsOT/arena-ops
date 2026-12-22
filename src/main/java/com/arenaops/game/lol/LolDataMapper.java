package com.arenaops.game.lol;

import com.arenaops.entity.GameMatch;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;

/**
 * LoL 原始 Kaggle CSV（matches.csv）到平台统一模型 game_match 的字段映射。
 * 原始 matches.csv 不含 winner，raw 对局 winning_team 固定为 0（未知，仅 LOL_RAW_MATCH 使用）。
 */
public final class LolDataMapper {

    public static final String RAW_MATCH = "LOL_RAW_MATCH";
    public static final String UNIFIED = "UNIFIED";
    public static final String QUEUE_SOLO = "RANKED_SOLO";
    public static final String QUEUE_FLEX = "RANKED_FLEX";
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    public static final int WINNING_TEAM_UNKNOWN = 0;

    private LolDataMapper() {
    }

    /** Kaggle matches.csv 表头特征：含 gameid 且不含平台统一模板的 match_uid */
    public static boolean isRawMatchesHeader(Collection<String> headers, String gameCode) {
        return "LOL".equals(gameCode) && headers != null
                && headers.contains("gameid") && !headers.contains("match_uid");
    }

    /** queueid -> 平台 mode（420 单排、440 灵活组排，其余保留 QUEUE_<id>） */
    public static String modeOfQueue(int queueId) {
        if (queueId == 420) {
            return QUEUE_SOLO;
        }
        if (queueId == 440) {
            return QUEUE_FLEX;
        }
        return "QUEUE_" + queueId;
    }

    /** creation 为毫秒时间戳，按 Asia/Shanghai 转 LocalDateTime */
    public static LocalDateTime startTimeOf(long creationMillis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(creationMillis), ZONE);
    }

    public static GameMatch rawMatch(String gameId, int queueId, int durationSec, long creationMillis) {
        GameMatch m = new GameMatch();
        m.setMatchUid(gameId);
        m.setMode(modeOfQueue(queueId));
        m.setStartTime(startTimeOf(creationMillis));
        m.setDurationSec(durationSec);
        m.setWinningTeam(WINNING_TEAM_UNKNOWN);
        m.setAvgMmr(BigDecimal.ZERO);
        m.setMmrGap(BigDecimal.ZERO);
        m.setQualityScore(BigDecimal.ZERO);
        m.setAnomalyFlag(0);
        return m;
    }
}
