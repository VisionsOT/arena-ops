package com.arenaops.mapper;

import com.arenaops.entity.ImportJob;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface ImportJobMapper {

    int insert(ImportJob job);

    ImportJob findById(@Param("id") Long id);

    List<ImportJob> page(@Param("gameCode") String gameCode,
                         @Param("status") String status);

    int updateResult(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("datasetVersion") String datasetVersion,
                     @Param("previewJson") String previewJson,
                     @Param("resultJson") String resultJson,
                     @Param("finishedAt") LocalDateTime finishedAt);
}
