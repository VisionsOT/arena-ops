package com.arenaops.mapper;

import com.arenaops.entity.EconomyConfig;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;

public interface EconomyConfigMapper {

    List<EconomyConfig> findAll();

    EconomyConfig findByKey(@Param("configKey") String configKey);

    int updateValue(@Param("configKey") String configKey,
                    @Param("configValue") BigDecimal configValue,
                    @Param("updatedBy") Long updatedBy);
}
