package com.arenaops.service;

import com.arenaops.common.PageResult;
import com.arenaops.entity.Dataset;

public interface DatasetService {

    PageResult<Dataset> page(String gameCode, String status, int page, int size);

    Dataset get(String datasetVersion);
}
