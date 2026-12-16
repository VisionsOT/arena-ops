package com.arenaops.mapper;

import com.arenaops.entity.TournamentPairing;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;

public interface TournamentPairingMapper {

    int insert(TournamentPairing pairing);

    TournamentPairing findById(@Param("id") Long id);

    List<TournamentPairing> findByTournament(@Param("tournamentId") Long tournamentId);

    List<TournamentPairing> findByTournamentAndRound(@Param("tournamentId") Long tournamentId,
                                                     @Param("roundNo") Integer roundNo);

    int maxRound(@Param("tournamentId") Long tournamentId);

    int updateResult(@Param("id") Long id,
                     @Param("result") Integer result,
                     @Param("scoreA") BigDecimal scoreA,
                     @Param("scoreB") BigDecimal scoreB);

    int countUnfinished(@Param("tournamentId") Long tournamentId);
}
