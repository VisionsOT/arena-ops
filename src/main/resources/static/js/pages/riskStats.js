window.RiskStatsPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">风控评测与规则（E2）</div>
                        <div class="page-sub">
                            规则基线 / 可解释加权 / 逻辑回归三模型对照：混淆矩阵、分型召回、阈值-F1 曲线；
                            真值标签只在评测服务中装载
                        </div>
                    </div>
                    <div class="page-head-right">
                        <el-button v-if="isAdmin" type="primary" :loading="recalibrating" @click="recalibrate">
                            重新校准阈值
                        </el-button>
                        <el-button @click="load">刷新</el-button>
                    </div>
                </div>
                <el-descriptions :column="4" border v-if="stats" class="detail-descriptions">
                    <el-descriptions-item label="数据集版本">{{ stats.datasetVersion }}</el-descriptions-item>
                    <el-descriptions-item label="样本数">{{ stats.total }}</el-descriptions-item>
                    <el-descriptions-item label="作弊样本 / 正常样本">
                        {{ stats.positive }} / {{ stats.negative }}
                    </el-descriptions-item>
                    <el-descriptions-item label="人工标注生效 / 确认 / 驳回">
                        {{ stats.manualLabels || 0 }} / {{ stats.manualConfirmed }} / {{ stats.manualRejected }}
                    </el-descriptions-item>
                </el-descriptions>
                <el-table :data="modelRows" size="small" v-loading="loading">
                    <el-table-column prop="model" label="模型" width="100"/>
                    <el-table-column prop="threshold" label="当前阈值" width="90"/>
                    <el-table-column prop="tp" label="TP" width="60"/>
                    <el-table-column prop="fp" label="FP" width="60"/>
                    <el-table-column prop="fn" label="FN" width="60"/>
                    <el-table-column prop="tn" label="TN" width="60"/>
                    <el-table-column prop="precision" label="Precision" width="100"/>
                    <el-table-column prop="recall" label="Recall" width="90"/>
                    <el-table-column prop="f1" label="F1" width="80"/>
                    <el-table-column prop="auc" label="AUC" width="80"/>
                    <el-table-column prop="typeRecall" label="分型召回（AIMBOT/SUBTLE/ACTOR）" min-width="240"/>
                </el-table>
            </div>

            <div class="two-col">
                <div class="page-card">
                    <div class="page-title">阈值 - F1 曲线</div>
                    <div ref="f1Chart" class="chart-box"></div>
                </div>
                <div class="page-card">
                    <div class="page-title">分型召回对比</div>
                    <div ref="typeChart" class="chart-box"></div>
                </div>
            </div>

            <div class="page-card">
                <div class="page-title">风控规则字典（F1~F8，权重可由 ADMIN 调整）</div>
                <el-table :data="rules" size="small" v-loading="loading">
                    <el-table-column prop="ruleCode" label="编码" width="70"/>
                    <el-table-column prop="featureName" label="特征名" min-width="170"/>
                    <el-table-column prop="weight" label="权重" width="80"/>
                    <el-table-column prop="threshold" label="阈值" width="100">
                        <template #default="{row}">{{ row.threshold == null || row.threshold === '' ? '-' : row.threshold }}</template>
                    </el-table-column>
                    <el-table-column prop="scoreCap" label="分值上限" width="90"/>
                    <el-table-column label="启用" width="80">
                        <template #default="{row}">
                            <el-tag :type="row.enabled === 1 ? 'success' : 'info'" size="small">
                                {{ row.enabled === 1 ? '启用' : '停用' }}
                            </el-tag>
                        </template>
                    </el-table-column>
                    <el-table-column prop="description" label="说明" min-width="220" show-overflow-tooltip/>
                    <el-table-column label="操作" width="80" v-if="isAdmin">
                        <template #default="{row}">
                            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
                        </template>
                    </el-table-column>
                </el-table>
            </div>

            <el-dialog v-model="editVisible" title="编辑风控规则" width="480px">
                <el-form :model="editForm" label-width="100px">
                    <el-form-item label="规则"><span>{{ editTarget && editTarget.ruleCode }} {{ editTarget && editTarget.featureName }}</span></el-form-item>
                    <el-form-item label="权重"><el-input-number v-model="editForm.weight" :min="0" :max="100" :step="1" style="width:100%"/></el-form-item>
                    <el-form-item label="阈值（可空）"><el-input-number v-model="editForm.threshold" :step="0.1" style="width:100%"/></el-form-item>
                    <el-form-item label="分值上限"><el-input-number v-model="editForm.scoreCap" :min="0" :max="100" style="width:100%"/></el-form-item>
                    <el-form-item label="启用"><el-switch v-model="editForm.enabledBool"/></el-form-item>
                    <el-form-item label="说明"><el-input v-model="editForm.description" type="textarea" :rows="2" maxlength="255"/></el-form-item>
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
            loading: false, recalibrating: false, submitting: false,
            stats: null, rules: [], charts: [],
            editVisible: false, editTarget: null,
            editForm: {weight: 0, threshold: null, scoreCap: 100, enabledBool: true, description: ''}
        };
    },
    computed: {
        user() { return window.store.user || {}; },
        isAdmin() { return this.user.role === 'ADMIN'; },
        modelRows() {
            const models = (this.stats && this.stats.models) || [];
            return models.map(m => ({
                model: m.model,
                threshold: m.threshold,
                tp: m.confusion.tp, fp: m.confusion.fp, fn: m.confusion.fn, tn: m.confusion.tn,
                precision: m.confusion.precision, recall: m.confusion.recall, f1: m.confusion.f1,
                auc: Number(m.auc).toFixed(4),
                typeRecall: ['AIMBOT', 'SUBTLE', 'ACTOR']
                    .map(t => t + '=' + ((m.typeRecall && m.typeRecall[t]) !== undefined ? m.typeRecall[t] : '-'))
                    .join('  ')
            }));
        }
    },
    mounted() {
        this.load();
    },
    beforeUnmount() {
        this.disposeCharts();
    },
    methods: {
        async load() {
            this.loading = true;
            try {
                this.stats = await window.http.get('/risk/stats');
                this.rules = await window.http.get('/risk/rules');
                await this.$nextTick();
                this.drawCharts();
            } finally {
                this.loading = false;
            }
        },
        drawCharts() {
            this.disposeCharts();
            const models = (this.stats && this.stats.models) || [];
            const thresholds = models.length && models[0].curve ? models[0].curve.map(p => p.threshold) : [];
            const colors = {
                RULE: window.ArenaPalette.accent,
                WEIGHTED: window.ArenaPalette.primary,
                LOGISTIC: window.ArenaPalette.blue
            };
            const c1 = window.makeChart(this.$refs.f1Chart, {
                tooltip: {trigger: 'axis'},
                legend: {data: models.map(m => m.model)},
                grid: {left: 50, right: 20, top: 40, bottom: 40},
                xAxis: {type: 'category', data: thresholds, name: '阈值'},
                yAxis: {type: 'value', min: 0, max: 1, name: 'F1'},
                series: models.map(m => ({
                    name: m.model, type: 'line', smooth: true, symbol: 'circle',
                    lineStyle: {color: colors[m.model]},
                    itemStyle: {color: colors[m.model]},
                    data: (m.curve || []).map(p => p.f1)
                }))
            });
            if (c1) this.charts.push(c1);

            const types = ['AIMBOT', 'SUBTLE', 'ACTOR'];
            const c2 = window.makeChart(this.$refs.typeChart, {
                tooltip: {trigger: 'axis'},
                legend: {data: models.map(m => m.model)},
                grid: {left: 50, right: 20, top: 40, bottom: 40},
                xAxis: {type: 'category', data: types},
                yAxis: {type: 'value', min: 0, max: 1, name: '召回率'},
                series: models.map(m => ({
                    name: m.model, type: 'bar', barMaxWidth: 34,
                    itemStyle: {color: colors[m.model]},
                    data: types.map(t => (m.typeRecall && m.typeRecall[t]) || 0)
                }))
            });
            if (c2) this.charts.push(c2);
        },
        disposeCharts() {
            (this.charts || []).forEach(x => x && x.dispose());
            this.charts = [];
        },
        async recalibrate() {
            this.recalibrating = true;
            try {
                const res = await window.http.post('/risk/recalibrate');
                const text = (res || []).map(x => x.model + ' 阈值=' + x.threshold + ' F1=' + x.f1).join('；');
                ElementPlus.ElMessage.success('校准完成：' + text);
                await this.load();
            } finally {
                this.recalibrating = false;
            }
        },
        openEdit(row) {
            this.editTarget = row;
            this.editForm = {
                weight: Number(row.weight),
                threshold: (row.threshold === null || row.threshold === undefined || row.threshold === '')
                    ? null : Number(row.threshold),
                scoreCap: row.scoreCap,
                enabledBool: row.enabled === 1,
                description: row.description || ''
            };
            this.editVisible = true;
        },
        async submitEdit() {
            this.submitting = true;
            try {
                const body = {
                    weight: this.editForm.weight,
                    scoreCap: this.editForm.scoreCap,
                    enabled: this.editForm.enabledBool ? 1 : 0,
                    description: this.editForm.description
                };
                if (this.editForm.threshold !== null && this.editForm.threshold !== undefined) {
                    body.threshold = this.editForm.threshold;
                }
                await window.http.put('/risk/rules/' + this.editTarget.id, body);
                ElementPlus.ElMessage.success('规则已更新');
                this.editVisible = false;
                await this.load();
            } finally {
                this.submitting = false;
            }
        }
    }
};
