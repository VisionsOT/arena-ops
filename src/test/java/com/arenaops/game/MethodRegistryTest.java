package com.arenaops.game;

import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.entity.Dataset;
import com.arenaops.game.lol.LolGameAdapter;
import com.arenaops.mapper.DatasetMapper;
import com.arenaops.vo.GameVO;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MethodRegistryTest {

    @Test
    void catalogExposesGeneralAndLolSpecific() {
        DatasetMapper mapper = mock(DatasetMapper.class);
        MethodRegistry registry = new MethodRegistry(Collections.singletonList(new LolGameAdapter()), mapper);

        List<GameVO> games = registry.games();
        assertEquals("LOL", games.get(0).getCode());
        assertTrue(games.get(0).getGameSpecificMethodCount() >= 1);
        assertEquals("GENERIC", games.get(games.size() - 1).getCode());

        List<MethodDescriptor> lol = registry.methodsFor("lol");
        assertTrue(lol.stream().anyMatch(m -> "ELO".equals(m.getCode())
                && MethodRegistry.SCOPE_GENERAL.equals(m.getScope()) && m.getGameCode() == null));
        assertTrue(lol.stream().anyMatch(m -> "LOL_ROLE_BALANCE".equals(m.getCode())
                && MethodRegistry.SCOPE_GAME_SPECIFIC.equals(m.getScope()) && "LOL".equals(m.getGameCode())));

        List<MethodDescriptor> generic = registry.methodsFor("GENERIC");
        assertTrue(generic.stream().allMatch(m -> MethodRegistry.SCOPE_GENERAL.equals(m.getScope())));

        assertThrows(BusinessException.class, () -> registry.methodsFor("DOTA2"));
    }

    @Test
    void gameSpecificMethodRejectsWrongGameAndInactive() {
        DatasetMapper mapper = mock(DatasetMapper.class);
        when(mapper.findByVersion("gen-01")).thenReturn(dataset("gen-01", "GENERIC"));
        when(mapper.findByVersion("lol-01")).thenReturn(dataset("lol-01", "LOL"));
        GameAdapter fake = new GameAdapter() {
            @Override
            public String code() {
                return "LOL";
            }

            @Override
            public String displayName() {
                return "Fake LoL";
            }

            @Override
            public List<MethodDescriptor> methods() {
                return Arrays.asList(
                        MethodDescriptor.builder().code("LOL_TEST").name("测试专属方法")
                                .scope(MethodRegistry.SCOPE_GAME_SPECIFIC).gameCode("LOL")
                                .status(MethodRegistry.STATUS_ACTIVE).build(),
                        MethodDescriptor.builder().code("LOL_PLANNED").name("计划中的方法")
                                .scope(MethodRegistry.SCOPE_GAME_SPECIFIC).gameCode("LOL")
                                .status(MethodRegistry.STATUS_PLANNED).build()
                );
            }
        };
        MethodRegistry registry = new MethodRegistry(Collections.singletonList(fake), mapper);

        BusinessException wrongGame = assertThrows(BusinessException.class,
                () -> registry.assertMethodAllowed("LOL_TEST", "gen-01"));
        assertEquals(ErrorCode.BAD_REQUEST, wrongGame.getErrorCode());
        assertTrue(wrongGame.getMessage().contains("仅适用于 LOL"));

        assertDoesNotThrow(() -> registry.assertMethodAllowed("LOL_TEST", "lol-01"));
        // 通用方法不限数据集
        assertDoesNotThrow(() -> registry.assertMethodAllowed("ELO", "gen-01"));

        BusinessException planned = assertThrows(BusinessException.class,
                () -> registry.assertMethodAllowed("LOL_PLANNED", "lol-01"));
        assertTrue(planned.getMessage().contains("尚未启用"));

        assertThrows(BusinessException.class, () -> registry.assertMethodAllowed("LOL_TEST", "missing"));
    }

    @Test
    void lolRoleBalanceRequiresLolDataset() {
        DatasetMapper mapper = mock(DatasetMapper.class);
        when(mapper.findByVersion("lol-02")).thenReturn(dataset("lol-02", "LOL"));
        when(mapper.findByVersion("gen-02")).thenReturn(dataset("gen-02", "GENERIC"));
        MethodRegistry registry = new MethodRegistry(Collections.singletonList(new LolGameAdapter()), mapper);

        assertDoesNotThrow(() -> registry.assertMethodAllowed("LOL_ROLE_BALANCE", "lol-02"));
        BusinessException e = assertThrows(BusinessException.class,
                () -> registry.assertMethodAllowed("LOL_ROLE_BALANCE", "gen-02"));
        assertEquals(ErrorCode.BAD_REQUEST, e.getErrorCode());
        assertTrue(e.getMessage().contains("仅适用于 LOL"));
    }

    private Dataset dataset(String version, String gameCode) {
        Dataset ds = new Dataset();
        ds.setDatasetVersion(version);
        ds.setGameCode(gameCode);
        return ds;
    }
}
