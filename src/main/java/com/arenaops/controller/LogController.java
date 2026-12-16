package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.annotation.RequireRole;
import com.arenaops.common.PageResult;
import com.arenaops.common.Result;
import com.arenaops.entity.OperationLog;
import com.arenaops.mapper.OperationLogMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 操作日志查询与导出（ADMIN）
 */
@RestController
@RequestMapping("/api/logs")
@RequiredArgsConstructor
public class LogController {

    private final OperationLogMapper operationLogMapper;

    @GetMapping
    @RequireRole({"ADMIN"})
    public Result<PageResult<OperationLog>> page(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        PageHelper.startPage(page, Math.min(size, 100));
        List<OperationLog> list = operationLogMapper.page(username, module, from, to);
        PageInfo<OperationLog> info = new PageInfo<>(list);
        return Result.ok(PageResult.of(info.getList(), info.getTotal(), page, size));
    }

    /**
     * CSV 导出：Excel 可直接打开；带 UTF-8 BOM 避免中文乱码。
     */
    @GetMapping("/export")
    @RequireRole({"ADMIN"})
    @OpLog(module = "LOG", action = "EXPORT")
    public void export(@RequestParam(required = false) String username,
                       @RequestParam(required = false) String module,
                       @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime from,
                       @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime to,
                       HttpServletResponse response) throws IOException {
        List<OperationLog> list = operationLogMapper.page(username, module, from, to);
        String fileName = URLEncoder.encode("operation_log.csv", StandardCharsets.UTF_8.name());
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment;filename=" + fileName);
        try (PrintWriter w = response.getWriter()) {
            w.write('\uFEFF');
            w.println("id,userId,username,module,action,detail,ip,costMs,createdAt");
            for (OperationLog l : list) {
                w.println(String.join(",",
                        nz(l.getId()), nz(l.getUserId()), csv(l.getUsername()), csv(l.getModule()),
                        csv(l.getAction()), csv(l.getDetail()), csv(l.getIp()), nz(l.getCostMs()),
                        nz(l.getCreatedAt())));
            }
            w.flush();
        }
    }

    private String nz(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private String csv(String v) {
        if (v == null) {
            return "";
        }
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
