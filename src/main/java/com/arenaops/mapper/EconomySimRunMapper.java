package com.arenaops.mapper;

import com.arenaops.entity.EconomySimDaily;
import com.arenaops.entity.EconomySimRun;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface EconomySimRunMapper {

    int insert(EconomySimRun run);

    int updateRun(EconomySimRun run);

    EconomySimRun findById(@Param("id") Long id);

    EconomySimRun findBySeedAndHash(@Param("seed") Long seed, @Param("paramsHash") String paramsHash);

    List<EconomySimRun> page();

    EconomySimRun findLatest();

    int deleteDaily(@Param("runId") Long runId);

    int insertDaily(EconomySimDaily daily);

    List<EconomySimDaily> findDaily(@Param("runId") Long runId);
}
