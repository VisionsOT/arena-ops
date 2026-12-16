package com.arenaops.service;

import com.arenaops.common.PageResult;
import com.arenaops.dto.AppealReviewDTO;
import com.arenaops.dto.TicketCreateDTO;
import com.arenaops.vo.TicketVO;

/**
 * 举报/申诉工单业务。
 */
public interface TicketService {

    PageResult<TicketVO> page(String status, String type, Long playerId, int page, int size);

    TicketVO create(TicketCreateDTO dto);

    TicketVO detail(Long id);

    TicketVO assign(Long id, Long assigneeId);

    TicketVO resolve(Long id, String reply);

    TicketVO reject(Long id, String reply);

    /** 申诉二次复核（ADMIN，且须与首次复核人不同） */
    TicketVO appealReview(Long id, AppealReviewDTO dto);
}
