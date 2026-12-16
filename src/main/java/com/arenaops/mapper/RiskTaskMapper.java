package com.arenaops.mapper;

import com.arenaops.entity.RiskTask;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface RiskTaskMapper {

    int insert(RiskTask task);

    RiskTask findById(@Param("id") Long id);

    RiskTask findByIdForUpdate(@Param("id") Long id);

    List<RiskTask> page(@Param("status") String status,
                        @Param("modelType") String modelType,
                        @Param("minScore") BigDecimal minScore,
                        @Param("playerId") Long playerId);

    int countPending(@Param("playerId") Long playerId,
                     @Param("modelType") String modelType,
                     @Param("datasetVersion") String datasetVersion);

    int updateConfirm(@Param("id") Long id,
                      @Param("handledBy") Long handledBy,
                      @Param("handleReason") String handleReason,
                      @Param("punishmentId") Long punishmentId,
                      @Param("handledAt") LocalDateTime handledAt);

    int updateReject(@Param("id") Long id,
                     @Param("handledBy") Long handledBy,
                     @Param("handleReason") String handleReason,
                     @Param("handledAt") LocalDateTime handledAt);

    int expirePendingBefore(@Param("before") LocalDateTime before);

    int countByStatus(@Param("status") String status);

    /** 人工复核标签：按 handled_at 升序返回，后写入的同一玩家结论覆盖先前结论 */
    List<RiskTask> findManualLabels();
}
