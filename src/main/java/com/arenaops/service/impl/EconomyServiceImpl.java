package com.arenaops.service.impl;

import com.arenaops.algo.economy.EconomyParams;
import com.arenaops.algo.economy.EconomySimResult;
import com.arenaops.algo.economy.MonteCarloRunner;
import com.arenaops.common.BusinessException;
import com.arenaops.common.Constants;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.PageResult;
import com.arenaops.common.UserContext;
import com.arenaops.dto.EconomySimDTO;
import com.arenaops.entity.EconomyConfig;
import com.arenaops.entity.EconomySimDaily;
import com.arenaops.entity.EconomySimRun;
import com.arenaops.mapper.EconomyConfigMapper;
import com.arenaops.mapper.EconomySimRunMapper;
import com.arenaops.service.EconomyService;
import com.arenaops.vo.EconomyRunDetailVO;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 经济模拟业务实现。
 * 幂等键：(seed, paramsHash)。同 seed 同参数重跑直接返回上次结果；
 * 参数快照包含经济配置 + days/runs/dropRate/sinkScale，保证"结果可比"（BR-17）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EconomyServiceImpl implements EconomyService {

    private final EconomyConfigMapper configMapper;
    private final EconomySimRunMapper runMapper;
    private final ObjectMapper objectMapper;

    @Override
    public List<EconomyConfig> configs() {
        return configMapper.findAll();
    }

    @Override
    @Transactional
    public void updateConfigs(Map<String, BigDecimal> values) {
        if (values == null || values.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请至少提交一个参数");
        }
        for (Map.Entry<String, BigDecimal> e : values.entrySet()) {
            EconomyConfig cfg = configMapper.findByKey(e.getKey());
            if (cfg == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "未知经济参数：" + e.getKey());
            }
            if (e.getValue() == null || e.getValue().doubleValue() < 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "参数值不能为空或为负：" + e.getKey());
            }
            configMapper.updateValue(e.getKey(), e.getValue(), UserContext.userId());
        }
        log.info("经济参数已更新：{} 项", values.size());
    }

    @Override
    @Transactional
    public EconomyRunDetailVO simulate(EconomySimDTO dto) {
        if (dto.getSeed() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "必须显式指定 seed（可复现性要求）");
        }
        Map<String, BigDecimal> cfg = loadConfig();
        EconomyParams p = buildParams(dto, cfg);
        Map<String, Object> paramsMap = paramsMap(p);
        String paramsJson = toJson(paramsMap);
        String paramsHash = sha1(paramsJson);

        EconomySimRun existing = runMapper.findBySeedAndHash(p.getSeed(), paramsHash);
        if (existing != null && "SUCCESS".equals(existing.getStatus())) {
            log.info("经济模拟幂等命中 runId={} seed={}", existing.getId(), p.getSeed());
            return runDetail(existing.getId());
        }

        long start = System.currentTimeMillis();
        EconomySimResult result = MonteCarloRunner.run(p);
        long cost = System.currentTimeMillis() - start;

        EconomySimRun run = existing != null ? existing : new EconomySimRun();
        run.setName(dto.getName() != null && !dto.getName().trim().isEmpty()
                ? dto.getName().trim()
                : String.format("econ-%dd-%druns-drop%.2f-sink%.2f",
                p.getDays(), p.getRuns(), p.getDropRate(), p.getSinkScale()));
        run.setDays(p.getDays());
        run.setRuns(p.getRuns());
        run.setSeed(p.getSeed());
        run.setParamsJson(paramsJson);
        run.setParamsHash(paramsHash);
        run.setDropRate(BigDecimal.valueOf(p.getDropRate()).setScale(3, RoundingMode.HALF_UP));
        run.setSinkScale(BigDecimal.valueOf(p.getSinkScale()).setScale(3, RoundingMode.HALF_UP));
        run.setInflationRate(round(result.getInflationRate(), 4));
        run.setGini(round(result.getGini(), 4));
        run.setP99Share(round(result.getP99Share(), 4));
        run.setTurnover(round(result.getTurnover(), 4));
        run.setWarnFlag(result.getWarnFlag());
        run.setStatus("SUCCESS");
        run.setCreatedBy(UserContext.userId());
        if (existing == null) {
            runMapper.insert(run);
        } else {
            runMapper.updateRun(run);
            runMapper.deleteDaily(run.getId());
        }
        for (EconomySimResult.DailyPoint dp : result.getDaily()) {
            EconomySimDaily d = new EconomySimDaily();
            d.setRunId(run.getId());
            d.setDayNo(dp.getDayNo());
            d.setStockP05(round(dp.getStockP05(), 2));
            d.setStockP50(round(dp.getStockP50(), 2));
            d.setStockP95(round(dp.getStockP95(), 2));
            d.setInflow(round(dp.getInflow(), 2));
            d.setOutflow(round(dp.getOutflow(), 2));
            d.setGini(round(dp.getGini(), 4));
            d.setP99Share(round(dp.getP99Share(), 4));
            runMapper.insertDaily(d);
        }
        log.info("经济模拟完成 runId={} days={} runs={} seed={} inflation={}% gini={} 耗时={}ms 幂等键={}",
                run.getId(), p.getDays(), p.getRuns(), p.getSeed(),
                String.format("%.2f", result.getInflationRate()),
                String.format("%.4f", result.getGini()), cost, paramsHash.substring(0, 8));
        return runDetail(run.getId());
    }

    @Override
    public PageResult<EconomySimRun> runs(int page, int size) {
        int pageNum = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), Constants.MAX_PAGE_SIZE);
        PageHelper.startPage(pageNum, pageSize);
        List<EconomySimRun> rows = runMapper.page();
        PageInfo<EconomySimRun> info = new PageInfo<>(rows);
        return PageResult.of(info.getList(), info.getTotal(), pageNum, pageSize);
    }

    @Override
    public EconomyRunDetailVO runDetail(Long id) {
        EconomySimRun run = runMapper.findById(id);
        if (run == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "经济模拟批次不存在");
        }
        EconomyRunDetailVO vo = new EconomyRunDetailVO();
        vo.setRun(run);
        vo.setDaily(runMapper.findDaily(id));
        vo.setParams(parseJson(run.getParamsJson()));
        return vo;
    }

    @Override
    public List<EconomySimDaily> daily(Long id) {
        if (runMapper.findById(id) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "经济模拟批次不存在");
        }
        return runMapper.findDaily(id);
    }

    @Override
    public List<EconomyRunDetailVO> compare(String ids) {
        if (ids == null || ids.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请提供模拟批次 ID 列表");
        }
        List<EconomyRunDetailVO> out = new ArrayList<>();
        for (String s : ids.split(",")) {
            if (!s.trim().isEmpty()) {
                out.add(runDetail(Long.parseLong(s.trim())));
            }
        }
        return out;
    }

    private Map<String, BigDecimal> loadConfig() {
        Map<String, BigDecimal> map = new HashMap<>();
        for (EconomyConfig c : configMapper.findAll()) {
            map.put(c.getConfigKey(), c.getConfigValue());
        }
        return map;
    }

    private EconomyParams buildParams(EconomySimDTO dto, Map<String, BigDecimal> cfg) {
        EconomyParams p = new EconomyParams();
        p.setDays(dto.getDays() == null ? 30 : dto.getDays());
        p.setRuns(dto.getRuns() == null ? 1000 : dto.getRuns());
        p.setSeed(dto.getSeed());
        p.setPlayerCount((int) Math.round(get(cfg, "player.count", 500)));
        p.setInitStockMean(get(cfg, "player.init_stock_mean", 2000));
        p.setInitStockSd(get(cfg, "player.init_stock_sd", 800));
        p.setDailyMatches(get(cfg, "player.daily_matches", 6));
        p.setActivityAlpha(get(cfg, "player.activity_alpha", 2));
        p.setActivityBeta(get(cfg, "player.activity_beta", 5));
        p.setMatchBase(get(cfg, "income.match_base", 120));
        p.setWinBonus(get(cfg, "income.match_win_bonus", 80));
        p.setQuestDaily(get(cfg, "income.quest_daily", 300));
        p.setDropBaseProb(get(cfg, "income.drop_base_prob", 0.35));
        p.setDropValue(get(cfg, "income.drop_value", 420));
        p.setItemAvgPrice(get(cfg, "sink.item_avg_price", 450));
        p.setPurchaseProb(get(cfg, "sink.purchase_prob", 0.35));
        p.setFeeRate(get(cfg, "sink.fee_rate", 0.03));
        p.setWarnInflationPct(get(cfg, "warn.inflation_pct", 15));
        p.setWarnGini(get(cfg, "warn.gini", 0.6));
        p.setDropRate(dto.getDropRate() != null ? dto.getDropRate() : get(cfg, "income.drop_rate", 1.0));
        p.setSinkScale(dto.getSinkScale() != null ? dto.getSinkScale() : get(cfg, "sink.scale", 1.0));
        if (p.getPlayerCount() < 1) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "player.count 必须至少为 1");
        }
        return p;
    }

    private double get(Map<String, BigDecimal> cfg, String key, double defaultValue) {
        BigDecimal v = cfg.get(key);
        return v == null ? defaultValue : v.doubleValue();
    }

    private Map<String, Object> paramsMap(EconomyParams p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("days", p.getDays());
        m.put("runs", p.getRuns());
        m.put("seed", p.getSeed());
        m.put("playerCount", p.getPlayerCount());
        m.put("initStockMean", p.getInitStockMean());
        m.put("initStockSd", p.getInitStockSd());
        m.put("dailyMatches", p.getDailyMatches());
        m.put("activityAlpha", p.getActivityAlpha());
        m.put("activityBeta", p.getActivityBeta());
        m.put("matchBase", p.getMatchBase());
        m.put("winBonus", p.getWinBonus());
        m.put("questDaily", p.getQuestDaily());
        m.put("dropBaseProb", p.getDropBaseProb());
        m.put("dropValue", p.getDropValue());
        m.put("itemAvgPrice", p.getItemAvgPrice());
        m.put("purchaseProb", p.getPurchaseProb());
        m.put("feeRate", p.getFeeRate());
        m.put("dropRate", p.getDropRate());
        m.put("sinkScale", p.getSinkScale());
        m.put("warnInflationPct", p.getWarnInflationPct());
        m.put("warnGini", p.getWarnGini());
        return m;
    }

    private Map<String, Object> parseJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL, "参数序列化失败：" + e.getMessage());
        }
    }

    private String sha1(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL, "SHA1 计算失败");
        }
    }

    private BigDecimal round(double v, int scale) {
        return BigDecimal.valueOf(v).setScale(scale, RoundingMode.HALF_UP);
    }
}
