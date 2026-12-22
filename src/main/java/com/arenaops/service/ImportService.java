package com.arenaops.service;

import com.arenaops.vo.ImportPreviewVO;
import com.arenaops.vo.ImportTemplateVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ImportService {

    ImportTemplateVO template(String gameCode);

    ImportPreviewVO preview(String gameCode, String datasetVersion, List<MultipartFile> files);
}
