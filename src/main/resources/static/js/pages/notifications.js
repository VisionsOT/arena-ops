window.NotificationsPage = {
    template: `
        <div>
            <div class="page-card">
                <div class="page-head">
                    <div>
                        <div class="page-title">通知中心</div>
                        <div class="page-sub">处罚、申诉、工单、实验等站内通知；只能查看和操作自己的通知</div>
                    </div>
                    <div class="page-head-right">
                        <el-button type="primary" plain @click="markAll">全部标为已读</el-button>
                        <el-button @click="load">刷新</el-button>
                    </div>
                </div>
                <div class="filter-bar">
                    <el-select v-model="query.isRead" placeholder="阅读状态" clearable style="width: 130px">
                        <el-option label="未读" :value="0"/>
                        <el-option label="已读" :value="1"/>
                    </el-select>
                    <el-button type="primary" @click="search">查询</el-button>
                    <el-button @click="reset">重置</el-button>
                </div>
                <el-table :data="rows" v-loading="loading" size="small" stripe>
                    <el-table-column prop="id" label="ID" width="65"/>
                    <el-table-column prop="type" label="类型" width="100"/>
                    <el-table-column prop="title" label="标题" width="180"/>
                    <el-table-column prop="content" label="内容" min-width="260" show-overflow-tooltip/>
                    <el-table-column prop="relatedId" label="关联 ID" width="90"/>
                    <el-table-column prop="createdAt" label="时间" width="160"/>
                    <el-table-column label="状态" width="80">
                        <template #default="{row}">
                            <el-tag :type="row.isRead === 1 ? 'info' : 'danger'" size="small">
                                {{ row.isRead === 1 ? '已读' : '未读' }}
                            </el-tag>
                        </template>
                    </el-table-column>
                    <el-table-column label="操作" width="90">
                        <template #default="{row}">
                            <el-button v-if="row.isRead !== 1" link type="primary" @click="markRead(row)">标为已读</el-button>
                        </template>
                    </el-table-column>
                </el-table>
                <div class="table-footer">
                    <el-pagination background layout="total, prev, pager, next"
                                   :total="total" v-model:current-page="query.page"
                                   :page-size="10" @current-change="load"/>
                </div>
            </div>
        </div>
    `,
    data() {
        return {
            loading: false, rows: [], total: 0,
            query: {isRead: null, page: 1}
        };
    },
    mounted() { this.load(); },
    methods: {
        params() {
            const p = {page: this.query.page, size: 10};
            if (this.query.isRead !== null && this.query.isRead !== '' && this.query.isRead !== undefined) {
                p.isRead = this.query.isRead;
            }
            return p;
        },
        async load() {
            this.loading = true;
            try {
                const data = await window.http.get('/notifications', {params: this.params()});
                this.rows = data.list || [];
                this.total = data.total || 0;
                await window.refreshUnread();
            } finally {
                this.loading = false;
            }
        },
        search() { this.query.page = 1; this.load(); },
        reset() { this.query = {isRead: null, page: 1}; this.load(); },
        async markRead(row) {
            await window.http.put('/notifications/' + row.id + '/read');
            await this.load();
        },
        async markAll() {
            await window.http.put('/notifications/read-all');
            ElementPlus.ElMessage.success('已全部标为已读');
            await this.load();
        }
    }
};
