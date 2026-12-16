(function () {
    const Layout = {
        template: `
            <el-container class="layout">
                <el-aside width="220px" class="sidebar">
                    <div class="logo">
                        <span class="logo-mark">A</span>
                        <span class="logo-text">ARENA<em>OPS</em></span>
                    </div>
                    <el-menu :default-active="activePath" router>
                        <template v-for="g in menus" :key="g.title">
                            <el-menu-item-group :title="g.title">
                                <el-menu-item v-for="m in g.items" :key="m.path" :index="m.path">
                                    {{ m.label }}
                                </el-menu-item>
                            </el-menu-item-group>
                        </template>
                    </el-menu>
                </el-aside>
                <el-container>
                    <el-header class="header">
                        <div class="header-title">{{ $route.meta.title || 'ArenaOps' }}</div>
                        <div class="header-user">
                            <el-badge :value="unread" :hidden="unread === 0" :max="99">
                                <el-button link type="primary" @click="$router.push('/notifications')">通知</el-button>
                            </el-badge>
                            <span>{{ user.nickname }}</span>
                            <el-tag size="small" :type="roleTagType(user.role)">{{ roleLabel(user.role) }}</el-tag>
                            <el-button link type="primary" @click="logout">退出登录</el-button>
                        </div>
                    </el-header>
                    <el-main class="main">
                        <router-view :key="$route.fullPath"/>
                    </el-main>
                </el-container>
            </el-container>
        `,
        data() {
            return {
                allMenus: [
                    {
                        title: '总览',
                        items: [
                            {path: '/dashboard', label: '仪表盘', roles: ['ADMIN', 'ANALYST', 'OPERATOR', 'PLAYER']}
                        ]
                    },
                    {
                        title: '运营',
                        items: [
                            {path: '/players', label: '玩家管理', roles: ['ADMIN', 'ANALYST', 'OPERATOR']},
                            {path: '/matches', label: '对局数据', roles: ['ADMIN', 'ANALYST', 'OPERATOR']},
                            {path: '/risk', label: '风控任务', roles: ['ADMIN', 'ANALYST', 'OPERATOR']},
                            {path: '/punishments', label: '处罚记录', roles: ['ADMIN', 'ANALYST', 'OPERATOR']},
                            {path: '/tickets', label: '工单中心', roles: ['ADMIN', 'OPERATOR']}
                        ]
                    },
                    {
                        title: '分析',
                        items: [
                            {path: '/experiments', label: '匹配实验台', roles: ['ADMIN', 'ANALYST']},
                            {path: '/risk-stats', label: '风控评测', roles: ['ADMIN', 'ANALYST']},
                            {path: '/economy', label: '经济模拟', roles: ['ADMIN', 'ANALYST']},
                            {path: '/tournaments', label: '瑞士轮赛制', roles: ['ADMIN', 'ANALYST', 'OPERATOR']}
                        ]
                    },
                    {
                        title: '我的',
                        items: [
                            {path: '/my', label: '我的空间', roles: ['PLAYER']},
                            {path: '/notifications', label: '通知中心', roles: ['ADMIN', 'ANALYST', 'OPERATOR', 'PLAYER']}
                        ]
                    },
                    {
                        title: '系统',
                        items: [
                            {path: '/logs', label: '操作日志', roles: ['ADMIN']}
                        ]
                    }
                ]
            };
        },
        computed: {
            user() {
                return window.store.user || {};
            },
            unread() {
                return window.store.unread || 0;
            },
            activePath() {
                return this.$route.meta.active || this.$route.path;
            },
            menus() {
                const role = this.user.role;
                const out = [];
                this.allMenus.forEach(g => {
                    const items = g.items.filter(m => m.roles.indexOf(role) >= 0);
                    if (items.length) {
                        out.push({title: g.title, items: items});
                    }
                });
                return out;
            }
        },
        watch: {
            '$route.fullPath'() {
                window.refreshUnread();
            }
        },
        methods: {
            roleLabel: window.roleLabel,
            roleTagType: window.roleTagType,
            async logout() {
                try {
                    await window.http.post('/auth/logout', null, {skipError: true});
                } catch (e) {
                    // 退出失败也清理本地状态
                }
                window.store.user = null;
                window.store.unread = 0;
                this.$router.push('/login');
                ElementPlus.ElMessage.success('已退出登录');
            }
        }
    };

    const routes = [
        {
            path: '/login',
            component: window.LoginPage,
            meta: {public: true, title: '登录'}
        },
        {
            path: '/',
            component: Layout,
            redirect: '/dashboard',
            children: [
                {path: 'dashboard', component: window.DashboardPage,
                    meta: {title: '仪表盘', roles: ['ADMIN', 'ANALYST', 'OPERATOR', 'PLAYER']}},
                {path: 'players', component: window.PlayersPage,
                    meta: {title: '玩家管理', roles: ['ADMIN', 'ANALYST', 'OPERATOR']}},
                {path: 'matches', component: window.MatchesPage,
                    meta: {title: '对局数据', roles: ['ADMIN', 'ANALYST', 'OPERATOR']}},
                {path: 'risk', component: window.RiskPage,
                    meta: {title: '风控任务', roles: ['ADMIN', 'ANALYST', 'OPERATOR']}},
                {path: 'risk-stats', component: window.RiskStatsPage,
                    meta: {title: '风控评测', roles: ['ADMIN', 'ANALYST']}},
                {path: 'punishments', component: window.PunishmentsPage,
                    meta: {title: '处罚记录', roles: ['ADMIN', 'ANALYST', 'OPERATOR']}},
                {path: 'tickets', component: window.TicketsPage,
                    meta: {title: '工单中心', roles: ['ADMIN', 'OPERATOR']}},
                {path: 'experiments', component: window.ExperimentsPage,
                    meta: {title: '匹配实验台', roles: ['ADMIN', 'ANALYST']}},
                {path: 'economy', component: window.EconomyPage,
                    meta: {title: '经济模拟', roles: ['ADMIN', 'ANALYST']}},
                {path: 'tournaments', component: window.TournamentPage,
                    meta: {title: '瑞士轮赛制', roles: ['ADMIN', 'ANALYST', 'OPERATOR']}},
                {path: 'logs', component: window.LogsPage,
                    meta: {title: '操作日志', roles: ['ADMIN']}},
                {path: 'notifications', component: window.NotificationsPage,
                    meta: {title: '通知中心', roles: ['ADMIN', 'ANALYST', 'OPERATOR', 'PLAYER']}},
                {path: 'my', component: window.MyPage,
                    meta: {title: '我的空间', roles: ['PLAYER']}}
            ]
        },
        {
            path: '/:pathMatch(.*)*',
            redirect: '/dashboard'
        }
    ];

    const router = VueRouter.createRouter({
        history: VueRouter.createWebHashHistory(),
        routes: routes
    });

    router.beforeEach(async (to) => {
        if (to.meta.public) {
            return window.store.user ? '/dashboard' : true;
        }
        if (!window.store.user) {
            try {
                await window.loadMe();
            } catch (e) {
                return '/login';
            }
        }
        if (to.meta.roles && to.meta.roles.indexOf(window.store.user.role) < 0) {
            return '/dashboard';
        }
        return true;
    });

    const App = {
        template: '<router-view />'
    };

    Vue.createApp(App)
        .use(router)
        .use(ElementPlus)
        .mount('#app');
})();
