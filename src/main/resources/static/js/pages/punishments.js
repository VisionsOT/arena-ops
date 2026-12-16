window.PunishmentsPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">处罚记录</div>
                        <div class="page-sub">
                            封禁 / 警告 / 信用扣分；同一玩家同一时间只允许一条 ACTIVE 处罚；永久封禁需管理员
                        </div>
                    </div>
                    <div class="page-head-right">
                        <el-button v-if="canCreate" type="primary" @click="openCreate">新建处罚</el-button>
                    </div>
                </div>
                <div class="filter-bar">
                    <el-input v-model.number="query.playerId" placeholder="玩家 ID" clearable style="width: 120px"/>
                    <el-select v-model="query.type" placeholder="类型" clearable style="width: 120px">
                        <el-option label="封禁 BAN" value="BAN"/>
                        <el-option label="警告 WARN" value="WARN"/>
                        <el-option label="信用扣分 CREDIT" value="CREDIT"/>
                    </el-select>
                    <el-select v-model="query.status" placeholder="状态" clearable style="width: 130px">
                        <el-option label="生效 ACTIVE" value="ACTIVE"/>
                        <el-option label="已到期 EXPIRED" value="EXPIRED"/>
                        <el-option label="已撤销 REVOKED" value="REVOKED"/>
                    </el-select>
                    <el-button type="primary" @click="search">查询</el-button>
                    <el-button @click="reset">重置</el-button>
                </div>
                <el-table :data="rows" v-loading="loading" size="small" stripe>
                    <el-table-column prop="id" label="ID" width="70"/>
                    <el-table-column prop="playerId" label="玩家 ID" width="85"/>
                    <el-table-column prop="playerNickname" label="玩家" width="110"/>
                    <el-table-column prop="type" label="类型" width="85"/>
                    <el-table-column prop="reason" label="理由" min-width="190" show-overflow-tooltip/>
                    <el-table-column prop="startAt" label="开始" width="160"/>
                    <el-table-column label="结束" width="160">
                        <template #default="{row}">{{ row.endAt || '永久' }}</template>
                    </el-table-column>
                    <el-table-column label="状态" width="100">
                        <template #default="{row}">
                            <el-tag :type="row.status === 'ACTIVE' ? 'danger' : 'info'" size="small">{{ row.status }}</el-tag>
                        </template>
                    </el-table-column>
                    <el-table-column prop="operatorId" label="执行人" width="80"/>
                    <el-table-column label="操作" width="90" fixed="right">
                        <template #default="{row}">
                            <el-button v-if="isAdmin && row.status === 'ACTIVE'" link type="danger"
                                       @click="openRevoke(row)">撤销</el-button>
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

            <el-dialog v-model="createVisible" title="新建处罚" width="480px">
                <el-form :model="createForm" label-width="90px">
                    <el-form-item label="玩家 ID"><el-input v-model.number="createForm.playerId" placeholder="玩家 ID"/></el-form-item>
                    <el-form-item label="类型">
                        <el-select v-model="createForm.type" style="width:100%">
                            <el-option label="封禁 BAN" value="BAN"/>
                            <el-option label="警告 WARN" value="WARN"/>
                            <el-option label="信用扣分 CREDIT" value="CREDIT"/>
                        </el-select>
                    </el-form-item>
                    <el-form-item label="封禁天数" v-if="createForm.type === 'BAN'">
                        <el-select v-model="createForm.days" style="width:100%">
                            <el-option label="1 天" :value="1"/>
                            <el-option label="3 天" :value="3"/>
                            <el-option label="7 天" :value="7"/>
                            <el-option label="30 天" :value="30"/>
                            <el-option label="永久（仅管理员）" :value="0" :disabled="!isAdmin"/>
                        </el-select>
                    </el-form-item>
                    <el-form-item label="理由">
                        <el-input v-model="createForm.reason" type="textarea" :rows="3" maxlength="200" show-word-limit/>
                    </el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="createVisible = false">取消</el-button>
                    <el-button type="primary" :loading="submitting" @click="submitCreate">提交</el-button>
                </template>
            </el-dialog>

            <el-dialog v-model="revokeVisible" title="撤销处罚" width="460px">
                <el-form label-width="80px">
                    <el-form-item label="处罚"><span>#{{ revokeTarget && revokeTarget.id }} {{ revokeTarget && revokeTarget.type }}</span></el-form-item>
                    <el-form-item label="撤销理由">
                        <el-input v-model="revokeReason" type="textarea" :rows="3" maxlength="255" show-word-limit/>
                    </el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="revokeVisible = false">取消</el-button>
                    <el-button type="danger" :loading="submitting" @click="submitRevoke">确认撤销</el-button>
                </template>
            </el-dialog>
        </div>
    `,
    data() {
        return {
            loading: false, submitting: false,
            rows: [], total: 0,
            query: {playerId: null, type: '', status: '', page: 1, size: 10},
            createVisible: false,
            createForm: {playerId: null, type: 'BAN', days: 7, reason: ''},
            revokeVisible: false, revokeTarget: null, revokeReason: ''
        };
    },
    computed: {
        user() { return window.store.user || {}; },
        isAdmin() { return this.user.role === 'ADMIN'; },
        canCreate() { return this.user.role === 'ADMIN' || this.user.role === 'OPERATOR'; }
    },
    mounted() { this.load(); },
    methods: {
        params() {
            const q = this.query;
            const p = {page: q.page, size: q.size};
            if (q.playerId !== null && q.playerId !== '' && q.playerId !== undefined) p.playerId = q.playerId;
            if (q.type) p.type = q.type;
            if (q.status) p.status = q.status;
            return p;
        },
        async load() {
            this.loading = true;
            try {
                const data = await window.http.get('/punishments', {params: this.params()});
                this.rows = data.list || [];
                this.total = data.total || 0;
            } finally {
                this.loading = false;
            }
        },
        search() { this.query.page = 1; this.load(); },
        reset() { this.query = {playerId: null, type: '', status: '', page: 1, size: 10}; this.load(); },
        openCreate() {
            this.createForm = {playerId: null, type: 'BAN', days: 7, reason: ''};
            this.createVisible = true;
        },
        async submitCreate() {
            if (!this.createForm.playerId) {
                ElementPlus.ElMessage.warning('请填写玩家 ID');
                return;
            }
            if (!this.createForm.reason || !this.createForm.reason.trim()) {
                ElementPlus.ElMessage.warning('请填写处罚理由');
                return;
            }
            this.submitting = true;
            try {
                await window.http.post('/punishments', this.createForm);
                ElementPlus.ElMessage.success('处罚已创建');
                this.createVisible = false;
                await this.load();
            } finally {
                this.submitting = false;
            }
        },
        openRevoke(row) {
            this.revokeTarget = row;
            this.revokeReason = '';
            this.revokeVisible = true;
        },
        async submitRevoke() {
            if (!this.revokeReason || !this.revokeReason.trim()) {
                ElementPlus.ElMessage.warning('请填写撤销理由');
                return;
            }
            this.submitting = true;
            try {
                await window.http.post('/punishments/' + this.revokeTarget.id + '/revoke', {reason: this.revokeReason});
                ElementPlus.ElMessage.success('处罚已撤销');
                this.revokeVisible = false;
                await this.load();
            } finally {
                this.submitting = false;
            }
        }
    }
};
