window.EconomyPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">经济系统模拟（E3）</div>
                        <div class="page-sub">
                            存量递推 + 1000 次蒙特卡洛：输出每日 P5/P50/P95 分位带、通胀率、基尼系数、前 1% 集中度与周转率；
                            同 seed 同参数结果逐位一致
                        </div>
                    </div>
                </div>
                <el-form :inline="true" :model="form" class="filter-bar" style="margin-bottom:6px;">
                    <el-form-item label="方法">
                        <el-select v-model="methodCode" style="width: 250px" disabled>
                            <el-option v-for="m in methods" :key="m.code"
                                       :label="methodLabel(m) + ' / ' + m.code" :value="m.code"/>
                        </el-select>
                    </el-form-item>
                    <el-form-item label="名称"><el-input v-model="form.name" style="width: 150px" placeholder="baseline / tuned"/></el-form-item>
                    <el-form-item label="天数"><el-input-number v-model="form.days" :min="1" :max="365" style="width: 110px"/></el-form-item>
                    <el-form-item label="次数"><el-input-number v-model="form.runs" :min="1" :max="5000" :step="100" style="width: 130px"/></el-form-item>
                    <el-form-item label="seed"><el-input v-model.number="form.seed" style="width: 130px"/></el-form-item>
                    <el-form-item label="掉落倍率"><el-input-number v-model="form.dropRate" :min="0" :max="2" :step="0.1" style="width: 120px"/></el-form-item>
                    <el-form-item label="消耗倍率"><el-input-number v-model="form.sinkScale" :min="0" :max="3" :step="0.1" style="width: 120px"/></el-form-item>
                    <el-form-item>
                        <el-button type="primary" :loading="running" @click="simulate">
                            {{ running ? '模拟中…' : '运行模拟' }}
                        </el-button>
                    </el-form-item>
                </el-form>
                <div class="tag-list">
                    <el-button size="small" @click="fillPreset('baseline')">填入 baseline（drop 1.0 / sink 1.0）</el-button>
                    <el-button size="small" @click="fillPreset('tuned')">填入 tuned（drop 0.8 / sink 1.1）</el-button>
                    <span class="muted" style="line-height:24px;">
                        幂等键：(seed, paramsHash)；同参数重跑直接返回上次结果
                    </span>
                </div>
            </div>

            <div class="page-card">
                <div class="page-head">
                    <div class="page-title">模拟批次</div>
                    <div class="page-head-right">
                        <el-button :disabled="selection.length === 0" type="primary" @click="viewSelected">
                            查看所选（{{ selection.length }}）
                        </el-button>
                        <el-button :disabled="selection.length < 2" @click="compareSelected">对比所选</el-button>
                        <el-button @click="loadRuns">刷新</el-button>
                    </div>
                </div>
                <el-table :data="runs" v-loading="loadingRuns" size="small" @selection-change="onSelectionChange">
                    <el-table-column type="selection" width="45"/>
                    <el-table-column prop="id" label="ID" width="60"/>
                    <el-table-column prop="name" label="名称" min-width="170"/>
                    <el-table-column prop="days" label="天数" width="65"/>
                    <el-table-column prop="runs" label="次数" width="70"/>
                    <el-table-column prop="seed" label="seed" width="110"/>
                    <el-table-column prop="dropRate" label="掉落" width="75"/>
                    <el-table-column prop="sinkScale" label="消耗" width="75"/>
                    <el-table-column label="通胀%" width="95">
                        <template #default="{row}">{{ row.inflationRate }}</template>
                    </el-table-column>
                    <el-table-column prop="gini" label="基尼" width="85"/>
                    <el-table-column prop="p99Share" label="前1%" width="85"/>
                    <el-table-column prop="turnover" label="周转率" width="85"/>
                    <el-table-column label="预警" width="130">
                        <template #default="{row}">
                            <el-tag v-if="row.warnFlag" type="danger" size="small">{{ row.warnFlag }}</el-tag>
                            <el-tag v-else type="success" size="small">正常</el-tag>
                        </template>
                    </el-table-column>
                    <el-table-column prop="status" label="状态" width="85"/>
                </el-table>
                <div class="table-footer">
                    <el-pagination background layout="total, prev, pager, next"
                                   :total="total" v-model:current-page="page"
                                   :page-size="10" @current-change="loadRuns"/>
                </div>
            </div>

            <div class="page-card" v-if="compareRows.length">
                <div class="page-head">
                    <div class="page-title">
                        {{ compareRows.length > 1 ? 'P50 曲线对照' : '存量分位带（P5 / P50 / P95）' }}
                    </div>
                    <div class="page-head-right">
                        <el-button size="small" @click="exportCompareCsv">导出对比 CSV</el-button>
                    </div>
                </div>
                <div ref="stockChart" class="chart-box"></div>
                <el-divider/>
                <el-table :data="compareRows" size="small">
                    <el-table-column label="批次" width="70"><template #default="{row}">#{{ row.run.id }}</template></el-table-column>
                    <el-table-column prop="run.name" label="名称" min-width="150"/>
                    <el-table-column prop="run.dropRate" label="掉落" width="80"/>
                    <el-table-column prop="run.sinkScale" label="消耗" width="80"/>
                    <el-table-column prop="run.inflationRate" label="通胀%" width="95"/>
                    <el-table-column prop="run.gini" label="基尼" width="85"/>
                    <el-table-column prop="run.p99Share" label="前1%" width="85"/>
                    <el-table-column prop="run.turnover" label="周转率" width="85"/>
                    <el-table-column prop="run.warnFlag" label="预警" width="130"/>
                </el-table>
            </div>

            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">经济参数（economy_config）</div>
                        <div class="page-sub">ADMIN 可调整；修改后下一次模拟生效，并进入 paramsHash</div>
                    </div>
                </div>
                <el-table :data="configs" size="small" v-loading="loadingConfig">
                    <el-table-column prop="configKey" label="参数键" min-width="170"/>
                    <el-table-column prop="configValue" label="值" width="120"/>
                    <el-table-column prop="configGroup" label="分组" width="90"/>
                    <el-table-column prop="description" label="说明" min-width="220" show-overflow-tooltip/>
                    <el-table-column label="操作" width="80" v-if="isAdmin">
                        <template #default="{row}">
                            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
                        </template>
                    </el-table-column>
                </el-table>
            </div>

            <el-dialog v-model="editVisible" title="编辑经济参数" width="440px">
                <el-form label-width="110px">
                    <el-form-item label="参数键"><span class="mono">{{ editTarget && editTarget.configKey }}</span></el-form-item>
                    <el-form-item label="值">
                        <el-input-number v-model="editValue" :step="0.1" :min="0" style="width:100%"/>
                    </el-form-item>
                    <el-form-item label="说明"><span class="muted">{{ editTarget && editTarget.description }}</span></el-form-item>
                </el-form>
                <template #footer>
                    <el-button @click="editVisible = false">取消</el-button>
                    <el-button type="primary" :loading="submitting" @click="submitEdit">保存</el-button>
                </template>
            </el-dialog>
        </div>
    `,
    data() {
        return {
            form: {name: 'baseline', days: 30, runs: 1000, seed: 20260101, dropRate: 1.0, sinkScale: 1.0},
            methodCode: 'ECONOMY_MC',
            methods: [{code: 'ECONOMY_MC', name: '经济蒙特卡洛', scope: 'GENERAL', status: 'ACTIVE'}],
            running: false, loadingRuns: false, loadingConfig: false, submitting: false,
            runs: [], total: 0, page: 1, selection: [],
            compareRows: [], charts: [],
            configs: [], editVisible: false, editTarget: null, editValue: 0
        };
    },
    computed: {
        user() { return window.store.user || {}; },
        isAdmin() { return this.user.role === 'ADMIN'; }
    },
    mounted() {
        this.loadRuns();
        this.loadConfigs();
        this.loadMethods();
    },
    beforeUnmount() { this.disposeCharts(); },
    methods: {
        methodLabel: window.methodLabel,
        async loadMethods() {
            this.methods = await window.loadGameMethods('LOL', 'ECONOMY', this.methods);
        },
        fillPreset(name) {
            this.form.name = name;
            this.form.days = 30;
            this.form.runs = 1000;
            this.form.seed = 20260101;
            if (name === 'tuned') {
                this.form.dropRate = 0.8;
                this.form.sinkScale = 1.1;
            } else {
                this.form.dropRate = 1.0;
                this.form.sinkScale = 1.0;
            }
        },
        async simulate() {
            if (!this.form.seed) {
                ElementPlus.ElMessage.warning('必须显式填写 seed');
                return;
            }
            this.running = true;
            try {
                const detail = await window.http.post('/economy/simulate', this.form);
                this.compareRows = [detail];
                ElementPlus.ElMessage.success('模拟完成：' + detail.run.runs + ' 次 / ' +
                    detail.run.days + ' 天，通胀 ' + detail.run.inflationRate + '%');
                await this.loadRuns();
                await this.$nextTick();
                this.drawChart();
            } finally {
                this.running = false;
            }
        },
        async loadRuns() {
            this.loadingRuns = true;
            try {
                const data = await window.http.get('/economy/runs', {params: {page: this.page, size: 10}});
                this.runs = data.list || [];
                this.total = data.total || 0;
            } finally {
                this.loadingRuns = false;
            }
        },
        async loadConfigs() {
            this.loadingConfig = true;
            try {
                this.configs = await window.http.get('/economy/config');
            } finally {
                this.loadingConfig = false;
            }
        },
        onSelectionChange(rows) { this.selection = rows; },
        async viewSelected() {
            if (this.selection.length === 0) return;
            const ids = this.selection.map(x => x.id).join(',');
            const rows = await window.http.get('/economy/runs/compare', {params: {ids: ids}});
            this.compareRows = rows || [];
            await this.$nextTick();
            this.drawChart();
        },
        async compareSelected() {
            if (this.selection.length < 2) return;
            await this.viewSelected();
        },
        csvCell(v) {
            if (v === null || v === undefined) return '';
            const s = String(v);
            return /[",\r\n]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
        },
        exportCompareCsv() {
            const rows = this.compareRows || [];
            if (!rows.length) return;
            const header = ['runId', 'name', 'days', 'runs', 'seed', 'dropRate', 'sinkScale',
                'inflationRate', 'gini', 'p99Share', 'turnover', 'warnFlag'];
            const lines = [header].concat(rows.map(r => [
                r.run.id, r.run.name, r.run.days, r.run.runs, r.run.seed,
                r.run.dropRate, r.run.sinkScale, r.run.inflationRate, r.run.gini,
                r.run.p99Share, r.run.turnover, r.run.warnFlag
            ])).map(row => row.map(x => this.csvCell(x)).join(','));
            const blob = new Blob(['\ufeff' + lines.join('\r\n')], {type: 'text/csv;charset=utf-8;'});
            const a = document.createElement('a');
            const url = URL.createObjectURL(blob);
            a.href = url;
            a.download = 'economy-compare-' + Date.now() + '.csv';
            document.body.appendChild(a);
            a.click();
            document.body.removeChild(a);
            URL.revokeObjectURL(url);
        },
        drawChart() {
            this.disposeCharts();
            const rows = this.compareRows || [];
            if (!rows.length) return;
            let option;
            if (rows.length === 1) {
                const d = rows[0].daily || [];
                option = {
                    tooltip: {trigger: 'axis'},
                    legend: {data: ['P5', 'P50', 'P95', '当日产出', '当日消耗']},
                    grid: {left: 70, right: 60, top: 45, bottom: 45},
                    xAxis: {type: 'category', data: d.map(x => 'D' + x.dayNo)},
                    yAxis: [
                        {type: 'value', name: '总存量'},
                        {type: 'value', name: '日流量'}
                    ],
                    series: [
                        {name: 'P5', type: 'line', smooth: true, showSymbol: false,
                            data: d.map(x => Number(x.stockP05)), lineStyle: {type: 'dashed'}, itemStyle: {color: window.ArenaPalette.muted}},
                        {name: 'P50', type: 'line', smooth: true, showSymbol: false,
                            data: d.map(x => Number(x.stockP50)), itemStyle: {color: window.ArenaPalette.primary}},
                        {name: 'P95', type: 'line', smooth: true, showSymbol: false,
                            data: d.map(x => Number(x.stockP95)), lineStyle: {type: 'dashed'}, itemStyle: {color: window.ArenaPalette.accent}},
                        {name: '当日产出', type: 'bar', yAxisIndex: 1, data: d.map(x => Number(x.inflow)),
                            itemStyle: {color: window.ArenaPalette.success}, barMaxWidth: 12},
                        {name: '当日消耗', type: 'bar', yAxisIndex: 1, data: d.map(x => Number(x.outflow)),
                            itemStyle: {color: window.ArenaPalette.danger}, barMaxWidth: 12}
                    ]
                };
            } else {
                const days = rows[0].daily || [];
                option = {
                    tooltip: {trigger: 'axis'},
                    legend: {data: rows.map(r => r.run.name)},
                    grid: {left: 70, right: 30, top: 45, bottom: 45},
                    xAxis: {type: 'category', data: days.map(x => 'D' + x.dayNo)},
                    yAxis: {type: 'value', name: '总存量 P50'},
                    series: rows.map(r => ({
                        name: r.run.name, type: 'line', smooth: true, showSymbol: false,
                        data: (r.daily || []).map(x => Number(x.stockP50))
                    }))
                };
            }
            const c = window.makeChart(this.$refs.stockChart, option);
            if (c) this.charts.push(c);
        },
        disposeCharts() {
            (this.charts || []).forEach(x => x && x.dispose());
            this.charts = [];
        },
        openEdit(row) {
            this.editTarget = row;
            this.editValue = Number(row.configValue);
            this.editVisible = true;
        },
        async submitEdit() {
            this.submitting = true;
            try {
                const values = {};
                values[this.editTarget.configKey] = this.editValue;
                this.configs = await window.http.put('/economy/config', {values: values});
                ElementPlus.ElMessage.success('参数已更新');
                this.editVisible = false;
            } finally {
                this.submitting = false;
            }
        }
    }
};
