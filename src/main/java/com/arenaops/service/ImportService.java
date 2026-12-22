package com.arenaops.service;

import com.arenaops.common.PageResult;
import com.arenaops.entity.ImportJob;
import com.arenaops.vo.ImportPreviewVO;
import com.arenaops.vo.ImportResultVO;
import com.arenaops.vo.ImportTemplateVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ImportService {

    ImportTemplateVO template(String gameCode);

    ImportPreviewVO preview(String gameCode, String datasetVersion, List<MultipartFile> files);

    /** 导入历史（import_job 分页，按 id 倒序） */
    PageResult<ImportJob> jobs(String gameCode, String status, int page, int size);

    /**
     * 正式导入：事务写入 player / game_match / match_player / dataset，更新 import_job。
     * 重复键（已存在的玩家/对局/参赛者）跳过并计数；datasetVersion 冲突报 409。
     */
    ImportResultVO importPackage(String gameCode, String datasetVersion, Long jobId, List<MultipartFile> files);
}
