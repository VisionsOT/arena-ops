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
        primary: '#6eb596',
        accent: '#d08a5a',
        blue: '#6f93b8',
        danger: '#d06a5c',
        success: '#5fa885',
        gold: '#c9a86a',
        muted: '#7e8e84'
    };

    if (window.echarts) {
        window.echarts.registerTheme('arena', {
            color: ['#6eb596', '#d08a5a', '#6f93b8', '#c9a86a', '#8aa37a', '#d06a5c'],
            backgroundColor: 'transparent',
            textStyle: {
                fontFamily: '"Microsoft YaHei", "PingFang SC", "Helvetica Neue", Arial, sans-serif',
                color: '#bcc7bf'
            },
            legend: {textStyle: {color: '#a8b5ac', fontSize: 12}},
            tooltip: {
                backgroundColor: '#0a0f0d',
                borderColor: '#2a3830',
                borderWidth: 1,
                textStyle: {color: '#e9e4d6', fontSize: 12}
            },
            categoryAxis: {
                axisLine: {lineStyle: {color: '#3a4a41'}},
                axisTick: {lineStyle: {color: '#3a4a41'}},
                axisLabel: {color: '#819087', fontSize: 11},
                splitLine: {show: false}
            },
            valueAxis: {
                axisLine: {show: false},
                axisTick: {show: false},
                axisLabel: {color: '#819087', fontSize: 11},
                splitLine: {lineStyle: {color: '#202c25'}}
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
