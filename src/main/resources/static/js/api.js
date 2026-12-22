(function () {
    const http = axios.create({
        baseURL: '/api',
        timeout: 180000
    });

    http.interceptors.response.use(
        function (response) {
            const body = response.data;
            if (body && typeof body.code !== 'undefined' && body.code !== 200) {
                if (body.code === 401) {
                    window.store.user = null;
                    if (location.hash !== '#/login') {
                        location.hash = '#/login';
                    }
                }
                if (!(response.config && response.config.skipError)) {
                    ElementPlus.ElMessage.error(body.message || '请求失败');
                }
                return Promise.reject(new Error(body.message || '请求失败'));
            }
            return body ? body.data : null;
        },
        function (error) {
            const message = error.response
                ? '服务异常（HTTP ' + error.response.status + '）'
                : '网络连接失败，请检查服务是否启动';
            if (!(error.config && error.config.skipError)) {
                ElementPlus.ElMessage.error(message);
            }
            return Promise.reject(new Error(message));
        }
    );

    window.http = http;
    window.store = Vue.reactive({
        user: null,
        unread: 0
    });

    window.roleLabel = function (role) {
        const map = {ADMIN: '管理员', ANALYST: '风控分析', OPERATOR: '运营客服', PLAYER: '玩家'};
        return map[role] || role || '-';
    };

    window.roleTagType = function (role) {
        const map = {ADMIN: 'danger', ANALYST: 'warning', OPERATOR: 'success', PLAYER: 'info'};
        return map[role] || 'info';
    };

    window.loadMe = async function () {
        const me = await http.get('/auth/me', {skipError: true});
        window.store.user = me;
        await window.refreshUnread();
        return me;
    };

    window.refreshUnread = async function () {
        if (!window.store.user) {
            window.store.unread = 0;
            return;
        }
        try {
            const data = await http.get('/notifications/unread-count', {skipError: true});
            window.store.unread = (data && data.count) || 0;
        } catch (e) {
            window.store.unread = 0;
        }
    };

    window.hasRole = function () {
        const roles = Array.prototype.slice.call(arguments);
        return !!(window.store.user && roles.indexOf(window.store.user.role) >= 0);
    };

    // ---------- 主题：默认夜间，可选白天；保存在 localStorage ----------
    window.THEME_KEY = 'arenaops-theme';

    window.getTheme = function () {
        try {
            return localStorage.getItem(window.THEME_KEY) === 'light' ? 'light' : 'dark';
        } catch (e) {
            return 'dark';
        }
    };

    window.applyTheme = function (theme) {
        const t = theme === 'light' ? 'light' : 'dark';
        document.documentElement.setAttribute('data-theme', t);
        try {
            localStorage.setItem(window.THEME_KEY, t);
        } catch (e) {
            // 隐私模式下可能不可写，忽略
        }
        return t;
    };

    window.toggleTheme = function () {
        window.applyTheme(window.getTheme() === 'light' ? 'dark' : 'light');
        // 图表是 canvas 绘制，重载后用对应主题重新渲染
        window.location.reload();
    };

    window.applyTheme(window.getTheme());

    const light = window.getTheme() === 'light';
    window.ArenaPalette = light ? {
        primary: '#2f8b4c',
        accent: '#c96a12',
        blue: '#1b8794',
        danger: '#c84545',
        success: '#2f8b4c',
        gold: '#b57a12',
        muted: '#718477'
    } : {
        primary: '#c7ff3f',
        accent: '#ff8a1f',
        blue: '#5de8ff',
        danger: '#ff5c5c',
        success: '#9dff5c',
        gold: '#ffe066',
        muted: '#7d8c83'
    };

    if (window.echarts) {
        window.echarts.registerTheme('arena', {
            color: ['#c7ff3f', '#ff8a1f', '#5de8ff', '#ff5c8a', '#ffe066', '#9dff5c'],
            backgroundColor: 'transparent',
            textStyle: {
                fontFamily: '"Bahnschrift", "Microsoft YaHei", "PingFang SC", sans-serif',
                color: '#c8d2c9'
            },
            legend: {textStyle: {color: '#b8c7bd', fontSize: 12}},
            tooltip: {
                backgroundColor: '#050806',
                borderColor: '#c7ff3f',
                borderWidth: 1,
                textStyle: {color: '#f3f1e6', fontSize: 12}
            },
            categoryAxis: {
                axisLine: {lineStyle: {color: '#44584a'}},
                axisTick: {lineStyle: {color: '#44584a'}},
                axisLabel: {color: '#8a9b90', fontSize: 11},
                splitLine: {show: false}
            },
            valueAxis: {
                axisLine: {show: false},
                axisTick: {show: false},
                axisLabel: {color: '#8a9b90', fontSize: 11},
                splitLine: {lineStyle: {color: '#1e2b23'}}
            }
        });
        window.echarts.registerTheme('arena-light', {
            color: ['#2f8b4c', '#c96a12', '#1b8794', '#c84570', '#b57a12', '#3e9b68'],
            backgroundColor: 'transparent',
            textStyle: {
                fontFamily: '"Bahnschrift", "Microsoft YaHei", "PingFang SC", sans-serif',
                color: '#405548'
            },
            legend: {textStyle: {color: '#405548', fontSize: 12}},
            tooltip: {
                backgroundColor: '#ffffff',
                borderColor: '#2f8b4c',
                borderWidth: 1,
                textStyle: {color: '#17251d', fontSize: 12}
            },
            categoryAxis: {
                axisLine: {lineStyle: {color: '#b9cbbd'}},
                axisTick: {lineStyle: {color: '#b9cbbd'}},
                axisLabel: {color: '#506356', fontSize: 11},
                splitLine: {show: false}
            },
            valueAxis: {
                axisLine: {show: false},
                axisTick: {show: false},
                axisLabel: {color: '#506356', fontSize: 11},
                splitLine: {lineStyle: {color: '#e2ebe3'}}
            }
        });
    }

    window.makeChart = function (el, option) {
        if (!el || !window.echarts) {
            return null;
        }
        const chart = window.echarts.init(el, window.getTheme() === 'light' ? 'arena-light' : 'arena');
        chart.setOption(option);
        const onResize = function () {
            chart.resize();
        };
        window.addEventListener('resize', onResize);
        return {
            chart: chart,
            setOption: function (opt) {
                chart.setOption(opt, true);
            },
            dispose: function () {
                window.removeEventListener('resize', onResize);
                chart.dispose();
            }
        };
    };

    window.formatTime = function (v) {
        if (!v) {
            return '-';
        }
        return String(v).replace('T', ' ');
    };

    window.jsonPretty = function (v) {
        try {
            return JSON.stringify(v, null, 2);
        } catch (e) {
            return String(v);
        }
    };

    // 方法目录：按游戏加载 GENERAL + GAME_SPECIFIC 方法，按 category 过滤
    window.loadGameMethods = async function (gameCode, category, fallback) {
        try {
            const list = await window.http.get('/games/' + gameCode + '/methods', {skipError: true});
            return (list || []).filter(m => !category || m.category === category);
        } catch (e) {
            return fallback || [];
        }
    };

    window.methodLabel = function (m) {
        if (!m) {
            return '';
        }
        const scope = m.scope === 'GAME_SPECIFIC' ? ((m.gameCode || '') + ' 专属') : '通用';
        const planned = m.status && m.status !== 'ACTIVE' ? '（计划中）' : '';
        return '[' + scope + '] ' + (m.name || m.code) + planned;
    };

    window.methodDisabled = function (m) {
        return !!(m && m.status && m.status !== 'ACTIVE');
    };
})();
