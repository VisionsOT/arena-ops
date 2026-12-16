window.LogsPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">操作日志</div>
                        <div class="page-sub">按操作人 / 模块 / 时间筛选；CSV 导出带 UTF-8 BOM，Excel 可直接打开</div>
                    </div>
                    <div class="page-head-right">
                        <el-button type="primary" plain @click="exportCsv">导出 CSV</el-button>
                    </div>
                </div>
                <div class="filter-bar">
                    <el-input v-model="query.username" placeholder="操作人账号" clearable style="width: 150px"/>
                    <el-input v-model="query.module" placeholder="模块（PLAYER/RISK/...）" clearable style="width: 180px"/>
                    <el-date-picker v-model="query.from" type="datetime" placeholder="开始时间" style="width: 190px"
                                    value-format="YYYY-MM-DD HH:mm:ss"/>
                    <el-date-picker v-model="query.to" type="datetime" placeholder="结束时间" style="width: 190px"
                                    value-format="YYYY-MM-DD HH:mm:ss"/>
                    <el-button type="primary" @click="search">查询</el-button>
                    <el-button @click="reset">重置</el-button>
                </div>
                <el-table :data="rows" v-loading="loading" size="small" stripe>
                    <el-table-column prop="id" label="ID" width="65"/>
                    <el-table-column prop="username" label="操作人" width="110"/>
                    <el-table-column prop="module" label="模块" width="100"/>
                    <el-table-column prop="action" label="动作" width="130"/>
                    <el-table-column prop="detail" label="摘要" min-width="220" show-overflow-tooltip/>
                    <el-table-column prop="ip" label="IP" width="130"/>
                    <el-table-column prop="costMs" label="耗时(ms)" width="90"/>
                    <el-table-column prop="createdAt" label="时间" width="160"/>
                </el-table>
                <div class="table-footer">
                    <el-pagination background layout="total, sizes, prev, pager, next"
                                   :total="total" v-model:current-page="query.page"
                                   v-model:page-size="query.size" :page-sizes="[10, 20, 50, 100]"
                                   @current-change="load" @size-change="search"/>
                </div>
            </div>
        </div>
    `,
    data() {
        return {
            loading: false, rows: [], total: 0,
            query: {username: '', module: '', from: '', to: '', page: 1, size: 10}
        };
    },
    mounted() { this.load(); },
    methods: {
        params() {
            const q = this.query;
            const p = {page: q.page, size: q.size};
            if (q.username) p.username = q.username;
            if (q.module) p.module = q.module;
            if (q.from) p.from = q.from;
            if (q.to) p.to = q.to;
            return p;
        },
        async load() {
            this.loading = true;
            try {
                const data = await window.http.get('/logs', {params: this.params()});
                this.rows = data.list || [];
                this.total = data.total || 0;
            } finally {
                this.loading = false;
            }
        },
        search() { this.query.page = 1; this.load(); },
        reset() { this.query = {username: '', module: '', from: '', to: '', page: 1, size: 10}; this.load(); },
        exportCsv() {
            const p = this.params();
            const qs = Object.keys(p).map(k => encodeURIComponent(k) + '=' + encodeURIComponent(p[k])).join('&');
            window.open('/api/logs/export?' + qs, '_blank');
        }
    }
};
