window.TicketsPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">工单中心（举报 / 申诉）</div>
                        <div class="page-sub">
                            状态机：OPEN → PROCESSING → RESOLVED / REJECTED；申诉由 ADMIN 二次复核，且复核人不能与首次复核人相同
                        </div>
                    </div>
                </div>
                <div class="filter-bar">
                    <el-select v-model="query.status" placeholder="状态" clearable style="width: 140px">
                        <el-option label="OPEN" value="OPEN"/>
                        <el-option label="PROCESSING" value="PROCESSING"/>
                        <el-option label="RESOLVED" value="RESOLVED"/>
                        <el-option label="REJECTED" value="REJECTED"/>
                    </el-select>
                    <el-select v-model="query.type" placeholder="类型" clearable style="width: 130px">
                        <el-option label="举报 REPORT" value="REPORT"/>
                        <el-option label="申诉 APPEAL" value="APPEAL"/>
                        <el-option label="其他 OTHER" value="OTHER"/>
                    </el-select>
                    <el-input v-model.number="query.playerId" placeholder="提交玩家 ID" clearable style="width: 130px"/>
                    <el-button type="primary" @click="search">查询</el-button>
                    <el-button @click="reset">重置</el-button>
                </div>
                <el-table :data="rows" v-loading="loading" size="small" stripe>
                    <el-table-column prop="id" label="ID" width="65"/>
                    <el-table-column prop="type" label="类型" width="90"/>
                    <el-table-column prop="title" label="标题" min-width="160" show-overflow-tooltip/>
                    <el-table-column prop="playerId" label="提交人 ID" width="90"/>
                    <el-table-column prop="playerNickname" label="提交人" width="110"/>
                    <el-table-column prop="priority" label="优先级" width="85"/>
                    <el-table-column label="状态" width="120">
                        <template #default="{row}">
                            <el-tag :type="statusType(row.status)" size="small">{{ row.status }}</el-tag>
                        </template>
                    </el-table-column>
                    <el-table-column prop="assigneeId" label="受理人" width="80"/>
                    <el-table-column prop="createdAt" label="创建时间" width="160"/>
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

            <el-drawer v-model="drawer" title="工单详情" size="60%">
                <template v-if="detail">
                    <el-descriptions :column="2" border class="detail-descriptions">
                        <el-descriptions-item label="工单 ID">{{ detail.id }}</el-descriptions-item>
                        <el-descriptions-item label="类型">{{ detail.type }}</el-descriptions-item>
                        <el-descriptions-item label="标题">{{ detail.title }}</el-descriptions-item>
                        <el-descriptions-item label="状态">
                            <el-tag :type="statusType(detail.status)">{{ detail.status }}</el-tag>
                        </el-descriptions-item>
                        <el-descriptions-item label="提交人">
                            #{{ detail.playerId }} {{ detail.playerNickname }}
                        </el-descriptions-item>
                        <el-descriptions-item label="被举报人">
                            {{ detail.targetPlayerId ? '#' + detail.targetPlayerId + ' ' + (detail.targetPlayerNickname || '') : '-' }}
                        </el-descriptions-item>
                        <el-descriptions-item label="关联处罚">{{ detail.punishmentId || '-' }}</el-descriptions-item>
                        <el-descriptions-item label="关联对局">{{ detail.matchId || '-' }}</el-descriptions-item>
                        <el-descriptions-item label="首次复核人">{{ detail.firstReviewerId || '-' }}</el-descriptions-item>
                        <el-descriptions-item label="当前复核人">{{ detail.reviewerId || '-' }}</el-descriptions-item>
                        <el-descriptions-item label="受理人">{{ detail.assigneeId || '-' }}</el-descriptions-item>
                        <el-descriptions-item label="创建时间">{{ detail.createdAt }}</el-descriptions-item>
                    </el-descriptions>
                    <div class="page-card">
                        <div class="page-title" style="font-size:14px;">内容</div>
                        <div style="white-space:pre-wrap;">{{ detail.content }}</div>
                    </div>
                    <div class="page-card" v-if="detail.reply">
                        <div class="page-title" style="font-size:14px;">处理结果</div>
                        <div style="white-space:pre-wrap;">{{ detail.reply }}</div>
                    </div>
                    <div class="tag-list">
                        <el-button v-if="detail.status === 'OPEN' || detail.status === 'PROCESSING'"
                                   type="primary" :loading="submitting" @click="assign">接单</el-button>
                        <template v-if="detail.type !== 'APPEAL' && detail.status === 'PROCESSING'">
                            <el-button type="success" @click="openReply('resolve')">处理完成</el-button>
                        </template>
                        <el-button v-if="detail.type !== 'APPEAL' && (detail.status === 'OPEN' || detail.status === 'PROCESSING')"
                                   type="warning" @click="openReply('reject')">驳回</el-button>
                        <el-button v-if="detail.type === 'APPEAL' && isAdmin && (detail.status === 'OPEN' || detail.status === 'PROCESSING')"
                                   type="danger" @click="openAppeal">二次复核</el-button>
                    </div>
                </template>
            </el-drawer>

            <el-dialog v-model="replyVisible" :title="replyType === 'resolve' ? '处理完成' : '驳回工单'" width="460px">
                <el-form label-width="80px">
                    <el-form-item label="回复内容">
                        <el-input v-model="replyText" type="textarea" :rows="3" maxlength="500" show-word-limit/>
                    </el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="replyVisible = false">取消</el-button>
                    <el-button :type="replyType === 'resolve' ? 'success' : 'warning'" :loading="submitting"
                               @click="submitReply">提交</el-button>
                </template>
            </el-dialog>

            <el-dialog v-model="appealVisible" title="申诉二次复核" width="500px">
                <el-form label-width="90px">
                    <el-form-item label="复核结论">
                        <el-select v-model="appealForm.decision" style="width:100%">
                            <el-option label="撤销处罚 REVOKE" value="REVOKE"/>
                            <el-option label="维持原处罚 MAINTAIN" value="MAINTAIN"/>
                        </el-select>
                    </el-form-item>
                    <el-form-item label="复核理由">
                        <el-input v-model="appealForm.reason" type="textarea" :rows="3" maxlength="500"
                                  show-word-limit placeholder="不少于 10 字"/>
                    </el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="appealVisible = false">取消</el-button>
                    <el-button type="danger" :loading="submitting" @click="submitAppeal">提交复核</el-button>
                </template>
            </el-dialog>
        </div>
    `,
    data() {
        return {
            loading: false, submitting: false,
            rows: [], total: 0,
            query: {status: '', type: '', playerId: null, page: 1, size: 10},
            drawer: false, detail: null,
            replyVisible: false, replyType: 'resolve', replyText: '',
            appealVisible: false, appealForm: {decision: 'REVOKE', reason: ''}
        };
    },
    computed: {
        user() { return window.store.user || {}; },
        isAdmin() { return this.user.role === 'ADMIN'; }
    },
    mounted() { this.load(); },
    methods: {
        statusType(s) {
            return {OPEN: 'warning', PROCESSING: 'primary', RESOLVED: 'success', REJECTED: 'info', CLOSED: 'info'}[s] || 'info';
        },
        params() {
            const q = this.query;
            const p = {page: q.page, size: q.size};
            if (q.status) p.status = q.status;
            if (q.type) p.type = q.type;
            if (q.playerId !== null && q.playerId !== '' && q.playerId !== undefined) p.playerId = q.playerId;
            return p;
        },
        async load() {
            this.loading = true;
            try {
                const data = await window.http.get('/tickets', {params: this.params()});
                this.rows = data.list || [];
                this.total = data.total || 0;
            } finally {
                this.loading = false;
            }
        },
        search() { this.query.page = 1; this.load(); },
        reset() { this.query = {status: '', type: '', playerId: null, page: 1, size: 10}; this.load(); },
        async openDetail(row) {
            this.detail = await window.http.get('/tickets/' + row.id);
            this.drawer = true;
        },
        refreshDetail() {
            if (this.drawer && this.detail) this.openDetail(this.detail);
        },
        async assign() {
            this.submitting = true;
            try {
                this.detail = await window.http.post('/tickets/' + this.detail.id + '/assign', {});
                ElementPlus.ElMessage.success('已接单');
                await this.load();
            } finally {
                this.submitting = false;
            }
        },
        openReply(type) {
            this.replyType = type;
            this.replyText = '';
            this.replyVisible = true;
        },
        async submitReply() {
            this.submitting = true;
            try {
                const action = this.replyType === 'resolve' ? 'resolve' : 'reject';
                this.detail = await window.http.post('/tickets/' + this.detail.id + '/' + action,
                    {reply: this.replyText});
                ElementPlus.ElMessage.success('已提交');
                this.replyVisible = false;
                await this.load();
            } finally {
                this.submitting = false;
            }
        },
        openAppeal() {
            this.appealForm = {decision: 'REVOKE', reason: ''};
            this.appealVisible = true;
        },
        async submitAppeal() {
            if (!this.appealForm.reason || this.appealForm.reason.trim().length < 10) {
                ElementPlus.ElMessage.warning('复核理由需不少于 10 字');
                return;
            }
            this.submitting = true;
            try {
                this.detail = await window.http.post('/tickets/' + this.detail.id + '/appeal-review', this.appealForm);
                ElementPlus.ElMessage.success('二次复核完成');
                this.appealVisible = false;
                await this.load();
            } finally {
                this.submitting = false;
            }
        }
    }
};
