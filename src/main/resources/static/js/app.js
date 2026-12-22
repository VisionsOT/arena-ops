(function () {
    const Layout = {
        template: `
            <el-container class="layout">
                <el-aside width="236px" class="sidebar">
                    <div class="logo">
                        <span class="logo-mark">A</span>
                        <span class="logo-text">ARENA<em>/OPS</em><small>GENERAL CORE // LOL ADAPTER</small></span>
                    </div>
                    <div class="side-plate">
                        <span class="side-plate-dot"></span>
                        <span>LOCAL CONSOLE</span>
                        <span class="side-plate-ver">v1.0</span>
                    </div>
                    <el-menu :default-active="activePath" router>
                        <template v-for="g in menus" :key="g.title">
                            <el-menu-item-group :title="g.title">
                                <el-menu-item v-for="m in g.items" :key="m.path" :index="m.path">
                                    <span class="menu-code">{{ m.code }}</span>
                                    <span class="menu-label">{{ m.label }}</span>
                                </el-menu-item>
                            </el-menu-item-group>
                        </template>
                    </el-menu>
                    <div class="sidebar-foot">
                        <div class="foot-row"><span class="foot-dot"></span><span>MySQL 8 · 127.0.0.1:3306</span></div>
                        <div class="foot-row foot-muted">单 jar 部署 · 25 张表 · 无外网 CDN</div>
                    </div>
                </el-aside>
                <el-container class="shell-main">
                    <el-header class="header">
                        <div class="header-left">
                            <span class="header-kicker">{{ currentGroup }}</span>
                            <span class="header-slash">//</span>
                            <div class="header-title">{{ $route.meta.title || 'ArenaOps' }}</div>
                        </div>
                        <div class="header-user">
                            <el-button link type="primary" class="theme-toggle" @click="toggleTheme">
                                {{ theme === 'light' ? '☾ 夜间模式' : '☀ 白天模式' }}
                            </el-button>
                            <el-button link type="primary" class="header-notice" @click="$router.push('/notifications')">
                                <el-badge :value="unread" :hidden="unread === 0" :max="99">通知</el-badge>
                            </el-button>
                            <el-dropdown trigger="click" @command="onUserCommand">
                                <span class="user-chip">
                                    <span class="user-avatar">{{ avatarText }}</span>
                                    <span class="user-meta">
                                        <b>{{ user.nickname || user.username }}</b>
                                        <small>{{ roleLabel(user.role) }}</small>
                                    </span>
                                    <span class="user-caret">▾</span>
                                </span>
                                <template #dropdown>
                                    <el-dropdown-menu>
                                        <el-dropdown-item command="password" divided>修改密码</el-dropdown-item>
                                        <el-dropdown-item command="logout">退出登录</el-dropdown-item>
                                    </el-dropdown-menu>
                                </template>
                            </el-dropdown>
                        </div>
                    </el-header>
                    <el-main class="main">
                        <router-view :key="$route.fullPath"/>
                    </el-main>
                </el-container>

                <el-dialog v-model="pwVisible" title="修改密码" width="420px">
                    <el-form :model="pwForm" label-width="90px">
                        <el-form-item label="原密码">
                            <el-input v-model="pwForm.oldPassword" type="password" show-password/>
                        </el-form-item>
                        <el-form-item label="新密码">
                            <el-input v-model="pwForm.newPassword" type="password" show-password/>
                        </el-form-item>
                        <el-form-item label="确认新密码">
                            <el-input v-model="pwForm.confirm" type="password" show-password
                                      @keyup.enter="submitPassword"/>
                        </el-form-item>
                    </el-form>
                    <template #footer>
                        <el-button @click="pwVisible = false">取消</el-button>
                        <el-button type="primary" :loading="submittingPw" @click="submitPassword">保存</el-button>
                    </template>
                </el-dialog>
            </el-container>
        `,
        data() {
            return {
                allMenus: [
                    {
                        title: '总览',
                        items: [
                            {path: '/dashboard', code: 'OV', label: '仪表盘', roles: ['ADMIN', 'ANALYST', 'OPERATOR', 'PLAYER']}
                        ]
                    },
                    {
                        title: '数据资产',
                        items: [
                            {path: '/data-center', code: 'DC', label: '数据中心', roles: ['ADMIN']},
                            {path: '/players', code: 'PL', label: '玩家管理', roles: ['ADMIN', 'ANALYST', 'OPERATOR']},
                            {path: '/matches', code: 'MT', label: '对局数据', roles: ['ADMIN', 'ANALYST', 'OPERATOR']}
                        ]
                    },
                    {
                        title: '运营治理',
                        items: [
                            {path: '/risk', code: 'RK', label: '风控任务', roles: ['ADMIN', 'ANALYST', 'OPERATOR']},
                            {path: '/punishments', code: 'PN', label: '处罚记录', roles: ['ADMIN', 'ANALYST', 'OPERATOR']},
                            {path: '/tickets', code: 'TK', label: '工单中心', roles: ['ADMIN', 'OPERATOR']}
                        ]
                    },
                    {
                        title: '分析实验',
                        items: [
                            {path: '/experiments', code: 'EX', label: '匹配实验台', roles: ['ADMIN', 'ANALYST']},
                            {path: '/risk-stats', code: 'RS', label: '风控评测', roles: ['ADMIN', 'ANALYST']},
                            {path: '/economy', code: 'EC', label: '经济模拟', roles: ['ADMIN', 'ANALYST']},
                            {path: '/tournaments', code: 'SW', label: '瑞士轮赛制', roles: ['ADMIN', 'ANALYST', 'OPERATOR']}
                        ]
                    },
                    {
                        title: '我的',
                        items: [
                            {path: '/my', code: 'MY', label: '我的空间', roles: ['PLAYER']},
                            {path: '/notifications', code: 'NT', label: '通知中心', roles: ['ADMIN', 'ANALYST', 'OPERATOR', 'PLAYER']}
                        ]
                    },
                    {
                        title: '系统',
                        items: [
                            {path: '/logs', code: 'LG', label: '操作日志', roles: ['ADMIN']}
                        ]
                    }
                ],
                theme: window.getTheme(),
                pwVisible: false,
                pwForm: {oldPassword: '', newPassword: '', confirm: ''},
                submittingPw: false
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
            avatarText() {
                const name = this.user.nickname || this.user.username || 'A';
                return String(name).trim().charAt(0).toUpperCase();
            },
            currentGroup() {
                const active = this.activePath;
                for (const g of this.menus) {
                    for (const m of g.items) {
                        if (m.path === active) {
                            return g.title;
                        }
                    }
                }
                return this.$route.meta.title || 'ARENA OPS';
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
            toggleTheme() {
                window.toggleTheme();
            },
            onUserCommand(cmd) {
                if (cmd === 'password') {
                    this.openPassword();
                } else if (cmd === 'logout') {
                    this.logout();
                }
            },
            openPassword() {
                this.pwForm = {oldPassword: '', newPassword: '', confirm: ''};
                this.pwVisible = true;
            },
            async submitPassword() {
                if (!this.pwForm.oldPassword || !this.pwForm.newPassword) {
                    ElementPlus.ElMessage.warning('请填写原密码和新密码');
                    return;
                }
                if (this.pwForm.newPassword !== this.pwForm.confirm) {
                    ElementPlus.ElMessage.warning('两次输入的新密码不一致');
                    return;
                }
                this.submittingPw = true;
                try {
                    await window.http.put('/auth/password', {
                        oldPassword: this.pwForm.oldPassword,
                        newPassword: this.pwForm.newPassword
                    });
                    ElementPlus.ElMessage.success('密码已修改，请重新登录');
                    this.pwVisible = false;
                    window.store.user = null;
                    window.store.unread = 0;
                    this.$router.push('/login');
                } finally {
                    this.submittingPw = false;
                }
            },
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
                {path: 'data-center', component: window.DataCenterPage,
                    meta: {title: '数据中心', roles: ['ADMIN']}},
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
