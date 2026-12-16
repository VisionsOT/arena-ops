package com.arenaops.mapper;

import com.arenaops.entity.Ticket;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface TicketMapper {

    int insert(Ticket ticket);

    Ticket findById(@Param("id") Long id);

    Ticket findByIdForUpdate(@Param("id") Long id);

    List<Ticket> page(@Param("status") String status,
                      @Param("type") String type,
                      @Param("playerId") Long playerId);

    int updateAssign(@Param("id") Long id,
                     @Param("assigneeId") Long assigneeId,
                     @Param("status") String status);

    int updateResult(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("reply") String reply,
                     @Param("reviewerId") Long reviewerId,
                     @Param("resolvedAt") LocalDateTime resolvedAt);
}
