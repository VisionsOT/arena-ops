window.RiskPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">风控任务</div>
                        <div class="page-sub">
                            批量扫描 → 风险任务（PENDING）→ 人工复核确认/驳回 → 自动生成处罚与通知；分数可拆解到 F1~F8
                        </div>
                    </div>
                    <div class="page-head-right" v-if="canScan">
                        <el-select v-model="scan.model" style="width: 250px">
                            <el-option v-for="m in riskMethods" :key="m.code"
                                       :label="methodLabel(m) + ' / ' + m.code" :value="m.code"
                                       :disabled="methodDisabled(m)"/>
                        </el-select>
                        <el-input v-model="scan.datasetVersion" placeholder="数据集版本（可空）" clearable
                                  style="width: 160px"/>
                        <el-input v-model.number="scan.threshold" placeholder="阈值覆盖（可空）" clearable
                                  style="width: 140px"/>
                        <el-button type="primary" :loading="scanning" @click="runScan">扫描并生成任务</el-button>
                    </div>
                </div>
                <div class="filter-bar">
                    <el-select v-model="query.status" placeholder="状态" clearable style="width: 130px">
                        <el-option label="待复核 PENDING" value="PENDING"/>
                        <el-option label="已确认 CONFIRMED" value="CONFIRMED"/>
                        <el-option label="已驳回 REJECTED" value="REJECTED"/>
                        <el-option label="已过期 EXPIRED" value="EXPIRED"/>
                    </el-select>
                    <el-select v-model="query.model" placeholder="模型" clearable style="width: 130px">
                        <el-option label="加权" value="WEIGHTED"/>
                        <el-option label="逻辑回归" value="LOGISTIC"/>
                        <el-option label="规则" value="RULE"/>
                    </el-select>
                    <el-input v-model.number="query.minScore" placeholder="最低分" clearable style="width: 110px"/>
                    <el-input v-model.number="query.playerId" placeholder="玩家 ID" clearable style="width: 110px"/>
                    <el-button type="primary" @click="search">查询</el-button>
                    <el-button @click="reset">重置</el-button>
                </div>
                <el-table :data="rows" v-loading="loading" size="small" stripe>
                    <el-table-column prop="id" label="ID" width="65"/>
                    <el-table-column prop="playerId" label="玩家 ID" width="80"/>
                    <el-table-column prop="playerNickname" label="玩家" width="110"/>
                    <el-table-column prop="score" label="风险分" width="90"/>
                    <el-table-column prop="modelType" label="模型" width="100"/>
                    <el-table-column prop="ruleCode" label="主触发规则" width="100"/>
                    <el-table-column label="状态" width="110">
                        <template #default="{row}">
                            <el-tag :type="statusType(row.status)" size="small">{{ row.status }}</el-tag>
                        </template>
                    </el-table-column>
                    <el-table-column prop="createdAt" label="创建时间" width="160"/>
                    <el-table-column prop="handleReason" label="复核理由" min-width="160" show-overflow-tooltip/>
                    <el-table-column label="操作" width="200" fixed="right">
                        <template #default="{row}">
                            <el-button link type="primary" class="link-btn" @click="openDetail(row)">详情</el-button>
                            <template v-if="row.status === 'PENDING' && canReview">
                                <el-button link type="success" class="link-btn" @click="openConfirm(row)">确认</el-button>
                                <el-button link type="warning" class="link-btn" @click="openReject(row)">驳回</el-button>
                            </template>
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

            <el-drawer v-model="drawer" title="风险任务详情" size="72%">
                <template v-if="detail">
                    <el-descriptions :column="3" border class="detail-descriptions">
                        <el-descriptions-item label="任务 ID">{{ detail.task.id }}</el-descriptions-item>
                        <el-descriptions-item label="玩家">
                            #{{ detail.task.playerId }} {{ detail.task.playerNickname }}
                        </el-descriptions-item>
                        <el-descriptions-item label="模型 / 分数">
                            {{ detail.task.modelType }} / {{ detail.task.score }}
                        </el-descriptions-item>
                        <el-descriptions-item label="主触发规则">{{ detail.task.ruleCode }}</el-descriptions-item>
                        <el-descriptions-item label="状态">{{ detail.task.status }}</el-descriptions-item>
                        <el-descriptions-item label="复核人">{{ detail.task.handledBy || '-' }}</el-descriptions-item>
                        <el-descriptions-item label="复核理由" :span="3">{{ detail.task.handleReason || '-' }}</el-descriptions-item>
                    </el-descriptions>
                    <el-tabs>
                        <el-tab-pane label="特征拆解（F1~F8）">
                            <el-table :data="featureRows" size="small" class="feature-table">
                                <el-table-column prop="code" label="规则" width="60"/>
                                <el-table-column prop="name" label="特征" min-width="150"/>
                                <el-table-column prop="raw" label="原始值" width="120"/>
                                <el-table-column prop="normalized" label="归一化(0~100)" width="130"/>
                                <el-table-column prop="contribution" label="贡献分" width="110"/>
                            </el-table>
                            <div class="muted" style="margin-top:8px;">
                                WEIGHTED 贡献 = 权重 × 归一化分 / 100；LOGISTIC 贡献 = coef × 标准化特征（logit 贡献）。
                            </div>
                        </el-tab-pane>
                        <el-tab-pane label="证据（近期对局）">
                            <el-descriptions :column="2" border class="detail-descriptions" v-if="detail.evidence">
                                <el-descriptions-item label="玩家">{{ detail.evidence.nickname }}</el-descriptions-item>
                                <el-descriptions-item label="对局数">{{ detail.evidence.matchesPlayed }}</el-descriptions-item>
                                <el-descriptions-item label="近 30 天被举报">{{ detail.evidence.reportCount30d }}</el-descriptions-item>
                                <el-descriptions-item label="模型 / 阈值">
                                    {{ detail.evidence.model }} / {{ detail.evidence.threshold }}
                                </el-descriptions-item>
                            </el-descriptions>
                            <el-table :data="(detail.evidence && detail.evidence.recentMatches) || []" size="small">
                                <el-table-column prop="matchId" label="对局 ID" width="90"/>
                                <el-table-column prop="result" label="结果" width="70"/>
                                <el-table-column prop="accuracy" label="命中%" width="90"/>
                                <el-table-column prop="apm" label="APM" width="80"/>
                                <el-table-column prop="deaths" label="死亡" width="70"/>
                                <el-table-column prop="damage" label="输出" width="100"/>
                            </el-table>
                        </el-tab-pane>
                        <el-tab-pane label="JSON 快照">
                            <div class="json-block">{{ jsonPretty(detail.features) }}</div>
                            <div class="json-block" style="margin-top:10px;">{{ jsonPretty(detail.evidence) }}</div>
                        </el-tab-pane>
                    </el-tabs>
                    <div style="margin-top:14px;" v-if="detail.task.status === 'PENDING' && canReview">
                        <el-button type="success" @click="openConfirm(detail.task)">确认并生成处罚</el-button>
                        <el-button type="warning" @click="openReject(detail.task)">驳回</el-button>
                    </div>
                    <el-descriptions v-if="detail.punishment" :column="2" border style="margin-top:14px;">
                        <el-descriptions-item label="关联处罚">
                            #{{ detail.punishment.id }} {{ detail.punishment.type }} / {{ detail.punishment.status }}
                        </el-descriptions-item>
                        <el-descriptions-item label="处罚理由">{{ detail.punishment.reason }}</el-descriptions-item>
                    </el-descriptions>
                </template>
            </el-drawer>

            <el-dialog v-model="confirmVisible" title="确认风险任务" width="520px">
                <el-form :model="confirmForm" label-width="90px">
                    <el-form-item label="玩家">
                        <span>#{{ confirmTarget && confirmTarget.playerId }} {{ confirmTarget && confirmTarget.playerNickname }}</span>
                    </el-form-item>
                    <el-form-item label="处罚类型">
                        <el-select v-model="confirmForm.type" style="width:100%">
                            <el-option label="封禁 BAN" value="BAN"/>
                            <el-option label="警告 WARN" value="WARN"/>
                            <el-option label="信用扣分 CREDIT" value="CREDIT"/>
                        </el-select>
                    </el-form-item>
                    <el-form-item label="封禁天数" v-if="confirmForm.type === 'BAN'">
                        <el-select v-model="confirmForm.days" style="width:100%">
                            <el-option label="1 天" :value="1"/>
                            <el-option label="3 天" :value="3"/>
                            <el-option label="7 天" :value="7"/>
                            <el-option label="30 天" :value="30"/>
                            <el-option label="永久（仅管理员）" :value="0" :disabled="!isAdmin"/>
                        </el-select>
                    </el-form-item>
                    <el-form-item label="复核理由">
                        <el-input v-model="confirmForm.reason" type="textarea" :rows="3" maxlength="200"
                                  show-word-limit placeholder="不少于 10 字，将写入 risk_task.handle_reason"/>
                    </el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="confirmVisible = false">取消</el-button>
                    <el-button type="primary" :loading="submitting" @click="submitConfirm">确认</el-button>
                </template>
            </el-dialog>

            <el-dialog v-model="rejectVisible" title="驳回风险任务" width="460px">
                <el-form label-width="80px">
                    <el-form-item label="驳回理由">
                        <el-input v-model="rejectReason" type="textarea" :rows="3" maxlength="200"
                                  show-word-limit placeholder="不少于 10 字，驳回结论会作为人工标注留痕"/>
                    </el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="rejectVisible = false">取消</el-button>
                    <el-button type="warning" :loading="submitting" @click="submitReject">确认驳回</el-button>
                </template>
            </el-dialog>
        </div>
    `,
    data() {
        return {
            loading: false, scanning: false, submitting: false,
            rows: [], total: 0,
            query: {status: 'PENDING', model: '', minScore: null, playerId: null, page: 1, size: 10},
            scan: {model: 'WEIGHTED', datasetVersion: '', threshold: null},
            riskMethods: [
                {code: 'RULE', name: '规则基线', scope: 'GENERAL', status: 'ACTIVE'},
                {code: 'WEIGHTED', name: '加权模型', scope: 'GENERAL', status: 'ACTIVE'},
                {code: 'LOGISTIC', name: '逻辑回归模型', scope: 'GENERAL', status: 'ACTIVE'},
                {code: 'LOL_RISK_FEATURES', name: 'LoL 风控特征包', scope: 'GAME_SPECIFIC',
                    gameCode: 'LOL', status: 'PLANNED'}
            ],
            drawer: false, detail: null,
            confirmVisible: false, confirmTarget: null,
            confirmForm: {type: 'BAN', days: 7, reason: ''},
            rejectVisible: false, rejectTarget: null, rejectReason: ''
        };
    },
    computed: {
        user() { return window.store.user || {}; },
        isAdmin() { return this.user.role === 'ADMIN'; },
        canScan() { return this.user.role === 'ADMIN' || this.user.role === 'ANALYST'; },
        canReview() { return this.user.role === 'ADMIN' || this.user.role === 'ANALYST' || this.user.role === 'OPERATOR'; },
        featureRows() {
            const f = (this.detail && this.detail.features) || {};
            const raw = f.raw || {};
            const norm = f.normalized || {};
            const contrib = f.contributions || {};
            const names = {
                F1: '命中率 z-score', F2: '操作稳定性（APM 方差）', F3: '胜率跃迁',
                F4: '关键局 / 高光局提升', F5: '事件间隔熵代理', F6: '账号资历（天数）',
                F7: '举报密度', F8: '效能异常（演员特征）'
            };
            return ['F1', 'F2', 'F3', 'F4', 'F5', 'F6', 'F7', 'F8'].map(code => ({
                code: code,
                name: names[code],
                raw: raw[code] === undefined ? '-' : Number(raw[code]).toFixed(4),
                normalized: norm[code] === undefined ? '-' : Number(norm[code]).toFixed(2),
                contribution: contrib[code] === undefined ? '-' : Number(contrib[code]).toFixed(3)
            }));
        }
    },
    mounted() {
        this.load();
        this.loadMethods();
    },
    methods: {
        jsonPretty: window.jsonPretty,
        methodLabel: window.methodLabel,
        methodDisabled: window.methodDisabled,
        async loadMethods() {
            this.riskMethods = await window.loadGameMethods('LOL', 'RISK', this.riskMethods);
        },
        statusType(s) {
            return {PENDING: 'warning', CONFIRMED: 'danger', REJECTED: 'info', EXPIRED: 'info'}[s] || 'info';
        },
        params() {
            const q = this.query;
            const p = {page: q.page, size: q.size};
            if (q.status) p.status = q.status;
            if (q.model) p.model = q.model;
            if (q.minScore !== null && q.minScore !== '' && q.minScore !== undefined) p.minScore = q.minScore;
            if (q.playerId !== null && q.playerId !== '' && q.playerId !== undefined) p.playerId = q.playerId;
            return p;
        },
        async load() {
            this.loading = true;
            try {
                const data = await window.http.get('/risk/tasks', {params: this.params()});
                this.rows = data.list || [];
                this.total = data.total || 0;
            } finally {
                this.loading = false;
            }
        },
        search() {
            this.query.page = 1;
            this.load();
        },
        reset() {
            this.query = {status: '', model: '', minScore: null, playerId: null, page: 1, size: 10};
            this.load();
        },
        async runScan() {
            this.scanning = true;
            try {
                const body = {model: this.scan.model};
                if (this.scan.datasetVersion) body.datasetVersion = this.scan.datasetVersion;
                if (this.scan.threshold !== null && this.scan.threshold !== '' && this.scan.threshold !== undefined) {
                    body.threshold = this.scan.threshold;
                }
                const res = await window.http.post('/risk/scan', body);
                ElementPlus.ElMessage.success(
                    '扫描 ' + res.scanned + ' 人，命中 ' + res.flagged + ' 人，新建任务 ' + res.created +
                    ' 个，跳过 ' + res.skipped + ' 个（已有 PENDING）');
                this.query.status = 'PENDING';
                this.query.page = 1;
                await this.load();
            } finally {
                this.scanning = false;
            }
        },
        async openDetail(row) {
            this.detail = await window.http.get('/risk/tasks/' + row.id);
            this.drawer = true;
        },
        refreshDetail() {
            if (this.drawer && this.detail) {
                this.openDetail(this.detail.task);
            }
        },
        openConfirm(row) {
            this.confirmTarget = row;
            this.confirmForm = {type: 'BAN', days: 7, reason: ''};
            this.confirmVisible = true;
        },
        async submitConfirm() {
            if (!this.confirmForm.reason || this.confirmForm.reason.trim().length < 10) {
                ElementPlus.ElMessage.warning('复核理由需不少于 10 字');
                return;
            }
            this.submitting = true;
            try {
                await window.http.post('/risk/tasks/' + this.confirmTarget.id + '/confirm', this.confirmForm);
                ElementPlus.ElMessage.success('已确认并生成处罚');
                this.confirmVisible = false;
                await this.load();
                this.refreshDetail();
            } finally {
                this.submitting = false;
            }
        },
        openReject(row) {
            this.rejectTarget = row;
            this.rejectReason = '';
            this.rejectVisible = true;
        },
        async submitReject() {
            if (!this.rejectReason || this.rejectReason.trim().length < 10) {
                ElementPlus.ElMessage.warning('驳回理由需不少于 10 字');
                return;
            }
            this.submitting = true;
            try {
                await window.http.post('/risk/tasks/' + this.rejectTarget.id + '/reject', {reason: this.rejectReason});
                ElementPlus.ElMessage.success('已驳回');
                this.rejectVisible = false;
                await this.load();
                this.refreshDetail();
            } finally {
                this.submitting = false;
            }
        }
    }
};
