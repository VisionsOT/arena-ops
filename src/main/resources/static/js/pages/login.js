window.LoginPage = {
    template: `
        <div class="login-page">
            <div class="login-theme-toggle">
                <el-button link type="primary" @click="toggleTheme">
                    {{ theme === 'light' ? '☾ 夜间模式' : '☀ 白天模式' }}
                </el-button>
            </div>
            <div class="login-card">
                <div class="login-brand">
                    <div class="brand-mark">A</div>
                    <h1>ArenaOps<br/>游戏运营与对局治理平台</h1>
                    <p class="brand-sub">匹配 · 风控 · 经济 · 赛制，四个可计算的内核</p>
                    <ul class="brand-points">
                        <li>匹配引擎：ELO / Glicko / TrueSkill + 枚举最优分队</li>
                        <li>风控反作弊：8 维特征 + 规则/加权/逻辑回归</li>
                        <li>经济模拟：1000 次蒙特卡洛，输出 P5/P50/P95</li>
                        <li>瑞士轮：约束配对 + Buchholz / SB 破同分</li>
                    </ul>
                    <div class="brand-footer">2026 Java Web 课程项目</div>
                </div>
                <div class="login-panel">
                    <h2 style="margin:0 0 6px;font-size:20px;">登录</h2>
                    <p class="muted" style="margin:0 0 24px;">使用后台账号登录；玩家账号只能访问「我的战绩 / 我的处罚」</p>
                    <el-form :model="form" label-position="top" @submit.prevent>
                        <el-form-item label="用户名">
                            <el-input v-model="form.username" placeholder="请输入用户名" clearable
                                      @keyup.enter="submit"/>
                        </el-form-item>
                        <el-form-item label="密码">
                            <el-input v-model="form.password" type="password" show-password
                                      placeholder="请输入密码" @keyup.enter="submit"/>
                        </el-form-item>
                        <el-button type="primary" class="submit-btn" :loading="loading" @click="submit">
                            登 录
                        </el-button>
                    </el-form>
                    <div class="login-tip">演示账号（点击自动填充）</div>
                    <div class="quick-accounts">
                        <div class="quick-account" v-for="a in accounts" :key="a.u" @click="fill(a)">
                            <b>{{ a.label }} / {{ a.u }}</b>
                            <span>{{ a.p }}</span>
                        </div>
                    </div>
                </div>
            </div>
        </div>
    `,
    data() {
        return {
            loading: false,
            theme: window.getTheme(),
            form: {username: 'admin', password: 'Admin@123'},
            accounts: [
                {label: '管理员', u: 'admin', p: 'Admin@123'},
                {label: '风控分析', u: 'analyst01', p: 'An@123456'},
                {label: '运营客服', u: 'gm01', p: 'Gm@123456'},
                {label: '玩家', u: 'player01', p: 'Pl@123456'}
            ]
        };
    },
    methods: {
        toggleTheme() {
            window.toggleTheme();
        },
        fill(a) {
            this.form.username = a.u;
            this.form.password = a.p;
        },
        async submit() {
            if (!this.form.username || !this.form.password) {
                ElementPlus.ElMessage.warning('请输入用户名和密码');
                return;
            }
            this.loading = true;
            try {
                const user = await window.http.post('/auth/login', this.form, {skipError: true});
                window.store.user = user;
                await window.loadMe();
                ElementPlus.ElMessage.success('欢迎回来，' + user.nickname);
                this.$router.push('/dashboard');
            } catch (e) {
                ElementPlus.ElMessage.error(e.message || '登录失败');
            } finally {
                this.loading = false;
            }
        }
    }
};
