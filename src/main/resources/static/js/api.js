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

    window.ArenaPalette = {
        primary: '#1f6b58',
        accent: '#c26b31',
        blue: '#476a8a',
        danger: '#b3402f',
        success: '#2f7d5b',
        gold: '#b78a2e',
        muted: '#8a948d'
    };

    if (window.echarts) {
        window.echarts.registerTheme('arena', {
            color: ['#1f6b58', '#c26b31', '#476a8a', '#9a6b43', '#6f8f5a', '#b3402f'],
            backgroundColor: 'transparent',
            textStyle: {
                fontFamily: '"Microsoft YaHei", "PingFang SC", "Helvetica Neue", Arial, sans-serif',
                color: '#3d463f'
            },
            legend: {textStyle: {color: '#3d463f', fontSize: 12}},
            tooltip: {
                backgroundColor: '#16211c',
                borderColor: '#16211c',
                borderWidth: 0,
                textStyle: {color: '#f3efe4', fontSize: 12}
            },
            categoryAxis: {
                axisLine: {lineStyle: {color: '#c9c2b3'}},
                axisTick: {lineStyle: {color: '#c9c2b3'}},
                axisLabel: {color: '#6f776f', fontSize: 11},
                splitLine: {show: false}
            },
            valueAxis: {
                axisLine: {show: false},
                axisTick: {show: false},
                axisLabel: {color: '#6f776f', fontSize: 11},
                splitLine: {lineStyle: {color: '#e6e1d6'}}
            }
        });
    }

    window.makeChart = function (el, option) {
        if (!el || !window.echarts) {
            return null;
        }
        const chart = window.echarts.init(el, 'arena');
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
})();
