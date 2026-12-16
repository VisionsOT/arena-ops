package com.arenaops.mapper;

import com.arenaops.entity.MatchExperiment;
import com.arenaops.entity.MatchExperimentMetric;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface MatchExperimentMapper {

    int insert(MatchExperiment exp);

    int updateResult(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("errorMsg") String errorMsg,
                     @Param("matchCount") Integer matchCount,
                     @Param("finishedAt") java.time.LocalDateTime finishedAt);

    MatchExperiment findById(@Param("id") Long id);

    MatchExperiment findByKey(@Param("datasetVersion") String datasetVersion,
                              @Param("algorithm") String algorithm,
                              @Param("teamSplit") String teamSplit,
                              @Param("paramsHash") String paramsHash);

    List<MatchExperiment> page(@Param("algorithm") String algorithm,
                               @Param("status") String status);

    int deleteMetrics(@Param("experimentId") Long experimentId);

    int insertMetrics(@Param("list") List<MatchExperimentMetric> metrics);

    List<MatchExperimentMetric> findMetrics(@Param("experimentId") Long experimentId);

    /** 数据集变化后，把旧实验标记为 STALE（避免新旧数据混着比） */
    int markStale(@Param("datasetVersion") String datasetVersion);
}
