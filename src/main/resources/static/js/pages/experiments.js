window.ExperimentsPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">匹配实验台（E1）</div>
                        <div class="page-sub">
                            同一批数据、同一 seed 下对照 RANDOM / ELO / TRUESKILL / HYBRID；
                            分队可选通用 ENUM_OPT / SNAKE 或 LoL 专属 LOL_ROLE_BALANCE（位置平衡）；
                            必须同时看 quality、pool_gap、true_gap、stomp_pct、mae —— 只报 quality 会得出错误结论
                        </div>
                    </div>
                </div>
                <el-form :inline="true" :model="form" class="filter-bar" style="margin-bottom:6px;">
                    <el-form-item label="算法">
                        <el-select v-model="form.algorithm" style="width: 230px">
                            <el-option label="ALL（全部通用算法）" value="ALL"/>
                            <el-option v-for="m in matchingMethods" :key="m.code"
                                       :label="methodLabel(m) + ' / ' + m.code" :value="m.code"
                                       :disabled="methodDisabled(m)"/>
                        </el-select>
                    </el-form-item>
                    <el-form-item label="分队">
                        <el-select v-model="form.teamSplit" style="width: 230px">
                            <el-option v-for="m in teamMethods" :key="m.code"
                                       :label="methodLabel(m) + ' / ' + m.code" :value="m.code"
                                       :disabled="methodDisabled(m)"/>
                        </el-select>
                    </el-form-item>
                    <el-form-item label="场次">
                        <el-input-number v-model="form.matches" :min="50" :max="50000" :step="500" style="width: 130px"/>
                    </el-form-item>
                    <el-form-item label="种子">
                        <el-input v-model.number="form.seed" style="width: 130px"/>
                    </el-form-item>
                    <el-form-item label="ε">
                        <el-input-number v-model="form.epsilon" :min="0" :max="1" :step="0.05" style="width: 100px"/>
                    </el-form-item>
                    <el-form-item>
                        <el-checkbox v-model="form.force">强制重跑（force）</el-checkbox>
                    </el-form-item>
                    <el-form-item>
                        <el-button type="primary" :loading="running" @click="run">
                            {{ running ? '跑批中…' : '运行实验' }}
                        </el-button>
                    </el-form-item>
                </el-form>
                <div class="muted">
                    幂等键：datasetVersion + algorithm + teamSplit + paramsHash；同参数重复运行直接返回上次结果。
                </div>
            </div>

            <div class="page-card" v-if="runRows.length">
                <div class="page-title">本次运行结果</div>
                <el-table :data="runRows" size="small">
                    <el-table-column prop="id" label="ID" width="65"/>
                    <el-table-column prop="algorithm" label="算法" width="100"/>
                    <el-table-column prop="teamSplit" label="分队" width="95"/>
                    <el-table-column prop="matchCount" label="场次" width="80"/>
                    <el-table-column label="quality" width="95">
                        <template #default="{row}">{{ fmt(row.metrics.quality_mean) }}</template>
                    </el-table-column>
                    <el-table-column label="pool_gap" width="95">
                        <template #default="{row}">{{ fmt(row.metrics.pool_gap) }}</template>
                    </el-table-column>
                    <el-table-column label="true_gap" width="95">
                        <template #default="{row}">{{ fmt(row.metrics.true_gap) }}</template>
                    </el-table-column>
                    <el-table-column label="stomp_pct" width="100">
                        <template #default="{row}">{{ fmt(row.metrics.stomp_pct) }}%</template>
                    </el-table-column>
                    <el-table-column label="mae" width="90">
                        <template #default="{row}">{{ fmt(row.metrics.mae) }}</template>
                    </el-table-column>
                    <el-table-column label="rmse" width="90">
                        <template #default="{row}">{{ fmt(row.metrics.rmse) }}</template>
                    </el-table-column>
                    <el-table-column prop="status" label="状态" width="90"/>
                </el-table>
            </div>

            <div class="page-card" v-if="compareRows.length">
                <div class="page-title">对照图（{{ compareRows.length }} 组）</div>
                <div class="two-col">
                    <div>
                        <div class="muted" style="margin-bottom:6px;">quality_mean</div>
                        <div ref="qualityChart" class="chart-box small"></div>
                    </div>
                    <div>
                        <div class="muted" style="margin-bottom:6px;">pool_gap / true_gap / mae</div>
                        <div ref="gapChart" class="chart-box small"></div>
                    </div>
                </div>
                <el-divider/>
                <el-table :data="compareRows" size="small">
                    <el-table-column label="实验" width="70">
                        <template #default="{row}">#{{ row.id }}</template>
                    </el-table-column>
                    <el-table-column prop="algorithm" label="算法" width="100"/>
                    <el-table-column prop="teamSplit" label="分队" width="90"/>
                    <el-table-column prop="matchCount" label="场次" width="80"/>
                    <el-table-column label="quality" width="90">
                        <template #default="{row}">{{ fmt(row.metrics.quality_mean) }}</template>
                    </el-table-column>
                    <el-table-column label="pool_gap" width="90">
                        <template #default="{row}">{{ fmt(row.metrics.pool_gap) }}</template>
                    </el-table-column>
                    <el-table-column label="true_gap" width="90">
                        <template #default="{row}">{{ fmt(row.metrics.true_gap) }}</template>
                    </el-table-column>
                    <el-table-column label="stomp_pct" width="95">
                        <template #default="{row}">{{ fmt(row.metrics.stomp_pct) }}%</template>
                    </el-table-column>
                    <el-table-column label="mae" width="85">
                        <template #default="{row}">{{ fmt(row.metrics.mae) }}</template>
                    </el-table-column>
                    <el-table-column label="rmse" width="85">
                        <template #default="{row}">{{ fmt(row.metrics.rmse) }}</template>
                    </el-table-column>
                </el-table>
            </div>

            <div class="page-card">
                <div class="page-head">
                    <div class="page-title">历史实验</div>
                    <div class="page-head-right">
                        <el-button :disabled="selection.length < 2" type="primary" @click="compareSelected">
                            对比所选（{{ selection.length }}）
                        </el-button>
                        <el-button @click="loadHistory">刷新</el-button>
                    </div>
                </div>
                <el-table :data="history" v-loading="loadingHistory" size="small"
                          @selection-change="onSelectionChange">
                    <el-table-column type="selection" width="45"/>
                    <el-table-column prop="id" label="ID" width="65"/>
                    <el-table-column prop="algorithm" label="算法" width="100"/>
                    <el-table-column prop="teamSplit" label="分队" width="95"/>
                    <el-table-column prop="matchCount" label="场次" width="80"/>
                    <el-table-column label="quality" width="95">
                        <template #default="{row}">{{ fmt(row.metrics.quality_mean) }}</template>
                    </el-table-column>
                    <el-table-column label="pool_gap" width="95">
                        <template #default="{row}">{{ fmt(row.metrics.pool_gap) }}</template>
                    </el-table-column>
                    <el-table-column label="true_gap" width="95">
                        <template #default="{row}">{{ fmt(row.metrics.true_gap) }}</template>
                    </el-table-column>
                    <el-table-column label="stomp_pct" width="100">
                        <template #default="{row}">{{ fmt(row.metrics.stomp_pct) }}%</template>
                    </el-table-column>
                    <el-table-column label="mae" width="90">
                        <template #default="{row}">{{ fmt(row.metrics.mae) }}</template>
                    </el-table-column>
                    <el-table-column label="状态" width="90">
                        <template #default="{row}">
                            <el-tag :type="row.status === 'SUCCESS' ? 'success' : (row.status === 'STALE' ? 'warning' : 'info')" size="small">
                                {{ row.status }}
                            </el-tag>
                        </template>
                    </el-table-column>
                    <el-table-column prop="finishedAt" label="完成时间" width="160"/>
                </el-table>
                <div class="table-footer">
                    <el-pagination background layout="total, prev, pager, next"
                                   :total="historyTotal" v-model:current-page="page"
                                   :page-size="10" @current-change="loadHistory"/>
                </div>
            </div>
        </div>
    `,
    data() {
        return {
            form: {algorithm: 'ALL', teamSplit: 'ENUM_OPT', matches: 20000, seed: 20260101,
                epsilon: 0.1, force: false},
            matchingMethods: [
                {code: 'RANDOM', name: '随机匹配基线', scope: 'GENERAL', status: 'ACTIVE'},
                {code: 'ELO', name: 'ELO 最近邻匹配', scope: 'GENERAL', status: 'ACTIVE'},
                {code: 'GLICKO', name: 'Glicko 最近邻匹配', scope: 'GENERAL', status: 'ACTIVE'},
                {code: 'TRUESKILL', name: 'TrueSkill 最近邻匹配', scope: 'GENERAL', status: 'ACTIVE'},
                {code: 'HYBRID', name: 'ELO + ε-greedy 探索', scope: 'GENERAL', status: 'ACTIVE'}
            ],
            teamMethods: [
                {code: 'ENUM_OPT', name: '枚举最优分队', scope: 'GENERAL', status: 'ACTIVE'},
                {code: 'SNAKE', name: '蛇形分队', scope: 'GENERAL', status: 'ACTIVE'},
                {code: 'LOL_ROLE_BALANCE', name: '位置平衡分队', scope: 'GAME_SPECIFIC',
                    gameCode: 'LOL', status: 'ACTIVE'}
            ],
            running: false, runRows: [],
            history: [], historyTotal: 0, page: 1, loadingHistory: false,
            selection: [], compareRows: [], charts: []
        };
    },
    mounted() {
        this.loadHistory();
        this.loadMethods();
    },
    beforeUnmount() { this.disposeCharts(); },
    methods: {
        methodLabel: window.methodLabel,
        methodDisabled: window.methodDisabled,
        async loadMethods() {
            const [matching, team] = await Promise.all([
                window.loadGameMethods('LOL', 'MATCHING', this.matchingMethods),
                window.loadGameMethods('LOL', 'TEAM_SPLIT', this.teamMethods)
            ]);
            this.matchingMethods = matching;
            this.teamMethods = team;
        },
        fmt(v) {
            if (v === null || v === undefined) return '-';
            return Number(v).toFixed(4);
        },
        async run() {
            if (!this.form.seed) {
                ElementPlus.ElMessage.warning('请填写 seed');
                return;
            }
            this.running = true;
            try {
                const res = await window.http.post('/experiments/match/run', this.form);
                this.runRows = res || [];
                this.compareRows = this.runRows.filter(x => x.status === 'SUCCESS');
                ElementPlus.ElMessage.success('实验完成，返回 ' + this.runRows.length + ' 组结果');
                await this.loadHistory();
                await this.$nextTick();
                this.drawCharts();
            } finally {
                this.running = false;
            }
        },
        async loadHistory() {
            this.loadingHistory = true;
            try {
                const data = await window.http.get('/experiments/match',
                    {params: {page: this.page, size: 10}});
                this.history = data.list || [];
                this.historyTotal = data.total || 0;
            } finally {
                this.loadingHistory = false;
            }
        },
        onSelectionChange(rows) { this.selection = rows; },
        async compareSelected() {
            if (this.selection.length < 2) return;
            const ids = this.selection.map(x => x.id).join(',');
            this.compareRows = await window.http.get('/experiments/match/compare', {params: {ids: ids}});
            await this.$nextTick();
            this.drawCharts();
        },
        drawCharts() {
            this.disposeCharts();
            const rows = this.compareRows || [];
            const labels = rows.map(x => x.algorithm + '/' + x.teamSplit);
            const c1 = window.makeChart(this.$refs.qualityChart, {
                tooltip: {trigger: 'axis'},
                grid: {left: 45, right: 20, top: 25, bottom: 55},
                xAxis: {type: 'category', data: labels, axisLabel: {rotate: 30}},
                yAxis: {type: 'value', min: 0, max: 1},
                series: [{type: 'bar', data: rows.map(x => Number(x.metrics.quality_mean)),
                    itemStyle: {color: window.ArenaPalette.primary}, barMaxWidth: 40}]
            });
            if (c1) this.charts.push(c1);
            const c2 = window.makeChart(this.$refs.gapChart, {
                tooltip: {trigger: 'axis'},
                legend: {data: ['pool_gap', 'true_gap', 'mae']},
                grid: {left: 50, right: 20, top: 35, bottom: 55},
                xAxis: {type: 'category', data: labels, axisLabel: {rotate: 30}},
                yAxis: {type: 'value'},
                series: [
                    {name: 'pool_gap', type: 'bar', data: rows.map(x => Number(x.metrics.pool_gap)),
                        itemStyle: {color: window.ArenaPalette.accent}},
                    {name: 'true_gap', type: 'bar', data: rows.map(x => Number(x.metrics.true_gap)),
                        itemStyle: {color: window.ArenaPalette.blue}},
                    {name: 'mae', type: 'bar', data: rows.map(x => Number(x.metrics.mae)),
                        itemStyle: {color: window.ArenaPalette.danger}}
                ]
            });
            if (c2) this.charts.push(c2);
        },
        disposeCharts() {
            (this.charts || []).forEach(x => x && x.dispose());
            this.charts = [];
        }
    }
};
