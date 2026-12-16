package com.arenaops.mapper;

import com.arenaops.entity.RiskRule;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface RiskRuleMapper {

    List<RiskRule> findAll();

    RiskRule findByCode(@Param("ruleCode") String ruleCode);

    RiskRule findById(@Param("id") Long id);

    int insert(RiskRule rule);

    int updateRule(RiskRule rule);

    int updateThresholdByCode(@Param("ruleCode") String ruleCode,
                              @Param("threshold") java.math.BigDecimal threshold,
                              @Param("updatedBy") Long updatedBy);
}
