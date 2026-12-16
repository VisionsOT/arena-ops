window.PlayersPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">玩家管理</div>
                        <div class="page-sub">分页筛选（关键词 / 区服 / 状态 / MMR）、排序白名单、详情含最近对局与处罚记录</div>
                    </div>
                </div>
                <div class="filter-bar">
                    <el-input v-model="query.keyword" placeholder="昵称 / 游戏内 ID" clearable style="width: 190px"
                              @keyup.enter="search"/>
                    <el-select v-model="query.region" placeholder="区服" clearable style="width: 130px">
                        <el-option label="CN-EAST" value="CN-EAST"/>
                        <el-option label="CN-NORTH" value="CN-NORTH"/>
                        <el-option label="CN-SOUTH" value="CN-SOUTH"/>
                    </el-select>
                    <el-select v-model="query.status" placeholder="状态" clearable style="width: 110px">
                        <el-option label="正常" :value="1"/>
                        <el-option label="封禁" :value="0"/>
                    </el-select>
                    <el-input v-model.number="query.minMmr" placeholder="MMR 下限" clearable style="width: 110px"/>
                    <el-input v-model.number="query.maxMmr" placeholder="MMR 上限" clearable style="width: 110px"/>
                    <el-select v-model="query.sort" placeholder="排序" clearable style="width: 150px">
                        <el-option label="MMR" value="mmr"/>
                        <el-option label="总场次" value="matchesPlayed"/>
                        <el-option label="胜场" value="winCount"/>
                        <el-option label="被举报数" value="reportCount30d"/>
                        <el-option label="最近活跃" value="lastActiveAt"/>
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
                    <el-table-column prop="gameUid" label="游戏内 ID" width="110"/>
                    <el-table-column prop="nickname" label="昵称" min-width="110"/>
                    <el-table-column prop="region" label="区服" width="100"/>
                    <el-table-column prop="level" label="等级" width="70"/>
                    <el-table-column prop="mmr" label="MMR" width="90"/>
                    <el-table-column label="胜率" width="80">
                        <template #default="{row}">{{ pct(row.winRate) }}</template>
                    </el-table-column>
                    <el-table-column prop="matchesPlayed" label="场次" width="70"/>
                    <el-table-column prop="reportCount30d" label="被举报" width="80"/>
                    <el-table-column label="状态" width="150">
                        <template #default="{row}">
                            <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
                                {{ row.status === 1 ? '正常' : '封禁' }}
                            </el-tag>
                            <span v-if="row.status === 0 && row.bannedUntil" class="muted">
                                {{ row.bannedUntil }}
                            </span>
                        </template>
                    </el-table-column>
                    <el-table-column label="操作" width="220" fixed="right">
                        <template #default="{row}">
                            <el-button link type="primary" class="link-btn" @click="openDetail(row)">详情</el-button>
                            <template v-if="canWrite">
                                <el-button v-if="row.status === 1" link type="danger" class="link-btn"
                                           @click="openBan(row)">封禁</el-button>
                                <el-button v-else link type="success" class="link-btn"
                                           @click="unban(row)">解封</el-button>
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

            <el-drawer v-model="drawer" title="玩家详情" size="72%">
                <template v-if="detail">
                    <el-descriptions :column="3" border class="detail-descriptions">
                        <el-descriptions-item label="玩家 ID">{{ detail.id }}</el-descriptions-item>
                        <el-descriptions-item label="游戏内 ID">{{ detail.gameUid }}</el-descriptions-item>
                        <el-descriptions-item label="昵称">{{ detail.nickname }}</el-descriptions-item>
                        <el-descriptions-item label="区服">{{ detail.region }}</el-descriptions-item>
                        <el-descriptions-item label="等级">{{ detail.level }}</el-descriptions-item>
                        <el-descriptions-item label="MMR">{{ detail.mmr }}</el-descriptions-item>
                        <el-descriptions-item label="总场次">{{ detail.matchesPlayed }}</el-descriptions-item>
                        <el-descriptions-item label="胜场">{{ detail.winCount }}</el-descriptions-item>
                        <el-descriptions-item label="胜率">{{ pct(detail.winRate) }}</el-descriptions-item>
                        <el-descriptions-item label="近 30 天被举报">{{ detail.reportCount30d }}</el-descriptions-item>
                        <el-descriptions-item label="状态">
                            <el-tag :type="detail.status === 1 ? 'success' : 'danger'">
                                {{ detail.status === 1 ? '正常' : '封禁' }}
                            </el-tag>
                        </el-descriptions-item>
                        <el-descriptions-item label="封禁到期">{{ detail.bannedUntil || '-' }}</el-descriptions-item>
                    </el-descriptions>
                    <el-tabs>
                        <el-tab-pane label="最近对局">
                            <el-table :data="detail.recentMatches || []" size="small">
                                <el-table-column prop="matchId" label="对局" width="80"/>
                                <el-table-column prop="startTime" label="时间" width="160"/>
                                <el-table-column prop="mode" label="模式" width="80"/>
                                <el-table-column prop="team" label="队伍" width="70"/>
                                <el-table-column label="结果" width="70">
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
                                <el-table-column prop="accuracy" label="命中%" width="80"/>
                                <el-table-column prop="apm" label="APM" width="70"/>
                                <el-table-column prop="damage" label="输出" width="90"/>
                            </el-table>
                        </el-tab-pane>
                        <el-tab-pane :label="'处罚记录（' + punishments.length + '）'">
                            <el-table :data="punishments" size="small">
                                <el-table-column prop="id" label="ID" width="60"/>
                                <el-table-column prop="type" label="类型" width="80"/>
                                <el-table-column prop="reason" label="理由" min-width="180"/>
                                <el-table-column prop="startAt" label="开始" width="160"/>
                                <el-table-column prop="endAt" label="结束" width="160">
                                    <template #default="{row}">{{ row.endAt || '永久' }}</template>
                                </el-table-column>
                                <el-table-column label="状态" width="100">
                                    <template #default="{row}">
                                        <el-tag :type="row.status === 'ACTIVE' ? 'danger' : 'info'" size="small">
                                            {{ row.status }}
                                        </el-tag>
                                    </template>
                                </el-table-column>
                            </el-table>
                        </el-tab-pane>
                    </el-tabs>
                    <div style="margin-top:12px;" v-if="canWrite">
                        <el-button v-if="detail.status === 1" type="danger" plain @click="openBan(detail)">封禁该玩家</el-button>
                        <el-button v-else type="success" plain @click="unban(detail)">解封该玩家</el-button>
                    </div>
                </template>
            </el-drawer>

            <el-dialog v-model="banVisible" title="封禁玩家" width="460px">
                <el-form :model="banForm" label-width="80px">
                    <el-form-item label="玩家">
                        <span>{{ banTarget ? banTarget.nickname + '（#' + banTarget.id + '）' : '' }}</span>
                    </el-form-item>
                    <el-form-item label="封禁时长">
                        <el-select v-model="banForm.days" style="width:100%">
                            <el-option label="1 天" :value="1"/>
                            <el-option label="3 天" :value="3"/>
                            <el-option label="7 天" :value="7"/>
                            <el-option label="30 天" :value="30"/>
                            <el-option label="永久（仅管理员）" :value="0" :disabled="!isAdmin"/>
                        </el-select>
                    </el-form-item>
                    <el-form-item label="理由">
                        <el-input v-model="banForm.reason" type="textarea" :rows="3" maxlength="200"
                                  show-word-limit placeholder="请填写封禁理由（必填）"/>
                    </el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="banVisible = false">取消</el-button>
                    <el-button type="danger" :loading="submitting" @click="submitBan">确认封禁</el-button>
                </template>
            </el-dialog>
        </div>
    `,
    data() {
        return {
            loading: false,
            rows: [],
            total: 0,
            query: {
                keyword: '', region: '', status: null, minMmr: null, maxMmr: null,
                sort: 'mmr', order: 'desc', page: 1, size: 10
            },
            drawer: false,
            detail: null,
            punishments: [],
            banVisible: false,
            banTarget: null,
            banForm: {days: 7, reason: ''},
            submitting: false
        };
    },
    computed: {
        user() {
            return window.store.user || {};
        },
        isAdmin() {
            return this.user.role === 'ADMIN';
        },
        canWrite() {
            return this.user.role === 'ADMIN' || this.user.role === 'OPERATOR';
        }
    },
    mounted() {
        this.load();
    },
    methods: {
        pct(v) {
            if (v === null || v === undefined || v === '') return '-';
            return (Number(v) * 100).toFixed(1) + '%';
        },
        params() {
            const q = this.query;
            const p = {page: q.page, size: q.size};
            if (q.keyword) p.keyword = q.keyword;
            if (q.region) p.region = q.region;
            if (q.status !== null && q.status !== '' && q.status !== undefined) p.status = q.status;
            if (q.minMmr !== null && q.minMmr !== '' && q.minMmr !== undefined) p.minMmr = q.minMmr;
            if (q.maxMmr !== null && q.maxMmr !== '' && q.maxMmr !== undefined) p.maxMmr = q.maxMmr;
            if (q.sort) p.sort = q.sort;
            if (q.order) p.order = q.order;
            return p;
        },
        async load() {
            this.loading = true;
            try {
                const data = await window.http.get('/players', {params: this.params()});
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
            this.query = {
                keyword: '', region: '', status: null, minMmr: null, maxMmr: null,
                sort: 'mmr', order: 'desc', page: 1, size: 10
            };
            this.load();
        },
        async openDetail(row) {
            const id = row.id || row.playerId;
            try {
                this.detail = await window.http.get('/players/' + id);
                this.punishments = await window.http.get('/players/' + id + '/punishments');
                this.drawer = true;
            } catch (e) {
                // interceptor 已提示
            }
        },
        refreshDetail() {
            if (this.drawer && this.detail) {
                this.openDetail(this.detail);
            }
        },
        openBan(row) {
            this.banTarget = {id: row.id, nickname: row.nickname};
            this.banForm = {days: 7, reason: ''};
            this.banVisible = true;
        },
        async submitBan() {
            if (!this.banForm.reason || !this.banForm.reason.trim()) {
                ElementPlus.ElMessage.warning('请填写封禁理由');
                return;
            }
            this.submitting = true;
            try {
                await window.http.post('/players/' + this.banTarget.id + '/ban', this.banForm);
                ElementPlus.ElMessage.success('已封禁');
                this.banVisible = false;
                await this.load();
                this.refreshDetail();
            } finally {
                this.submitting = false;
            }
        },
        async unban(row) {
            try {
                await ElementPlus.ElMessageBox.confirm(
                    '确认解封玩家 ' + row.nickname + '？', '解封确认', {type: 'warning'});
            } catch (e) {
                return;
            }
            await window.http.post('/players/' + row.id + '/unban');
            ElementPlus.ElMessage.success('已解封');
            await this.load();
            this.refreshDetail();
        }
    }
};
