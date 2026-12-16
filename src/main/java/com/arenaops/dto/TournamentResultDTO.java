package com.arenaops.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

/**
 * 录入赛果：1 A 胜 2 B 胜（轮空对局无需录入）。
 */
@Data
public class TournamentResultDTO {

    @NotNull(message = "请提交赛果")
    @Min(value = 1, message = "赛果只能是 1（A 胜）或 2（B 胜）")
    @Max(value = 2, message = "赛果只能是 1（A 胜）或 2（B 胜）")
    private Integer result;
}
