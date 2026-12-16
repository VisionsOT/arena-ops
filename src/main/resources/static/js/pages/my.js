window.MyPage = {
    template: `
        <div>
            <div class="page-card welcome-card">
                <div>
                    <div class="welcome-title">{{ user.nickname }} 的玩家空间</div>
                    <div class="welcome-sub">
                        账号 {{ user.username }} · 绑定玩家 #{{ user.playerId || '-' }} · 只能查看本人的战绩与处罚
                    </div>
                </div>
                <div>
                    <el-button @click="pwVisible = true">修改密码</el-button>
                </div>
            </div>

            <div class="page-card">
                <div class="page-head">
                    <div class="page-title">我的战绩（最近 20 场）</div>
                    <el-button @click="load">刷新</el-button>
                </div>
                <el-table :data="matches" v-loading="loading" size="small" stripe>
                    <el-table-column prop="matchId" label="对局 ID" width="85"/>
                    <el-table-column prop="startTime" label="时间" width="160"/>
                    <el-table-column prop="mode" label="模式" width="80"/>
                    <el-table-column prop="team" label="队伍" width="65"/>
                    <el-table-column label="结果" width="65">
                        <template #default="{row}">
                            <el-tag :type="row.result === 1 ? 'success' : 'info'" size="small">
                                {{ row.result === 1 ? '胜' : '负' }}
                            </el-tag>
                        </template>
                    </el-table-column>
                    <el-table-column prop="roleName" label="位置" width="90"/>
                    <el-table-column label="K/D/A" width="100">
                        <template #default="{row}">{{ row.kills }}/{{ row.deaths }}/{{ row.assists }}</template>
                    </el-table-column>
                    <el-table-column prop="kda" label="KDA" width="70"/>
                    <el-table-column prop="accuracy" label="命中%" width="80"/>
                    <el-table-column prop="apm" label="APM" width="70"/>
                    <el-table-column prop="damage" label="输出" width="90"/>
                    <el-table-column prop="gold" label="经济" width="80"/>
                </el-table>
            </div>

            <div class="page-card">
                <div class="page-title">我的处罚与申诉</div>
                <el-table :data="punishments" v-loading="loading" size="small">
                    <el-table-column prop="id" label="ID" width="60"/>
                    <el-table-column prop="type" label="类型" width="80"/>
                    <el-table-column prop="reason" label="理由" min-width="180"/>
                    <el-table-column prop="startAt" label="开始" width="160"/>
                    <el-table-column label="结束" width="160">
                        <template #default="{row}">{{ row.endAt || '永久' }}</template>
                    </el-table-column>
                    <el-table-column label="状态" width="100">
                        <template #default="{row}">
                            <el-tag :type="row.status === 'ACTIVE' ? 'danger' : 'info'" size="small">{{ row.status }}</el-tag>
                        </template>
                    </el-table-column>
                    <el-table-column label="操作" width="100">
                        <template #default="{row}">
                            <el-button v-if="row.status !== 'REVOKED'" link type="primary"
                                       @click="openAppeal(row)">提交申诉</el-button>
                        </template>
                    </el-table-column>
                </el-table>
                <div class="muted" style="margin-top:10px;">
                    申诉会生成 APPEAL 工单，由 ADMIN 二次复核；复核人不能与首次复核人相同。
                </div>
            </div>

            <el-dialog v-model="appealVisible" title="提交申诉" width="500px">
                <el-form :model="appealForm" label-width="80px">
                    <el-form-item label="处罚">
                        <span>#{{ appealForm.punishmentId }} {{ appealForm.type }} / {{ appealForm.reason }}</span>
                    </el-form-item>
                    <el-form-item label="标题">
                        <el-input v-model="appealForm.title" maxlength="100" placeholder="例如：对处罚有异议"/>
                    </el-form-item>
                    <el-form-item label="内容">
                        <el-input v-model="appealForm.content" type="textarea" :rows="4" maxlength="1000"
                                  show-word-limit placeholder="请说明申诉理由，便于复核"/>
                    </el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="appealVisible = false">取消</el-button>
                    <el-button type="primary" :loading="submitting" @click="submitAppeal">提交申诉</el-button>
                </template>
            </el-dialog>

            <el-dialog v-model="pwVisible" title="修改密码" width="420px">
                <el-form :model="pwForm" label-width="90px">
                    <el-form-item label="原密码">
                        <el-input v-model="pwForm.oldPassword" type="password" show-password/>
                    </el-form-item>
                    <el-form-item label="新密码">
                        <el-input v-model="pwForm.newPassword" type="password" show-password/>
                    </el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="pwVisible = false">取消</el-button>
                    <el-button type="primary" :loading="submitting" @click="submitPw">保存</el-button>
                </template>
            </el-dialog>
        </div>
    `,
    data() {
        return {
            loading: false, submitting: false,
            matches: [], punishments: [],
            appealVisible: false,
            appealForm: {punishmentId: null, type: '', reason: '', title: '', content: ''},
            pwVisible: false, pwForm: {oldPassword: '', newPassword: ''}
        };
    },
    computed: {
        user() { return window.store.user || {}; }
    },
    mounted() { this.load(); },
    methods: {
        async load() {
            this.loading = true;
            try {
                this.matches = await window.http.get('/my/matches', {params: {limit: 20}});
                this.punishments = await window.http.get('/my/punishments');
            } finally {
                this.loading = false;
            }
        },
        openAppeal(row) {
            this.appealForm = {
                punishmentId: row.id, type: row.type, reason: row.reason,
                title: '对处罚 #' + row.id + ' 有异议',
                content: ''
            };
            this.appealVisible = true;
        },
        async submitAppeal() {
            if (!this.appealForm.title || !this.appealForm.title.trim()) {
                ElementPlus.ElMessage.warning('请填写申诉标题');
                return;
            }
            if (!this.appealForm.content || !this.appealForm.content.trim()) {
                ElementPlus.ElMessage.warning('请填写申诉内容');
                return;
            }
            this.submitting = true;
            try {
                await window.http.post('/tickets', {
                    type: 'APPEAL', title: this.appealForm.title, content: this.appealForm.content,
                    punishmentId: this.appealForm.punishmentId
                });
                ElementPlus.ElMessage.success('申诉已提交，请等待复核');
                this.appealVisible = false;
                await this.load();
            } finally {
                this.submitting = false;
            }
        },
        async submitPw() {
            if (!this.pwForm.oldPassword || !this.pwForm.newPassword) {
                ElementPlus.ElMessage.warning('请填写原密码和新密码');
                return;
            }
            this.submitting = true;
            try {
                await window.http.put('/auth/password', this.pwForm);
                ElementPlus.ElMessage.success('密码已修改，请重新登录');
                this.pwVisible = false;
                window.store.user = null;
                this.$router.push('/login');
            } finally {
                this.submitting = false;
            }
        }
    }
};
