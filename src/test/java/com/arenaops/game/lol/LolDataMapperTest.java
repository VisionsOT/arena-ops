package com.arenaops.game.lol;

import com.arenaops.entity.GameMatch;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LolDataMapperTest {

    @Test
    void rawHeaderDetection() {
        assertTrue(LolDataMapper.isRawMatchesHeader(
                Arrays.asList("id", "gameid", "platformid", "queueid", "seasonid", "duration", "creation", "version"),
                "LOL"));
        assertFalse(LolDataMapper.isRawMatchesHeader(
                Arrays.asList("match_uid", "mode", "start_time", "duration_sec", "winning_team"),
                "LOL"));
        assertFalse(LolDataMapper.isRawMatchesHeader(
                Arrays.asList("gameid", "queueid", "duration", "creation"),
                "GENERIC"));
        assertFalse(LolDataMapper.isRawMatchesHeader(Collections.<String>emptyList(), "LOL"));
    }

    @Test
    void queueModeMapping() {
        assertEquals("RANKED_SOLO", LolDataMapper.modeOfQueue(420));
        assertEquals("RANKED_FLEX", LolDataMapper.modeOfQueue(440));
        assertEquals("QUEUE_400", LolDataMapper.modeOfQueue(400));
        assertEquals("QUEUE_-1", LolDataMapper.modeOfQueue(-1));
    }

    @Test
    void rawMatchMapping() {
        // 1500000000000 ms = 2017-07-14T02:40:00Z = Asia/Shanghai 2017-07-14T10:40:00
        GameMatch m = LolDataMapper.rawMatch("3187427022", 420, 1909, 1500000000000L);
        assertEquals("3187427022", m.getMatchUid());
        assertEquals("RANKED_SOLO", m.getMode());
        assertEquals(LocalDateTime.of(2017, 7, 14, 10, 40, 0), m.getStartTime());
        assertEquals(1909, m.getDurationSec());
        assertEquals(0, m.getWinningTeam());
        assertEquals(BigDecimal.ZERO, m.getAvgMmr());
        assertEquals(BigDecimal.ZERO, m.getMmrGap());
        assertEquals(BigDecimal.ZERO, m.getQualityScore());
        assertEquals(0, m.getAnomalyFlag());
    }
}
