package com.arenaops.service.impl;

import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.PageResult;
import com.arenaops.entity.Dataset;
import com.arenaops.mapper.DatasetMapper;
import com.arenaops.service.DatasetService;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class DatasetServiceImpl implements DatasetService {

    private final DatasetMapper datasetMapper;

    @Override
    public PageResult<Dataset> page(String gameCode, String status, int page, int size) {
        int p = Math.max(page, 1);
        int s = Math.max(1, Math.min(size, 100));
        PageHelper.startPage(p, s);
        List<Dataset> list = datasetMapper.page(normalize(gameCode), normalize(status));
        PageInfo<Dataset> info = new PageInfo<>(list);
        return PageResult.of(info.getList(), info.getTotal(), p, s);
    }

    @Override
    public Dataset get(String datasetVersion) {
        if (datasetVersion == null || datasetVersion.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "数据集版本不能为空");
        }
        Dataset ds = datasetMapper.findByVersion(datasetVersion.trim());
        if (ds == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "数据集不存在：" + datasetVersion);
        }
        return ds;
    }

    private String normalize(String v) {
        if (v == null || v.trim().isEmpty()) {
            return null;
        }
        return v.trim().toUpperCase(Locale.ROOT);
    }
}
