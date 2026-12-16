package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * 创建赛事。playerIds 为空时按 MMR 自动取前 playerCount 名（默认 32）。
 */
@Data
public class TournamentCreateDTO {

    @NotBlank(message = "请填写赛事名称")
    @Size(max = 64, message = "赛事名称不能超过 64 字")
    private String name;

    private Long seasonId;

    private String format = "SWISS";

    @Min(value = 1, message = "总轮数至少 1")
    @Max(value = 20, message = "总轮数最多 20")
    private Integer totalRounds = 5;

    /** 指定参赛玩家（按种子顺序）；为空则自动取前 N 名 */
    private List<Long> playerIds;

    /** 自动取人数量，默认 32 */
    @Min(value = 2, message = "至少 2 人参赛")
    @Max(value = 64, message = "最多 64 人参赛")
    private Integer playerCount = 32;
}
