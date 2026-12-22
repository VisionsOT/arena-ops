window.DataCenterPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">数据中心 / 数据导入</div>
                        <div class="page-sub">统一三表 CSV（players/matches/match_players）或 LoL 原始 matches.csv；先预览校验，再正式导入</div>
                    </div>
                    <div class="page-head-right">
                        <el-button type="primary" plain @click="openTemplate">查看 / 下载模板</el-button>
                    </div>
                </div>
                <div class="filter-bar">
                    <el-select v-model="form.gameCode" style="width: 120px">
                        <el-option label="LOL" value="LOL"/>
                        <el-option label="GENERIC" value="GENERIC"/>
                    </el-select>
                    <el-input v-model="form.datasetVersion" placeholder="数据集版本（1~16 字符，可选）" clearable style="width: 260px"/>
                    <el-button type="primary" :loading="previewing" :disabled="!hasFiles" @click="doPreview">预览校验</el-button>
                    <el-button type="success" :loading="importing" :disabled="!preview || !preview.valid" @click="doImport">正式导入</el-button>
                </div>
                <el-upload
                    drag multiple :auto-upload="false" :file-list="fileList" :limit="4"
                    accept=".csv,.zip" :on-change="onFileChange" :on-remove="onFileRemove" :on-exceed="onExceed">
                    <div class="el-upload__text">拖拽 CSV / zip 到此处，或 <em>点击选择文件</em></div>
                    <template #tip>
                        <div class="el-upload__tip">
                            统一包：players.csv + matches.csv + match_players.csv；LoL 原始包：仅 matches.csv（表头含 gameid）。
                            单文件 ≤20MB、≤250000 行，导入包 ≤50MB。
                        </div>
                    </template>
                </el-upload>

                <div v-if="preview" style="margin-top: 14px">
                    <div class="filter-bar" style="margin-bottom: 8px">
                        <el-tag :type="preview.valid ? 'success' : 'danger'">{{ preview.valid ? '校验通过' : '校验失败' }}</el-tag>
                        <el-tag type="info">格式：{{ preview.format || 'UNIFIED' }}</el-tag>
                        <span class="muted">版本：{{ preview.datasetVersion }}，任务 #{{ preview.jobId }}</span>
                    </div>
                    <div v-if="preview.errors && preview.errors.length" class="muted" style="margin-bottom: 6px">
                        {{ preview.errors.join('；') }}
                    </div>
                    <el-table :data="previewRows" size="small" border>
                        <el-table-column prop="fileName" label="文件" width="160"/>
                        <el-table-column prop="total" label="总行数" width="80"/>
                        <el-table-column prop="valid" label="有效" width="80"/>
                        <el-table-column prop="duplicate" label="重复" width="80"/>
                        <el-table-column prop="invalid" label="非法" width="80"/>
                        <el-table-column label="缺少列" min-width="150">
                            <template #default="{row}">
                                {{ (row.missingColumns && row.missingColumns.length) ? row.missingColumns.join(', ') : '-' }}
                            </template>
                        </el-table-column>
                        <el-table-column label="行级错误" min-width="240">
                            <template #default="{row}">
                                {{ (row.rowErrors && row.rowErrors.length) ? row.rowErrors.join('；') : '-' }}
                            </template>
                        </el-table-column>
                    </el-table>
                </div>

                <div v-if="result" style="margin-top: 14px">
                    <div class="filter-bar" style="margin-bottom: 8px">
                        <el-tag type="success">导入成功</el-tag>
                        <span class="muted">版本 {{ result.datasetVersion }}，格式 {{ result.format }}，任务 #{{ result.jobId }}</span>
                    </div>
                    <el-table :data="resultRows" size="small" border>
                        <el-table-column prop="fileName" label="文件" width="160"/>
                        <el-table-column prop="total" label="总行数" width="90"/>
                        <el-table-column prop="inserted" label="新增" width="90"/>
                        <el-table-column prop="skipped" label="跳过（重复）" width="120"/>
                        <el-table-column prop="invalid" label="非法" width="80"/>
                    </el-table>
                </div>
            </div>

            <div class="page-card" style="margin-top: 14px">
                <el-tabs v-model="activeTab">
                    <el-tab-pane label="数据集" name="datasets">
                        <div class="filter-bar">
                            <el-select v-model="datasetQuery.gameCode" placeholder="游戏" clearable style="width: 120px">
                                <el-option label="LOL" value="LOL"/>
                                <el-option label="GENERIC" value="GENERIC"/>
                            </el-select>
                            <el-select v-model="datasetQuery.status" placeholder="状态" clearable style="width: 130px">
                                <el-option label="ACTIVE" value="ACTIVE"/>
                                <el-option label="STALE" value="STALE"/>
                                <el-option label="FAILED" value="FAILED"/>
                            </el-select>
                            <el-button type="primary" @click="searchDatasets">查询</el-button>
                            <el-button @click="resetDatasetsQuery">重置</el-button>
                            <el-button plain @click="loadDatasets">刷新</el-button>
                        </div>
                        <el-table :data="datasets" v-loading="loadingDatasets" size="small" stripe>
                            <el-table-column prop="datasetVersion" label="版本" width="150"/>
                            <el-table-column prop="gameCode" label="游戏" width="80"/>
                            <el-table-column prop="name" label="名称" min-width="190"/>
                            <el-table-column prop="sourceType" label="来源类型" width="130"/>
                            <el-table-column label="状态" width="90">
                                <template #default="{row}">
                                    <el-tag :type="datasetTagType(row.status)" size="small">{{ row.status }}</el-tag>
                                </template>
                            </el-table-column>
                            <el-table-column prop="sourceUri" label="来源" min-width="160" show-overflow-tooltip/>
                            <el-table-column prop="createdAt" label="创建时间" width="160"/>
                            <el-table-column label="操作" width="80">
                                <template #default="{row}">
                                    <el-button link type="primary" @click="openDataset(row)">详情</el-button>
                                </template>
                            </el-table-column>
                        </el-table>
                        <div class="table-footer">
                            <el-pagination background layout="total, sizes, prev, pager, next"
                                           :total="datasetTotal" v-model:current-page="datasetQuery.page"
                                           v-model:page-size="datasetQuery.size" :page-sizes="[10, 20, 50, 100]"
                                           @current-change="loadDatasets" @size-change="searchDatasets"/>
                        </div>
                    </el-tab-pane>

                    <el-tab-pane label="导入历史" name="jobs">
                        <div class="filter-bar">
                            <el-select v-model="jobQuery.gameCode" placeholder="游戏" clearable style="width: 120px">
                                <el-option label="LOL" value="LOL"/>
                                <el-option label="GENERIC" value="GENERIC"/>
                            </el-select>
                            <el-select v-model="jobQuery.status" placeholder="状态" clearable style="width: 140px">
                                <el-option label="PREVIEWING" value="PREVIEWING"/>
                                <el-option label="IMPORTING" value="IMPORTING"/>
                                <el-option label="SUCCESS" value="SUCCESS"/>
                                <el-option label="FAILED" value="FAILED"/>
                            </el-select>
                            <el-button type="primary" @click="searchJobs">查询</el-button>
                            <el-button @click="resetJobsQuery">重置</el-button>
                            <el-button plain @click="loadJobs">刷新</el-button>
                        </div>
                        <el-table :data="jobs" v-loading="loadingJobs" size="small" stripe>
                            <el-table-column prop="id" label="ID" width="65"/>
                            <el-table-column prop="gameCode" label="游戏" width="80"/>
                            <el-table-column prop="datasetVersion" label="版本" width="150"/>
                            <el-table-column prop="fileName" label="文件" min-width="150" show-overflow-tooltip/>
                            <el-table-column label="状态" width="110">
                                <template #default="{row}">
                                    <el-tag :type="jobTagType(row.status)" size="small">{{ row.status }}</el-tag>
                                </template>
                            </el-table-column>
                            <el-table-column label="结果" min-width="220" show-overflow-tooltip>
                                <template #default="{row}">{{ jobSummary(row) }}</template>
                            </el-table-column>
                            <el-table-column prop="createdAt" label="创建时间" width="160"/>
                            <el-table-column prop="finishedAt" label="完成时间" width="160"/>
                            <el-table-column label="操作" width="70">
                                <template #default="{row}">
                                    <el-button link type="primary" @click="openJob(row)">详情</el-button>
                                </template>
                            </el-table-column>
                        </el-table>
                        <div class="table-footer">
                            <el-pagination background layout="total, sizes, prev, pager, next"
                                           :total="jobTotal" v-model:current-page="jobQuery.page"
                                           v-model:page-size="jobQuery.size" :page-sizes="[10, 20, 50, 100]"
                                           @current-change="loadJobs" @size-change="searchJobs"/>
                        </div>
                    </el-tab-pane>
                </el-tabs>
            </div>

            <el-dialog v-model="templateVisible" title="导入模板" width="780px">
                <div v-for="f in (templateData.files || [])" :key="f.fileName" style="margin-bottom: 14px">
                    <div>
                        <b>{{ f.fileName }}</b>
                        <el-button link type="primary" @click="downloadTemplateFile(f)">下载 CSV 模板</el-button>
                    </div>
                    <div class="muted">必填列：{{ (f.requiredColumns || []).join(', ') }}；可选列：{{ (f.optionalColumns || []).join(', ') }}</div>
                    <div class="json-block" style="margin-top: 6px">{{ (f.exampleRows || []).join('\\n') }}</div>
                </div>
                <template #footer>
                    <el-button @click="templateVisible = false">关闭</el-button>
                    <el-button type="primary" @click="downloadAllTemplates">下载全部 CSV 模板</el-button>
                </template>
            </el-dialog>

            <el-dialog v-model="datasetVisible" title="数据集详情" width="780px">
                <template v-if="datasetDetail">
                    <el-descriptions :column="2" border>
                        <el-descriptions-item label="版本">{{ datasetDetail.datasetVersion }}</el-descriptions-item>
                        <el-descriptions-item label="游戏">{{ datasetDetail.gameCode }}</el-descriptions-item>
                        <el-descriptions-item label="名称">{{ datasetDetail.name }}</el-descriptions-item>
                        <el-descriptions-item label="来源类型">{{ datasetDetail.sourceType }}</el-descriptions-item>
                        <el-descriptions-item label="状态">{{ datasetDetail.status }}</el-descriptions-item>
                        <el-descriptions-item label="来源">{{ datasetDetail.sourceUri || '-' }}</el-descriptions-item>
                        <el-descriptions-item label="创建人 ID">{{ datasetDetail.createdBy || '-' }}</el-descriptions-item>
                        <el-descriptions-item label="创建时间">{{ datasetDetail.createdAt }}</el-descriptions-item>
                    </el-descriptions>
                    <div class="page-sub" style="margin-top: 10px">manifest</div>
                    <div class="json-block">{{ prettyJson(datasetDetail.manifestJson) }}</div>
                </template>
                <template #footer>
                    <el-button @click="datasetVisible = false">关闭</el-button>
                </template>
            </el-dialog>

            <el-dialog v-model="jobVisible" title="导入任务详情" width="780px">
                <template v-if="jobDetail">
                    <el-descriptions :column="2" border>
                        <el-descriptions-item label="任务 ID">{{ jobDetail.id }}</el-descriptions-item>
                        <el-descriptions-item label="游戏">{{ jobDetail.gameCode }}</el-descriptions-item>
                        <el-descriptions-item label="数据集版本">{{ jobDetail.datasetVersion || '-' }}</el-descriptions-item>
                        <el-descriptions-item label="状态">{{ jobDetail.status }}</el-descriptions-item>
                        <el-descriptions-item label="文件">{{ jobDetail.fileName || '-' }}</el-descriptions-item>
                        <el-descriptions-item label="文件大小">{{ jobDetail.fileSize || '-' }}</el-descriptions-item>
                        <el-descriptions-item label="创建时间">{{ jobDetail.createdAt }}</el-descriptions-item>
                        <el-descriptions-item label="完成时间">{{ jobDetail.finishedAt || '-' }}</el-descriptions-item>
                    </el-descriptions>
                    <div class="page-sub" style="margin-top: 10px">预览报告</div>
                    <div class="json-block">{{ prettyJson(jobDetail.previewJson) }}</div>
                    <div class="page-sub" style="margin-top: 10px">导入结果</div>
                    <div class="json-block">{{ prettyJson(jobDetail.resultJson) }}</div>
                </template>
                <template #footer>
                    <el-button @click="jobVisible = false">关闭</el-button>
                </template>
            </el-dialog>
        </div>
    `,
    data() {
        return {
            activeTab: 'datasets',
            form: {gameCode: 'LOL', datasetVersion: ''},
            fileList: [],
            preview: null,
            previewJobId: null,
            result: null,
            previewing: false,
            importing: false,
            templateVisible: false,
            templateData: {gameCode: '', files: []},
            datasets: [],
            datasetTotal: 0,
            loadingDatasets: false,
            datasetQuery: {gameCode: '', status: '', page: 1, size: 10},
            datasetVisible: false,
            datasetDetail: null,
            jobs: [],
            jobTotal: 0,
            loadingJobs: false,
            jobQuery: {gameCode: '', status: '', page: 1, size: 10},
            jobVisible: false,
            jobDetail: null
        };
    },
    computed: {
        hasFiles() {
            return this.fileList.some(f => !!f.raw);
        },
        previewRows() {
            if (!this.preview) {
                return [];
            }
            return [this.preview.players, this.preview.matches, this.preview.matchPlayers].filter(Boolean);
        },
        resultRows() {
            if (!this.result) {
                return [];
            }
            return [this.result.players, this.result.matches, this.result.matchPlayers].filter(Boolean);
        }
    },
    watch: {
        'form.gameCode'() {
            this.clearPreview();
        },
        'form.datasetVersion'() {
            this.clearPreview();
        }
    },
    mounted() {
        this.loadDatasets();
        this.loadJobs();
    },
    methods: {
        clearPreview() {
            this.preview = null;
            this.previewJobId = null;
        },
        onFileChange(file, fileList) {
            this.fileList = fileList;
            this.clearPreview();
            this.result = null;
        },
        onFileRemove(file, fileList) {
            this.fileList = fileList;
            this.clearPreview();
            this.result = null;
        },
        onExceed() {
            ElementPlus.ElMessage.warning('最多上传 4 个文件（或 1 个 zip 包）');
        },
        buildFormData(includeJobId) {
            const fd = new FormData();
            fd.append('gameCode', this.form.gameCode);
            const version = (this.form.datasetVersion || '').trim();
            if (version) {
                fd.append('datasetVersion', version);
            }
            if (includeJobId && this.previewJobId) {
                fd.append('jobId', this.previewJobId);
            }
            this.fileList.forEach(f => {
                if (f.raw) {
                    fd.append('files', f.raw, f.name || f.raw.name || 'upload.csv');
                }
            });
            return fd;
        },
        async doPreview() {
            if (!this.hasFiles) {
                ElementPlus.ElMessage.warning('请先选择 CSV 或 zip 文件');
                return;
            }
            this.previewing = true;
            try {
                const data = await window.http.post('/admin/imports/preview', this.buildFormData(false));
                this.preview = data;
                this.previewJobId = data.jobId || null;
                this.result = null;
                if (data.valid) {
                    ElementPlus.ElMessage.success('校验通过，可正式导入');
                } else {
                    ElementPlus.ElMessage.warning('校验未通过，请查看报告');
                }
            } catch (e) {
                this.clearPreview();
            } finally {
                this.previewing = false;
            }
        },
        async doImport() {
            if (!this.preview || !this.preview.valid) {
                ElementPlus.ElMessage.warning('请先预览校验并通过');
                return;
            }
            this.importing = true;
            try {
                const data = await window.http.post('/admin/imports', this.buildFormData(true));
                this.result = data;
                this.clearPreview();
                ElementPlus.ElMessage.success('导入成功：' + data.datasetVersion);
                this.activeTab = 'datasets';
                this.loadDatasets();
                this.loadJobs();
            } catch (e) {
                // 错误信息由 http 拦截器提示；保留预览结果便于重试
            } finally {
                this.importing = false;
            }
        },
        async openTemplate() {
            try {
                const data = await window.http.get('/admin/import-templates/' + this.form.gameCode);
                this.templateData = data;
                this.templateVisible = true;
            } catch (e) {
                // 已由拦截器提示
            }
        },
        downloadTemplateFile(f) {
            const content = '\uFEFF' + (f.exampleRows || []).join('\n') + '\n';
            this.downloadText(f.fileName, content);
        },
        downloadAllTemplates() {
            (this.templateData.files || []).forEach(f => this.downloadTemplateFile(f));
        },
        downloadText(name, content) {
            const blob = new Blob([content], {type: 'text/csv;charset=utf-8'});
            const url = URL.createObjectURL(blob);
            const a = document.createElement('a');
            a.href = url;
            a.download = name;
            document.body.appendChild(a);
            a.click();
            document.body.removeChild(a);
            setTimeout(() => URL.revokeObjectURL(url), 1000);
        },
        async loadDatasets() {
            this.loadingDatasets = true;
            try {
                const params = {page: this.datasetQuery.page, size: this.datasetQuery.size};
                if (this.datasetQuery.gameCode) {
                    params.gameCode = this.datasetQuery.gameCode;
                }
                if (this.datasetQuery.status) {
                    params.status = this.datasetQuery.status;
                }
                const data = await window.http.get('/admin/datasets', {params: params});
                this.datasets = data.list || [];
                this.datasetTotal = data.total || 0;
            } finally {
                this.loadingDatasets = false;
            }
        },
        searchDatasets() {
            this.datasetQuery.page = 1;
            this.loadDatasets();
        },
        resetDatasetsQuery() {
            this.datasetQuery = {gameCode: '', status: '', page: 1, size: 10};
            this.loadDatasets();
        },
        datasetTagType(status) {
            if (status === 'ACTIVE') return 'success';
            if (status === 'FAILED') return 'danger';
            return 'warning';
        },
        async openDataset(row) {
            try {
                const data = await window.http.get('/admin/datasets/' + encodeURIComponent(row.datasetVersion));
                this.datasetDetail = data;
                this.datasetVisible = true;
            } catch (e) {
                // 已由拦截器提示
            }
        },
        async loadJobs() {
            this.loadingJobs = true;
            try {
                const params = {page: this.jobQuery.page, size: this.jobQuery.size};
                if (this.jobQuery.gameCode) {
                    params.gameCode = this.jobQuery.gameCode;
                }
                if (this.jobQuery.status) {
                    params.status = this.jobQuery.status;
                }
                const data = await window.http.get('/admin/imports', {params: params});
                this.jobs = data.list || [];
                this.jobTotal = data.total || 0;
            } finally {
                this.loadingJobs = false;
            }
        },
        searchJobs() {
            this.jobQuery.page = 1;
            this.loadJobs();
        },
        resetJobsQuery() {
            this.jobQuery = {gameCode: '', status: '', page: 1, size: 10};
            this.loadJobs();
        },
        jobTagType(status) {
            if (status === 'SUCCESS') return 'success';
            if (status === 'FAILED') return 'danger';
            if (status === 'IMPORTING') return 'warning';
            return 'info';
        },
        jobSummary(row) {
            if (!row.resultJson) {
                return row.previewJson ? '仅预览/校验' : '-';
            }
            try {
                const r = JSON.parse(row.resultJson);
                if (r.success) {
                    const p = r.players || {};
                    const m = r.matches || {};
                    const mp = r.matchPlayers || {};
                    return '玩家 +' + (p.inserted || 0) + '/跳过' + (p.skipped || 0)
                        + '；对局 +' + (m.inserted || 0) + '/跳过' + (m.skipped || 0)
                        + '；参赛者 +' + (mp.inserted || 0) + '/跳过' + (mp.skipped || 0);
                }
                return r.message || row.resultJson;
            } catch (e) {
                return row.resultJson;
            }
        },
        openJob(row) {
            this.jobDetail = row;
            this.jobVisible = true;
        },
        prettyJson(v) {
            if (v === null || typeof v === 'undefined' || v === '') {
                return '-';
            }
            let obj = v;
            if (typeof v === 'string') {
                try {
                    obj = JSON.parse(v);
                } catch (e) {
                    return v;
                }
            }
            try {
                return JSON.stringify(obj, null, 2);
            } catch (e) {
                return String(v);
            }
        }
    }
};
