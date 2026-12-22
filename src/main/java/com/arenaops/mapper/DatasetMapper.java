package com.arenaops.mapper;

import com.arenaops.entity.Dataset;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface DatasetMapper {

    int insert(Dataset dataset);

    Dataset findByVersion(@Param("datasetVersion") String datasetVersion);

    List<Dataset> page(@Param("gameCode") String gameCode,
                       @Param("status") String status);

    int updateStatus(@Param("datasetVersion") String datasetVersion,
                     @Param("status") String status);

    int countByVersion(@Param("datasetVersion") String datasetVersion);
}
