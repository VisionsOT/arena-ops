package com.arenaops.mapper;

import com.arenaops.entity.Punishment;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface PunishmentMapper {

    int insert(Punishment punishment);

    Punishment findById(@Param("id") Long id);

    Punishment findByIdForUpdate(@Param("id") Long id);

    List<Punishment> page(@Param("playerId") Long playerId,
                          @Param("status") String status,
                          @Param("type") String type);

    List<Punishment> findByPlayer(@Param("playerId") Long playerId);

    Punishment findActiveByPlayer(@Param("playerId") Long playerId);

    int revoke(@Param("id") Long id,
               @Param("revokedBy") Long revokedBy,
               @Param("revokeReason") String revokeReason,
               @Param("revokedAt") LocalDateTime revokedAt);

    int expireOverdue(@Param("now") LocalDateTime now);

    List<Punishment> findOverdueBans(@Param("now") LocalDateTime now);
}
