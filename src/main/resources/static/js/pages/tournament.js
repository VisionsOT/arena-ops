window.TournamentPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">赛制编排 · 瑞士轮（E4）</div>
                        <div class="page-sub">
                            32 人 5 轮：同分优先、不重复交手（硬约束）、轮空给最低分未轮空者、先后手差 ≤1；
                            破同分：积分 → Buchholz → SB → 种子号
                        </div>
                    </div>
                    <div class="page-head-right">
                        <el-button v-if="isAdmin" type="primary" @click="openCreate">新建赛事</el-button>
                        <el-button @click="loadList">刷新</el-button>
                    </div>
                </div>
                <el-table :data="tournaments" v-loading="loading" size="small">
                    <el-table-column prop="id" label="ID" width="60"/>
                    <el-table-column prop="name" label="赛事名称" min-width="170"/>
                    <el-table-column prop="format" label="赛制" width="80"/>
                    <el-table-column prop="totalRounds" label="总轮数" width="80"/>
                    <el-table-column prop="currentRound" label="已生成轮次" width="100"/>
                    <el-table-column prop="participantCount" label="参赛人数" width="90"/>
                    <el-table-column label="状态" width="100">
                        <template #default="{row}">
                            <el-tag :type="row.status === 'FINISHED' ? 'success' : 'warning'" size="small">
                                {{ row.status }}
                            </el-tag>
                        </template>
                    </el-table-column>
                    <el-table-column label="操作" width="220" fixed="right">
                        <template #default="{row}">
                            <el-button link type="primary" class="link-btn" @click="select(row)">查看</el-button>
                            <el-button v-if="isAdmin && row.status !== 'FINISHED' && row.currentRound < row.totalRounds"
                                       link type="success" class="link-btn" @click="generate(row)">生成下一轮</el-button>
                        </template>
                    </el-table-column>
                </el-table>
            </div>

            <template v-if="current">
                <div class="page-card">
                    <div class="page-head">
                        <div>
                            <div class="page-title">#{{ current.id }} {{ current.name }}</div>
                            <div class="page-sub">
                                状态 {{ current.status }} · 已生成 {{ current.currentRound }} / {{ current.totalRounds }} 轮 ·
                                {{ current.participantCount }} 人
                            </div>
                        </div>
                        <div class="page-head-right" v-if="isAdmin">
                            <el-button v-if="current.status !== 'FINISHED' && current.currentRound < current.totalRounds"
                                       type="primary" :loading="generating" @click="generate(current)">
                                生成第 {{ current.currentRound + 1 }} 轮
                            </el-button>
                        </div>
                    </div>
                </div>

                <div class="page-card">
                    <div class="page-title">配对与赛果</div>
                    <el-table :data="pairings" size="small" v-loading="loadingDetail">
                        <el-table-column prop="roundNo" label="轮次" width="65"/>
                        <el-table-column prop="boardNo" label="台号" width="65"/>
                        <el-table-column prop="playerAName" label="A 方（先手）" min-width="140"/>
                        <el-table-column label="B 方（后手）" min-width="140">
                            <template #default="{row}">{{ row.playerB ? row.playerBName : '轮空' }}</template>
                        </el-table-column>
                        <el-table-column label="结果" width="140">
                            <template #default="{row}">
                                <el-tag v-if="!row.playerB" type="info" size="small">轮空 1 分</el-tag>
                                <el-tag v-else-if="row.result === 0" type="warning" size="small">未录入</el-tag>
                                <el-tag v-else type="success" size="small">
                                    {{ row.result === 1 ? row.playerAName + ' 胜' : row.playerBName + ' 胜' }}
                                </el-tag>
                            </template>
                        </el-table-column>
                        <el-table-column label="录入赛果" width="150" v-if="isAdmin">
                            <template #default="{row}">
                                <template v-if="row.playerB && row.result === 0">
                                    <el-button size="small" type="success" plain @click="submitResult(row, 1)">A 胜</el-button>
                                    <el-button size="small" type="warning" plain @click="submitResult(row, 2)">B 胜</el-button>
                                </template>
                            </template>
                        </el-table-column>
                    </el-table>
                </div>

                <div class="page-card">
                    <div class="page-title">积分榜（破同分：积分 → Buchholz → SB → 种子）</div>
                    <el-table :data="standings" size="small" v-loading="loadingDetail">
                        <el-table-column prop="rank" label="名次" width="65"/>
                        <el-table-column prop="seed" label="种子" width="65"/>
                        <el-table-column prop="playerId" label="玩家 ID" width="85"/>
                        <el-table-column prop="nickname" label="玩家" min-width="120"/>
                        <el-table-column prop="points" label="积分" width="70"/>
                        <el-table-column prop="wins" label="胜" width="55"/>
                        <el-table-column prop="losses" label="负" width="55"/>
                        <el-table-column prop="byes" label="轮空" width="65"/>
                        <el-table-column prop="buchholz" label="Buchholz" width="100"/>
                        <el-table-column prop="sb" label="SB" width="80"/>
                        <el-table-column prop="sideBalance" label="先后手差" width="95"/>
                    </el-table>
                </div>
            </template>

            <el-dialog v-model="createVisible" title="新建瑞士轮赛事" width="500px">
                <el-form :model="createForm" label-width="100px">
                    <el-form-item label="赛事名称"><el-input v-model="createForm.name" maxlength="64"/></el-form-item>
                    <el-form-item label="总轮数"><el-input-number v-model="createForm.totalRounds" :min="1" :max="20" style="width:100%"/></el-form-item>
                    <el-form-item label="自动取人数"><el-input-number v-model="createForm.playerCount" :min="2" :max="64" style="width:100%"/></el-form-item>
                    <el-form-item label="指定玩家 ID">
                        <el-input v-model="createForm.playerIdsText" placeholder="可选，逗号分隔；为空则按 MMR 取前 N 名"/>
                    </el-form-item>
                    <el-form-item label="说明">
                        <span class="muted">参赛名单按种子顺序保存；第一轮按积分（全 0）+ 种子排序分组</span>
                    </el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="createVisible = false">取消</el-button>
                    <el-button type="primary" :loading="submitting" @click="submitCreate">创建</el-button>
                </template>
            </el-dialog>
        </div>
    `,
    data() {
        return {
            loading: false, loadingDetail: false, generating: false, submitting: false,
            tournaments: [], current: null, pairings: [], standings: [],
            createVisible: false,
            createForm: {name: '', totalRounds: 5, playerCount: 32, playerIdsText: ''}
        };
    },
    computed: {
        user() { return window.store.user || {}; },
        isAdmin() { return this.user.role === 'ADMIN'; }
    },
    mounted() { this.loadList(); },
    methods: {
        async loadList() {
            this.loading = true;
            try {
                this.tournaments = await window.http.get('/tournaments');
            } finally {
                this.loading = false;
            }
        },
        async select(row) {
            this.current = await window.http.get('/tournaments/' + row.id);
            await this.loadDetail();
        },
        async loadDetail() {
            if (!this.current) return;
            this.loadingDetail = true;
            try {
                this.pairings = await window.http.get('/tournaments/' + this.current.id + '/pairings');
                this.standings = await window.http.get('/tournaments/' + this.current.id + '/standings');
            } finally {
                this.loadingDetail = false;
            }
        },
        openCreate() {
            this.createForm = {name: '', totalRounds: 5, playerCount: 32, playerIdsText: ''};
            this.createVisible = true;
        },
        async submitCreate() {
            if (!this.createForm.name || !this.createForm.name.trim()) {
                ElementPlus.ElMessage.warning('请填写赛事名称');
                return;
            }
            const body = {
                name: this.createForm.name.trim(),
                totalRounds: this.createForm.totalRounds,
                playerCount: this.createForm.playerCount,
                format: 'SWISS'
            };
            if (this.createForm.playerIdsText && this.createForm.playerIdsText.trim()) {
                body.playerIds = this.createForm.playerIdsText.split(',')
                    .map(x => Number(x.trim())).filter(x => !isNaN(x) && x > 0);
            }
            this.submitting = true;
            try {
                const created = await window.http.post('/tournaments', body);
                ElementPlus.ElMessage.success('赛事已创建，参赛 ' + created.participantCount + ' 人');
                this.createVisible = false;
                await this.loadList();
                await this.select(created);
            } finally {
                this.submitting = false;
            }
        },
        async generate(row) {
            this.generating = true;
            try {
                const pairings = await window.http.post('/tournaments/' + row.id + '/rounds');
                ElementPlus.ElMessage.success('已生成第 ' + (pairings[0] ? pairings[0].roundNo : '') + ' 轮 ' +
                    pairings.length + ' 台配对');
                this.current = await window.http.get('/tournaments/' + row.id);
                await this.loadList();
                await this.loadDetail();
            } finally {
                this.generating = false;
            }
        },
        async submitResult(row, result) {
            await window.http.post('/tournaments/' + this.current.id + '/pairings/' + row.id + '/result',
                {result: result});
            ElementPlus.ElMessage.success('赛果已录入');
            this.current = await window.http.get('/tournaments/' + this.current.id);
            await this.loadList();
            await this.loadDetail();
        }
    }
};
