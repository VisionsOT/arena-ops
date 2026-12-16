package com.arenaops.service.impl;

import com.arenaops.algo.tournament.Pairing;
import com.arenaops.algo.tournament.SwissPairing;
import com.arenaops.algo.tournament.SwissPlayer;
import com.arenaops.algo.tournament.TieBreaker;
import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.UserContext;
import com.arenaops.dto.TournamentCreateDTO;
import com.arenaops.entity.Player;
import com.arenaops.entity.Tournament;
import com.arenaops.entity.TournamentPairing;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.mapper.TournamentMapper;
import com.arenaops.mapper.TournamentPairingMapper;
import com.arenaops.service.TournamentService;
import com.arenaops.vo.StandingVO;
import com.arenaops.vo.TournamentPairingVO;
import com.arenaops.vo.TournamentVO;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 瑞士轮赛事实现。
 * 配对由 algo.tournament 纯算法完成；本服务负责从 tournament_pairing 重建历史状态并落库。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TournamentServiceImpl implements TournamentService {

    private final TournamentMapper tournamentMapper;
    private final TournamentPairingMapper pairingMapper;
    private final PlayerMapper playerMapper;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public TournamentVO create(TournamentCreateDTO dto) {
        String format = dto.getFormat() == null ? "SWISS" : dto.getFormat().trim().toUpperCase();
        if (!"SWISS".equals(format)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "目前仅支持 SWISS 赛制");
        }
        List<Long> participants = resolveParticipants(dto);
        if (participants.size() < 2) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "至少需要 2 名参赛玩家");
        }
        Tournament t = new Tournament();
        t.setSeasonId(dto.getSeasonId());
        t.setName(dto.getName().trim());
        t.setFormat("SWISS");
        t.setTotalRounds(dto.getTotalRounds() == null ? 5 : dto.getTotalRounds());
        t.setStatus("ONGOING");
        t.setParticipantsJson(toJson(participants));
        t.setCreatedBy(UserContext.userId());
        tournamentMapper.insert(t);
        log.info("创建瑞士轮赛事 id={} name={} players={} rounds={}",
                t.getId(), t.getName(), participants.size(), t.getTotalRounds());
        return detail(t.getId());
    }

    private List<Long> resolveParticipants(TournamentCreateDTO dto) {
        if (dto.getPlayerIds() != null && !dto.getPlayerIds().isEmpty()) {
            LinkedHashSet<Long> unique = new LinkedHashSet<>(dto.getPlayerIds());
            if (unique.size() != dto.getPlayerIds().size()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "参赛玩家 ID 存在重复");
            }
            for (Long id : unique) {
                if (id == null || playerMapper.findById(id) == null) {
                    throw new BusinessException(ErrorCode.NOT_FOUND, "参赛玩家不存在：" + id);
                }
            }
            return new ArrayList<>(unique);
        }
        List<Player> active = playerMapper.findAllForSimulation(null);
        active.sort(Comparator
                .comparing((Player p) -> p.getMmr() == null ? BigDecimal.ZERO : p.getMmr())
                .reversed()
                .thenComparing(Player::getId));
        int count = dto.getPlayerCount() == null ? 32 : dto.getPlayerCount();
        if (active.size() < count) {
            count = active.size();
        }
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ids.add(active.get(i).getId());
        }
        return ids;
    }

    @Override
    public List<TournamentVO> list() {
        List<TournamentVO> out = new ArrayList<>();
        for (Tournament t : tournamentMapper.page()) {
            out.add(toVo(t));
        }
        return out;
    }

    @Override
    public TournamentVO detail(Long id) {
        return toVo(requireTournament(id));
    }

    private TournamentVO toVo(Tournament t) {
        List<Long> ids = parseParticipants(t.getParticipantsJson());
        return TournamentVO.from(t, pairingMapper.maxRound(t.getId()), ids.size());
    }

    @Override
    @Transactional
    public List<TournamentPairingVO> generateNextRound(Long id) {
        Tournament t = requireTournament(id);
        if ("FINISHED".equals(t.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "赛事已结束，不能继续生成轮次");
        }
        List<Long> participants = parseParticipants(t.getParticipantsJson());
        if (participants.size() < 2) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "参赛玩家不足 2 人");
        }
        int maxRound = pairingMapper.maxRound(id);
        if (maxRound >= t.getTotalRounds()) {
            throw new BusinessException(ErrorCode.CONFLICT, "已达总轮数（" + t.getTotalRounds() + " 轮）");
        }
        List<TournamentPairing> history = pairingMapper.findByTournament(id);
        if (maxRound > 0) {
            for (TournamentPairing p : history) {
                if (p.getRoundNo() == maxRound && p.getPlayerB() != null
                        && (p.getResult() == null || p.getResult() == 0)) {
                    throw new BusinessException(ErrorCode.CONFLICT, "第 " + maxRound + " 轮还有未录入赛果的比赛");
                }
            }
        }
        List<SwissPlayer> players = buildPlayers(participants, history);
        List<Pairing> pairings;
        try {
            pairings = SwissPairing.pair(players);
        } catch (IllegalStateException e) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "本轮无可行配对：" + e.getMessage());
        }
        int nextRound = maxRound + 1;
        int board = 1;
        for (Pairing p : pairings) {
            TournamentPairing tp = new TournamentPairing();
            tp.setTournamentId(id);
            tp.setRoundNo(nextRound);
            tp.setBoardNo(board++);
            tp.setPlayerA(p.getPlayerA());
            tp.setPlayerB(p.getPlayerB());
            if (p.isBye() || p.getPlayerB() == null) {
                tp.setResult(1);
                tp.setScoreA(BigDecimal.ONE);
                tp.setScoreB(BigDecimal.ZERO);
            } else {
                tp.setResult(0);
                tp.setScoreA(BigDecimal.ZERO);
                tp.setScoreB(BigDecimal.ZERO);
            }
            pairingMapper.insert(tp);
        }
        log.info("生成第 {} 轮配对 tournamentId={} boards={}", nextRound, id, pairings.size());
        return pairings(id, nextRound);
    }

    @Override
    public List<TournamentPairingVO> pairings(Long id, Integer roundNo) {
        requireTournament(id);
        List<TournamentPairing> rows = roundNo == null
                ? pairingMapper.findByTournament(id)
                : pairingMapper.findByTournamentAndRound(id, roundNo);
        Map<Long, Player> cache = new HashMap<>();
        List<TournamentPairingVO> out = new ArrayList<>(rows.size());
        for (TournamentPairing p : rows) {
            Player a = cache.computeIfAbsent(p.getPlayerA(), playerMapper::findById);
            Player b = p.getPlayerB() == null ? null
                    : cache.computeIfAbsent(p.getPlayerB(), playerMapper::findById);
            out.add(TournamentPairingVO.from(p, a, b));
        }
        return out;
    }

    @Override
    public List<StandingVO> standings(Long id) {
        Tournament t = requireTournament(id);
        List<Long> participants = parseParticipants(t.getParticipantsJson());
        List<TournamentPairing> history = pairingMapper.findByTournament(id);
        List<SwissPlayer> players = buildPlayers(participants, history);
        List<SwissPlayer> ranked = TieBreaker.rank(players);
        Map<Long, Player> cache = new HashMap<>();
        List<StandingVO> out = new ArrayList<>(ranked.size());
        int rank = 1;
        for (SwissPlayer p : ranked) {
            StandingVO vo = new StandingVO();
            vo.setRank(rank++);
            vo.setPlayerId(p.getPlayerId());
            Player db = cache.computeIfAbsent(p.getPlayerId(), playerMapper::findById);
            vo.setNickname(db == null ? null : db.getNickname());
            vo.setSeed(p.getSeed());
            vo.setPoints(p.getPoints());
            vo.setWins(p.getWins());
            vo.setLosses(p.getLosses());
            vo.setByes(p.getByes());
            vo.setBuchholz(p.getBuchholz());
            vo.setSb(p.getSb());
            vo.setSideBalance(p.getSideBalance());
            out.add(vo);
        }
        return out;
    }

    @Override
    @Transactional
    public TournamentPairingVO submitResult(Long id, Long pairingId, Integer result) {
        Tournament t = requireTournament(id);
        if ("FINISHED".equals(t.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "赛事已结束，不能修改赛果");
        }
        TournamentPairing p = pairingMapper.findById(pairingId);
        if (p == null || !p.getTournamentId().equals(id)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "配对不存在");
        }
        if (p.getPlayerB() == null) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "轮空对局无需录入赛果");
        }
        if (result == null || (result != 1 && result != 2)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "赛果只能是 1（A 胜）或 2（B 胜）");
        }
        BigDecimal sa = result == 1 ? BigDecimal.ONE : BigDecimal.ZERO;
        BigDecimal sb = result == 2 ? BigDecimal.ONE : BigDecimal.ZERO;
        pairingMapper.updateResult(pairingId, result, sa, sb);
        // 最后一轮全部完成 → 赛事结束
        if (p.getRoundNo() != null && p.getRoundNo().equals(t.getTotalRounds())
                && pairingMapper.countUnfinished(id) == 0) {
            tournamentMapper.updateStatus(id, "FINISHED");
            log.info("赛事 {} 全部轮次完成，置为 FINISHED", id);
        }
        p.setResult(result);
        p.setScoreA(sa);
        p.setScoreB(sb);
        Player a = playerMapper.findById(p.getPlayerA());
        Player b = p.getPlayerB() == null ? null : playerMapper.findById(p.getPlayerB());
        return TournamentPairingVO.from(p, a, b);
    }

    private Tournament requireTournament(Long id) {
        Tournament t = tournamentMapper.findById(id);
        if (t == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "赛事不存在");
        }
        return t;
    }

    /**
     * 从参赛名单 + 历史配对重建算法状态（积分、对手、历史对局、先后手）。
     */
    private List<SwissPlayer> buildPlayers(List<Long> participants, List<TournamentPairing> history) {
        Map<Long, SwissPlayer> map = new LinkedHashMap<>();
        int seed = 1;
        for (Long id : participants) {
            SwissPlayer p = new SwissPlayer();
            p.setPlayerId(id);
            p.setSeed(seed++);
            map.put(id, p);
        }
        // history 已按 round_no, board_no 升序（mapper 保证），最后写入的 lastSide 即最近一轮
        for (TournamentPairing tp : history) {
            SwissPlayer a = map.get(tp.getPlayerA());
            if (a == null) {
                continue;
            }
            if (tp.getPlayerB() == null) {
                double sa = tp.getScoreA() == null ? 0.0 : tp.getScoreA().doubleValue();
                a.setPoints(a.getPoints() + sa);
                if (sa > 0) {
                    a.setWins(a.getWins() + 1);
                }
                a.setByes(a.getByes() + 1);
                a.setHadBye(true);
                continue;
            }
            SwissPlayer b = map.get(tp.getPlayerB());
            if (b == null) {
                continue;
            }
            double sa = tp.getScoreA() == null ? 0.0 : tp.getScoreA().doubleValue();
            double sb = tp.getScoreB() == null ? 0.0 : tp.getScoreB().doubleValue();
            a.setPoints(a.getPoints() + sa);
            b.setPoints(b.getPoints() + sb);
            a.getOpponents().add(b.getPlayerId());
            b.getOpponents().add(a.getPlayerId());
            a.getGames().add(new SwissPlayer.GameScore(b.getPlayerId(), sa));
            b.getGames().add(new SwissPlayer.GameScore(a.getPlayerId(), sb));
            if (tp.getResult() != null) {
                if (tp.getResult() == 1) {
                    a.setWins(a.getWins() + 1);
                    b.setLosses(b.getLosses() + 1);
                } else if (tp.getResult() == 2) {
                    b.setWins(b.getWins() + 1);
                    a.setLosses(a.getLosses() + 1);
                }
            }
            // A 为先手（+1），B 为后手（-1）
            a.setSideBalance(a.getSideBalance() + 1);
            b.setSideBalance(b.getSideBalance() - 1);
            a.setLastSide(1);
            b.setLastSide(-1);
        }
        return new ArrayList<>(map.values());
    }

    private List<Long> parseParticipants(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Long>>() {
            });
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL, "参赛名单解析失败");
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL, "参赛名单序列化失败");
        }
    }
}
