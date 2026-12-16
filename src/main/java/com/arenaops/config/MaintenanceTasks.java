package com.arenaops.config;

import com.arenaops.mapper.RiskTaskMapper;
import com.arenaops.service.PunishmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 定时维护：处罚到期自动解除、超过 7 天未处理的风险任务置 EXPIRED。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MaintenanceTasks {

    private final PunishmentService punishmentService;
    private final RiskTaskMapper riskTaskMapper;

    @Scheduled(fixedDelay = 60_000L, initialDelay = 60_000L)
    public void expirePunishments() {
        try {
            int n = punishmentService.expireOverdue();
            if (n > 0) {
                log.info("定时任务：{} 条处罚到期自动解除", n);
            }
        } catch (Exception e) {
            log.warn("处罚到期扫描失败：{}", e.getMessage());
        }
    }

    @Scheduled(fixedDelay = 3_600_000L, initialDelay = 360_000L)
    public void expireRiskTasks() {
        try {
            int n = riskTaskMapper.expirePendingBefore(LocalDateTime.now().minusDays(7));
            if (n > 0) {
                log.info("定时任务：{} 条超 7 天未处理风险任务置为 EXPIRED", n);
            }
        } catch (Exception e) {
            log.warn("风险任务超时扫描失败：{}", e.getMessage());
        }
    }
}
