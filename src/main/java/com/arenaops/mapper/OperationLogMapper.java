package com.arenaops.mapper;

import com.arenaops.entity.OperationLog;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface OperationLogMapper {

    int insert(OperationLog log);

    List<OperationLog> page(@Param("username") String username,
                            @Param("module") String module,
                            @Param("from") LocalDateTime from,
                            @Param("to") LocalDateTime to);
}
