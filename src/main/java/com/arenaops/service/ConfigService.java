package com.arenaops.service;

import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.entity.EconomyConfig;
import com.arenaops.entity.RiskRule;
import com.arenaops.mapper.EconomyConfigMapper;
import com.arenaops.mapper.RiskRuleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统配置统一入口（N8）：经济参数 + 风控全局阈值。
 * 说明：特征规则 F1~F8 仍通过 /api/risk/rules 维护。
 */
@Service
@RequiredArgsConstructor
public class ConfigService {

    private final EconomyConfigMapper economyConfigMapper;
    private final RiskRuleMapper riskRuleMapper;

    public List<Map<String, Object>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (EconomyConfig c : economyConfigMapper.findAll()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", c.getConfigKey());
            m.put("value", c.getConfigValue());
            m.put("group", c.getConfigGroup());
            m.put("description", c.getDescription());
            m.put("source", "ECONOMY");
            out.add(m);
        }
        for (RiskRule r : riskRuleMapper.findAll()) {
            if (r.getRuleCode() != null && r.getRuleCode().startsWith("THRESHOLD_")) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("key", r.getRuleCode());
                m.put("value", r.getThreshold());
                m.put("group", "RISK");
                m.put("description", r.getDescription());
                m.put("source", "RISK");
                out.add(m);
            }
        }
        return out;
    }

    @Transactional
    public void update(String key, BigDecimal value, Long updatedBy) {
        if (key == null || key.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "配置键不能为空");
        }
        if (value == null || value.doubleValue() < 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "配置值不能为空或为负");
        }
        String k = key.trim();
        if (k.startsWith("THRESHOLD_")) {
            RiskRule rule = riskRuleMapper.findByCode(k);
            if (rule == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "风控阈值配置不存在：" + k);
            }
            if (value.compareTo(BigDecimal.valueOf(100)) > 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "风险阈值需在 0~100 之间");
            }
            riskRuleMapper.updateThresholdByCode(k, value, updatedBy);
            return;
        }
        EconomyConfig cfg = economyConfigMapper.findByKey(k);
        if (cfg == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "未知配置项：" + k);
        }
        economyConfigMapper.updateValue(k, value, updatedBy);
    }
}
