package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.annotation.RequireRole;
import com.arenaops.common.PageResult;
import com.arenaops.common.Result;
import com.arenaops.entity.ImportJob;
import com.arenaops.service.ImportService;
import com.arenaops.vo.ImportPreviewVO;
import com.arenaops.vo.ImportResultVO;
import com.arenaops.vo.ImportTemplateVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 管理员数据导入：模板 + 预览/校验（第一阶段）。
 * 正式导入接口在后续小步中补充。
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminImportController {

    private final ImportService importService;

    @GetMapping("/import-templates/{game}")
    @RequireRole({"ADMIN"})
    public Result<ImportTemplateVO> template(@PathVariable String game) {
        return Result.ok(importService.template(game));
    }

    @PostMapping(value = "/imports/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequireRole({"ADMIN"})
    @OpLog(module = "IMPORT", action = "PREVIEW")
    public Result<ImportPreviewVO> preview(
            @RequestParam(value = "gameCode", defaultValue = "LOL") String gameCode,
            @RequestParam(value = "datasetVersion", required = false) String datasetVersion,
            @RequestParam(value = "files", required = false) MultipartFile[] files,
            @RequestParam(value = "file", required = false) MultipartFile file) {
        List<MultipartFile> all = new ArrayList<>();
        if (files != null) {
            Collections.addAll(all, files);
        }
        if (file != null) {
            all.add(file);
        }
        return Result.ok(importService.preview(gameCode, datasetVersion, all));
    }

    @PostMapping(value = "/imports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequireRole({"ADMIN"})
    @OpLog(module = "IMPORT", action = "IMPORT")
    public Result<ImportResultVO> importPackage(
            @RequestParam(value = "gameCode", defaultValue = "LOL") String gameCode,
            @RequestParam(value = "datasetVersion", required = false) String datasetVersion,
            @RequestParam(value = "jobId", required = false) Long jobId,
            @RequestParam(value = "files", required = false) MultipartFile[] files,
            @RequestParam(value = "file", required = false) MultipartFile file) {
        List<MultipartFile> all = new ArrayList<>();
        if (files != null) {
            Collections.addAll(all, files);
        }
        if (file != null) {
            all.add(file);
        }
        return Result.ok(importService.importPackage(gameCode, datasetVersion, jobId, all));
    }

    @GetMapping("/imports")
    @RequireRole({"ADMIN"})
    public Result<PageResult<ImportJob>> jobs(
            @RequestParam(value = "gameCode", required = false) String gameCode,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        return Result.ok(importService.jobs(gameCode, status, page, size));
    }
}
