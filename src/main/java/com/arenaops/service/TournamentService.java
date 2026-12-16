package com.arenaops.service;

import com.arenaops.dto.TournamentCreateDTO;
import com.arenaops.vo.StandingVO;
import com.arenaops.vo.TournamentPairingVO;
import com.arenaops.vo.TournamentVO;

import java.util.List;

/**
 * 瑞士轮赛事（N9）。
 */
public interface TournamentService {

    TournamentVO create(TournamentCreateDTO dto);

    List<TournamentVO> list();

    TournamentVO detail(Long id);

    List<TournamentPairingVO> generateNextRound(Long id);

    List<TournamentPairingVO> pairings(Long id, Integer roundNo);

    List<StandingVO> standings(Long id);

    TournamentPairingVO submitResult(Long id, Long pairingId, Integer result);
}
