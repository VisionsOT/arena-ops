window.DashboardPage = {
    template: `
        <div>
            <div class="page-card welcome-card dash-hero">
                <div class="dash-hero-main">
                    <div class="dash-eyebrow">// ARENA OPS · {{ roleLabel(user.role) }} · 本地工作台</div>
                    <div class="welcome-title">你好，{{ user.nickname }}（{{ roleLabel(user.role) }}）</div>
                    <div class="welcome-sub" v-if="isPlayer">
                        这里可以查看你的对局战绩、处罚记录与站内通知；有异议可到「我的空间」提交申诉。
                    </div>
                    <div class="welcome-sub" v-else>
                        通用运营底座（玩家 / 对局 / 风控 / 处罚 / 工单 / 经济 / 赛制）+ 管理员数据导入 +
                        LoL 适配层（原始 matches / 方法目录 / LOL_ROLE_BALANCE）。
                    </div>
                    <div class="dash-chips">
                        <span class="dash-chip">GENERAL 12</span>
                        <span class="dash-chip">LOL 专属 3</span>
                        <span class="dash-chip">数据集导入</span>
                        <span class="dash-chip">MySQL 8 · 单 jar</span>
                    </div>
                </div>
                <div class="dash-hero-actions">
                    <el-button v-if="isPlayer" type="primary" @click="$router.push('/my')">进入我的空间</el-button>
                    <template v-else>
                        <el-button v-if="canAdmin" type="primary" @click="$router.push('/data-center')">数据导入</el-button>
                        <el-button v-if="canAnalyst" @click="$router.push('/experiments')">匹配实验台</el-button>
                        <el-button v-if="canOps" @click="$router.push('/risk')">风控任务</el-button>
                    </template>
                </div>
            </div>

            <div class="stat-grid" :class="{'stat-grid-player': isPlayer}">
                <div class="stat-card" v-for="c in cardList" :key="c.label">
                    <div class="stat-label">{{ c.label }}</div>
                    <div class="stat-value">{{ c.value }}</div>
                    <div class="stat-hint">{{ c.hint }}</div>
                </div>
            </div>

            <div class="page-card dash-quick-card">
                <div class="dash-section-head">
                    <div class="page-title">功能入口</div>
                    <div class="page-sub">按当前角色展示可用的常用模块</div>
                </div>
                <div class="quick-grid">
                    <div class="quick-item" v-for="q in quickLinks" :key="q.path" @click="$router.push(q.path)">
                        <div class="quick-code">{{ q.code }}</div>
                        <div class="quick-body">
                            <div class="quick-title">{{ q.title }}<span class="quick-tag">{{ q.tag }}</span></div>
                            <div class="quick-desc">{{ q.desc }}</div>
                        </div>
                        <div class="quick-arrow">→</div>
                    </div>
                </div>
            </div>

            <template v-if="!isPlayer">
                <div class="two-col">
                    <div class="page-card">
                        <div class="page-title">匹配质量趋势（近 30 天）</div>
                        <div ref="qualityChart" class="chart-box"></div>
                    </div>
                    <div class="page-card">
                        <div class="page-title">封禁趋势（按处罚创建日）</div>
                        <div ref="banChart" class="chart-box"></div>
                    </div>
                </div>
                <div class="two-col">
                    <div class="page-card">
                        <div class="page-title">作弊分型（E2 评测标签）</div>
                        <div ref="cheatChart" class="chart-box small"></div>
                    </div>
                    <div class="page-card">
                        <div class="page-title">最新实验 / 经济批次</div>
                        <el-descriptions :column="1" border v-if="summary.latestExperiment">
                            <el-descriptions-item label="最新匹配实验">
                                #{{ summary.latestExperiment.id }} {{ summary.latestExperiment.algorithm }} /
                                {{ summary.latestExperiment.teamSplit }}（{{ summary.latestExperiment.matchCount }} 场）
                            </el-descriptions-item>
                            <el-descriptions-item label="质量分 quality_mean">
                                {{ fmt(summary.latestExperiment.metrics['quality_mean']) }}
                            </el-descriptions-item>
                            <el-descriptions-item label="同局离散 pool_gap">
                                {{ fmt(summary.latestExperiment.metrics['pool_gap']) }}
                            </el-descriptions-item>
                            <el-descriptions-item label="真实实力差 true_gap">
                                {{ fmt(summary.latestExperiment.metrics['true_gap']) }}
                            </el-descriptions-item>
                            <el-descriptions-item label="碾压率 stomp_pct / MAE">
                                {{ fmt(summary.latestExperiment.metrics['stomp_pct']) }}% /
                                {{ fmt(summary.latestExperiment.metrics['mae']) }}
                            </el-descriptions-item>
                        </el-descriptions>
                        <el-empty v-else description="还没有成功实验" :image-size="60"/>
                        <el-divider/>
                        <el-descriptions :column="1" border v-if="summary.latestEconomyRun">
                            <el-descriptions-item label="最新经济模拟">
                                #{{ summary.latestEconomyRun.id }} {{ summary.latestEconomyRun.name }}
                            </el-descriptions-item>
                            <el-descriptions-item label="30 日通胀 / 基尼">
                                {{ summary.latestEconomyRun.inflationRate }}% /
                                {{ summary.latestEconomyRun.gini }}
                            </el-descriptions-item>
                            <el-descriptions-item label="前 1% 占比 / 周转率">
                                {{ summary.latestEconomyRun.p99Share }} /
                                {{ summary.latestEconomyRun.turnover }}
                            </el-descriptions-item>
                            <el-descriptions-item label="预警标记">
                                <el-tag v-if="summary.latestEconomyRun.warnFlag" type="danger">
                                    {{ summary.latestEconomyRun.warnFlag }}
                                </el-tag>
                                <el-tag v-else type="success">正常</el-tag>
                            </el-descriptions-item>
                        </el-descriptions>
                        <el-empty v-else description="还没有经济模拟批次" :image-size="60"/>
                    </div>
                </div>
            </template>

            <template v-else>
                <div class="page-card" v-if="summary.player">
                    <div class="page-title">我的档案</div>
                    <el-descriptions :column="3" border>
                        <el-descriptions-item label="玩家 ID">{{ summary.player.id }}</el-descriptions-item>
                        <el-descriptions-item label="游戏内 ID">{{ summary.player.gameUid }}</el-descriptions-item>
                        <el-descriptions-item label="昵称">{{ summary.player.nickname }}</el-descriptions-item>
                        <el-descriptions-item label="区服">{{ summary.player.region }}</el-descriptions-item>
                        <el-descriptions-item label="MMR">{{ summary.player.mmr }}</el-descriptions-item>
                        <el-descriptions-item label="状态">
                            <el-tag :type="summary.player.status === 1 ? 'success' : 'danger'">
                                {{ summary.player.status === 1 ? '正常' : '封禁' }}
                            </el-tag>
                            <span v-if="summary.player.bannedUntil" class="muted">
                                至 {{ summary.player.bannedUntil }}
                            </span>
                        </el-descriptions-item>
                        <el-descriptions-item label="总场次">{{ summary.player.matchesPlayed }}</el-descriptions-item>
                        <el-descriptions-item label="胜率">{{ pct(summary.player.winRate) }}</el-descriptions-item>
                        <el-descriptions-item label="近 30 天被举报">{{ summary.player.reportCount30d }}</el-descriptions-item>
                    </el-descriptions>
                </div>
                <div class="page-card">
                    <div class="page-title">我的处罚</div>
                    <el-table :data="summary.punishments || []" size="small">
                        <el-table-column prop="id" label="ID" width="60"/>
                        <el-table-column prop="type" label="类型" width="80"/>
                        <el-table-column prop="reason" label="理由" min-width="180"/>
                        <el-table-column prop="startAt" label="开始" width="160"/>
                        <el-table-column prop="endAt" label="结束" width="160">
                            <template #default="{row}">{{ row.endAt || '永久' }}</template>
                        </el-table-column>
                        <el-table-column label="状态" width="100">
                            <template #default="{row}">
                                <el-tag :type="row.status === 'ACTIVE' ? 'danger' : 'info'">{{ row.status }}</el-tag>
                            </template>
                        </el-table-column>
                    </el-table>
                </div>
            </template>
        </div>
    `,
    data() {
        return {
            loading: false,
            summary: {cards: {}},
            charts: []
        };
    },
    computed: {
        user() {
            return window.store.user || {};
        },
        role() {
            return this.user.role;
        },
        isPlayer() {
            return this.role === 'PLAYER';
        },
        canAdmin() {
            return this.role === 'ADMIN';
        },
        canAnalyst() {
            return this.role === 'ADMIN' || this.role === 'ANALYST';
        },
        canOps() {
            return this.role === 'ADMIN' || this.role === 'ANALYST' || this.role === 'OPERATOR';
        },
        quickLinks() {
            const all = [
                {path: '/data-center', roles: ['ADMIN'], code: 'DC', tag: '数据',
                    title: '数据中心', desc: '导入统一 CSV / LoL 原始数据，查看数据集与导入历史'},
                {path: '/experiments', roles: ['ADMIN', 'ANALYST'], code: 'EX', tag: '分析',
                    title: '匹配实验台', desc: 'E1 四指标对照、方法目录与 LOL_ROLE_BALANCE'},
                {path: '/risk', roles: ['ADMIN', 'ANALYST', 'OPERATOR'], code: 'RK', tag: '治理',
                    title: '风控任务', desc: '批量扫描、人工复核、处罚与申诉闭环'},
                {path: '/economy', roles: ['ADMIN', 'ANALYST'], code: 'EC', tag: '分析',
                    title: '经济模拟', desc: '蒙特卡洛、分位带、Gini 与通胀预警'},
                {path: '/tournaments', roles: ['ADMIN', 'ANALYST', 'OPERATOR'], code: 'SW', tag: '赛制',
                    title: '瑞士轮赛制', desc: '瑞士轮配对、轮空、积分榜与破同分'},
                {path: '/risk-stats', roles: ['ADMIN', 'ANALYST'], code: 'RS', tag: '分析',
                    title: '风控评测', desc: '规则 / 加权 / 逻辑回归模型评测与阈值校准'},
                {path: '/tickets', roles: ['ADMIN', 'OPERATOR'], code: 'TK', tag: '治理',
                    title: '工单中心', desc: '举报 / 申诉工单处理与二次复核'},
                {path: '/players', roles: ['ADMIN', 'ANALYST', 'OPERATOR'], code: 'PL', tag: '数据',
                    title: '玩家管理', desc: '玩家列表、MMR、封禁与解封、对局与处罚'},
                {path: '/matches', roles: ['ADMIN', 'ANALYST', 'OPERATOR'], code: 'MT', tag: '数据',
                    title: '对局数据', desc: '对局查询、参赛者明细、异常对局与 CSV 导入'},
                {path: '/punishments', roles: ['ADMIN', 'ANALYST', 'OPERATOR'], code: 'PN', tag: '治理',
                    title: '处罚记录', desc: '处罚列表、撤销与执行情况'},
                {path: '/logs', roles: ['ADMIN'], code: 'LG', tag: '系统',
                    title: '操作日志', desc: '审计流水与 CSV 导出'},
                {path: '/my', roles: ['PLAYER'], code: 'MY', tag: '个人',
                    title: '我的空间', desc: '我的档案、对局、处罚与申诉'},
                {path: '/notifications', roles: ['ADMIN', 'ANALYST', 'OPERATOR', 'PLAYER'], code: 'NT', tag: '个人',
                    title: '通知中心', desc: '站内通知与未读消息'}
            ];
            return all.filter(x => x.roles.indexOf(this.role) >= 0).slice(0, 8);
        },
        cardList() {
            const c = this.summary.cards || {};
            if (this.isPlayer) {
                return [
                    {label: '当前 MMR', value: c.mmr ?? '-', hint: '系统观测值'},
                    {label: '总场次', value: c.matchesPlayed ?? 0, hint: '玩家主数据'},
                    {label: '胜率', value: this.pct(c.winRate), hint: '胜场 / 总场次'},
                    {label: '生效处罚', value: c.activePunishments ?? 0, hint: '进行中'},
                    {label: '未读通知', value: c.unreadNotifications ?? 0, hint: '站内消息'}
                ];
            }
            return [
                {label: '玩家总数', value: c.playerCount ?? 0, hint: 'player 表'},
                {label: '对局总数', value: c.matchCount ?? 0, hint: 'game_match 表'},
                {label: '封禁中玩家', value: c.bannedCount ?? 0, hint: 'status = 0'},
                {label: '待复核风险任务', value: c.pendingRisk ?? 0, hint: 'PENDING'},
                {label: '生效处罚', value: c.activePunishments ?? 0, hint: 'ACTIVE'},
                {label: '待处理工单', value: c.openTickets ?? 0, hint: 'OPEN / PROCESSING'},
                {label: '匹配实验', value: c.experiments ?? 0, hint: 'match_experiment'},
                {label: '经济批次', value: c.economyRuns ?? 0, hint: 'economy_sim_run'}
            ];
        }
    },
    mounted() {
        this.load();
    },
    beforeUnmount() {
        this.disposeCharts();
    },
    methods: {
        roleLabel: window.roleLabel,
        roleTagType: window.roleTagType,
        pct(v) {
            if (v === null || v === undefined || v === '') {
                return '-';
            }
            return (Number(v) * 100).toFixed(1) + '%';
        },
        fmt(v) {
            if (v === null || v === undefined) {
                return '-';
            }
            return Number(v).toFixed(4);
        },
        async load() {
            this.loading = true;
            try {
                this.summary = await window.http.get('/dashboard/summary');
                if (!this.isPlayer) {
                    await this.$nextTick();
                    this.drawCharts();
                }
            } finally {
                this.loading = false;
            }
        },
        drawCharts() {
            this.disposeCharts();
            const q = this.summary.qualityTrend || [];
            const qChart = window.makeChart(this.$refs.qualityChart, {
                tooltip: {trigger: 'axis'},
                legend: {data: ['quality', 'mmr_gap']},
                grid: {left: 50, right: 60, top: 40, bottom: 40},
                xAxis: {type: 'category', data: q.map(x => x.day), axisLabel: {rotate: 45}},
                yAxis: [
                    {type: 'value', name: 'quality', min: 0, max: 1},
                    {type: 'value', name: 'mmr_gap'}
                ],
                series: [
                    {name: 'quality', type: 'line', smooth: true, data: q.map(x => Number(x.quality)),
                        itemStyle: {color: window.ArenaPalette.primary}},
                    {name: 'mmr_gap', type: 'line', yAxisIndex: 1, smooth: true,
                        data: q.map(x => Number(x.mmrGap)), itemStyle: {color: window.ArenaPalette.accent}}
                ]
            });
            if (qChart) this.charts.push(qChart);

            const b = this.summary.banTrend || [];
            const bChart = window.makeChart(this.$refs.banChart, {
                tooltip: {trigger: 'axis'},
                grid: {left: 50, right: 20, top: 30, bottom: 40},
                xAxis: {type: 'category', data: b.map(x => x.day), axisLabel: {rotate: 45}},
                yAxis: {type: 'value', name: '封禁数'},
                series: [{name: '封禁', type: 'bar', data: b.map(x => Number(x.cnt)),
                    itemStyle: {color: window.ArenaPalette.danger}, barMaxWidth: 28}]
            });
            if (bChart) this.charts.push(bChart);

            const c = this.summary.cheatTypes || {};
            const labels = ['AIMBOT', 'SUBTLE', 'ACTOR', 'NORMAL'];
            const cChart = window.makeChart(this.$refs.cheatChart, {
                tooltip: {trigger: 'item'},
                legend: {bottom: 0},
                series: [{
                    type: 'pie', radius: ['35%', '65%'], center: ['50%', '45%'],
                    label: {formatter: '{b}: {c}'},
                    data: labels.map(k => ({name: k, value: c[k] || 0}))
                }]
            });
            if (cChart) this.charts.push(cChart);
        },
        disposeCharts() {
            (this.charts || []).forEach(x => x && x.dispose());
            this.charts = [];
        }
    }
};
