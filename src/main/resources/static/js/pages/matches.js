window.MatchesPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">对局数据</div>
                        <div class="page-sub">对局列表与详情、参与者明细、异常对局筛选；时间筛选使用「yyyy-MM-dd HH:mm:ss」</div>
                    </div>
                    <div class="page-head-right">
                        <el-button v-if="isAdmin" type="primary" plain @click="openImport">导入 CSV</el-button>
                        <el-button @click="loadAnomalous">只看异常对局</el-button>
                    </div>
                </div>
                <div class="filter-bar">
                    <el-input v-model="query.mode" placeholder="模式（如 RANKED）" clearable style="width: 160px"/>
                    <el-date-picker v-model="query.from" type="datetime" placeholder="开始时间" style="width: 190px"
                                    value-format="YYYY-MM-DD HH:mm:ss"/>
                    <el-date-picker v-model="query.to" type="datetime" placeholder="结束时间" style="width: 190px"
                                    value-format="YYYY-MM-DD HH:mm:ss"/>
                    <el-select v-model="query.anomaly" placeholder="异常标记" clearable style="width: 120px">
                        <el-option label="正常" :value="0"/>
                        <el-option label="异常" :value="1"/>
                    </el-select>
                    <el-input v-model.number="query.minQuality" placeholder="质量分下限" clearable style="width: 130px"/>
                    <el-select v-model="query.sort" placeholder="排序" clearable style="width: 140px">
                        <el-option label="开始时间" value="startTime"/>
                        <el-option label="质量分" value="qualityScore"/>
                        <el-option label="MMR 差" value="mmrGap"/>
                        <el-option label="ID" value="id"/>
                    </el-select>
                    <el-select v-model="query.order" style="width: 100px">
                        <el-option label="降序" value="desc"/>
                        <el-option label="升序" value="asc"/>
                    </el-select>
                    <el-button type="primary" @click="search">查询</el-button>
                    <el-button @click="reset">重置</el-button>
                </div>
                <el-table :data="rows" v-loading="loading" size="small" stripe>
                    <el-table-column prop="id" label="ID" width="70"/>
                    <el-table-column prop="matchUid" label="对局 UID" width="120"/>
                    <el-table-column prop="mode" label="模式" width="80"/>
                    <el-table-column prop="startTime" label="开始时间" width="160"/>
                    <el-table-column prop="durationSec" label="时长(秒)" width="90"/>
                    <el-table-column label="胜方" width="70">
                        <template #default="{row}">{{ row.winningTeam }} 队</template>
                    </el-table-column>
                    <el-table-column prop="avgMmr" label="平均 MMR" width="100"/>
                    <el-table-column prop="mmrGap" label="MMR 差" width="90"/>
                    <el-table-column prop="qualityScore" label="质量分" width="90"/>
                    <el-table-column label="异常" width="80">
                        <template #default="{row}">
                            <el-tag :type="row.anomalyFlag === 1 ? 'danger' : 'success'" size="small">
                                {{ row.anomalyFlag === 1 ? '异常' : '正常' }}
                            </el-tag>
                        </template>
                    </el-table-column>
                    <el-table-column label="操作" width="90" fixed="right">
                        <template #default="{row}">
                            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
                        </template>
                    </el-table-column>
                </el-table>
                <div class="table-footer">
                    <el-pagination background layout="total, sizes, prev, pager, next"
                                   :total="total" v-model:current-page="query.page"
                                   v-model:page-size="query.size" :page-sizes="[10, 20, 50, 100]"
                                   @current-change="load" @size-change="search"/>
                </div>
            </div>

            <el-drawer v-model="drawer" title="对局详情" size="75%">
                <template v-if="detail">
                    <el-descriptions :column="3" border class="detail-descriptions">
                        <el-descriptions-item label="对局 ID">{{ detail.match.id }}</el-descriptions-item>
                        <el-descriptions-item label="对局 UID">{{ detail.match.matchUid }}</el-descriptions-item>
                        <el-descriptions-item label="模式">{{ detail.match.mode }}</el-descriptions-item>
                        <el-descriptions-item label="开始时间">{{ detail.match.startTime }}</el-descriptions-item>
                        <el-descriptions-item label="时长(秒)">{{ detail.match.durationSec }}</el-descriptions-item>
                        <el-descriptions-item label="胜方">{{ detail.match.winningTeam }} 队</el-descriptions-item>
                        <el-descriptions-item label="平均 MMR">{{ detail.match.avgMmr }}</el-descriptions-item>
                        <el-descriptions-item label="MMR 差">{{ detail.match.mmrGap }}</el-descriptions-item>
                        <el-descriptions-item label="质量分">{{ detail.match.qualityScore }}</el-descriptions-item>
                    </el-descriptions>
                    <el-table :data="detail.players || []" size="small">
                        <el-table-column prop="playerId" label="玩家 ID" width="80"/>
                        <el-table-column prop="nickname" label="昵称" width="110"/>
                        <el-table-column prop="team" label="队伍" width="65"/>
                        <el-table-column prop="roleName" label="位置" width="90"/>
                        <el-table-column label="结果" width="65">
                            <template #default="{row}">
                                <el-tag :type="row.result === 1 ? 'success' : 'info'" size="small">
                                    {{ row.result === 1 ? '胜' : '负' }}
                                </el-tag>
                            </template>
                        </el-table-column>
                        <el-table-column label="K/D/A" width="100">
                            <template #default="{row}">{{ row.kills }}/{{ row.deaths }}/{{ row.assists }}</template>
                        </el-table-column>
                        <el-table-column prop="kda" label="KDA" width="70"/>
                        <el-table-column prop="accuracy" label="命中%" width="75"/>
                        <el-table-column prop="apm" label="APM" width="70"/>
                        <el-table-column prop="damage" label="输出" width="90"/>
                        <el-table-column prop="gold" label="经济" width="80"/>
                        <el-table-column prop="eventCount" label="事件数" width="80"/>
                    </el-table>
                </template>
            </el-drawer>

            <el-dialog v-model="importVisible" title="导入对局 CSV" width="520px">
                <el-form label-width="96px">
                    <el-form-item label="数据集版本">
                        <el-input v-model="importDatasetVersion" placeholder="可选，CSV 未带版本时使用"/>
                    </el-form-item>
                    <el-form-item label="CSV 文件">
                        <el-upload drag :auto-upload="false" :limit="1" accept=".csv"
                                   :on-change="onFileChange" :on-remove="onFileRemove">
                            <div>将 CSV 拖到此处，或 <em>点击选择</em></div>
                            <div class="muted" style="margin-top:6px;">
                                必需列：match_uid,start_time,duration_sec,winning_team；单文件 ≤ 10MB；match_uid 唯一键幂等
                            </div>
                        </el-upload>
                    </el-form-item>
                    <el-form-item v-if="importResult" label="导入结果">
                        <div class="import-result">
                            <div>总计 {{ importResult.total }} 行，新增 <b>{{ importResult.inserted }}</b>，
                                跳过 <b>{{ importResult.skipped }}</b>，非法 <b>{{ importResult.invalid }}</b></div>
                            <div v-if="importResult.errors && importResult.errors.length" class="muted"
                                 style="margin-top:6px;white-space:pre-wrap;">
                                {{ importResult.errors.join('\\n') }}
                            </div>
                        </div>
                    </el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="importVisible = false">关闭</el-button>
                    <el-button type="primary" :loading="importing" @click="submitImport">开始导入</el-button>
                </template>
            </el-dialog>
        </div>
    `,
    data() {
        return {
            loading: false,
            rows: [],
            total: 0,
            anomalyOnly: false,
            query: {
                mode: '', from: '', to: '', anomaly: null, minQuality: null,
                sort: 'startTime', order: 'desc', page: 1, size: 10
            },
            drawer: false,
            detail: null,
            importVisible: false,
            importFile: null,
            importDatasetVersion: '',
            importing: false,
            importResult: null
        };
    },
    computed: {
        user() { return window.store.user || {}; },
        isAdmin() { return this.user.role === 'ADMIN'; }
    },
    mounted() {
        this.load();
    },
    methods: {
        openImport() {
            this.importFile = null;
            this.importDatasetVersion = '';
            this.importResult = null;
            this.importVisible = true;
        },
        onFileChange(file) {
            this.importFile = file.raw;
            this.importResult = null;
        },
        onFileRemove() {
            this.importFile = null;
        },
        async submitImport() {
            if (!this.importFile) {
                ElementPlus.ElMessage.warning('请选择 CSV 文件');
                return;
            }
            this.importing = true;
            try {
                const form = new FormData();
                form.append('file', this.importFile);
                if (this.importDatasetVersion) {
                    form.append('datasetVersion', this.importDatasetVersion);
                }
                this.importResult = await window.http.post('/matches/import', form);
                const r = this.importResult;
                ElementPlus.ElMessage.success('导入完成：新增 ' + r.inserted + '，跳过 ' + r.skipped +
                    '，非法 ' + r.invalid);
                await this.load();
            } finally {
                this.importing = false;
            }
        },
        params() {
            const q = this.query;
            const p = {page: q.page, size: q.size};
            if (q.mode) p.mode = q.mode;
            if (q.from) p.from = q.from;
            if (q.to) p.to = q.to;
            if (this.anomalyOnly) p.anomaly = 1;
            else if (q.anomaly !== null && q.anomaly !== '' && q.anomaly !== undefined) p.anomaly = q.anomaly;
            if (q.minQuality !== null && q.minQuality !== '' && q.minQuality !== undefined) p.minQuality = q.minQuality;
            if (q.sort) p.sort = q.sort;
            if (q.order) p.order = q.order;
            return p;
        },
        async load() {
            this.loading = true;
            try {
                const data = await window.http.get('/matches', {params: this.params()});
                this.rows = data.list || [];
                this.total = data.total || 0;
            } finally {
                this.loading = false;
            }
        },
        search() {
            this.anomalyOnly = false;
            this.query.page = 1;
            this.load();
        },
        loadAnomalous() {
            this.anomalyOnly = true;
            this.query.page = 1;
            this.load();
        },
        reset() {
            this.query = {
                mode: '', from: '', to: '', anomaly: null, minQuality: null,
                sort: 'startTime', order: 'desc', page: 1, size: 10
            };
            this.anomalyOnly = false;
            this.load();
        },
        async openDetail(row) {
            this.detail = await window.http.get('/matches/' + row.id);
            this.drawer = true;
        }
    }
};
