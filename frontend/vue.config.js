module.exports = {
    chainWebpack: (config) => {
        config.module
            .rule('mjs')
            .test(/\.mjs$/)
            .include.add(/node_modules/)
            .end()
            .type('javascript/auto')
            .use('babel-loader')
            .loader('babel-loader')
            .end();

            config.plugin('define').tap((args) => {
                args[0]['__VUE_PROD_HYDRATION_MISMATCH_DETAILS__'] = JSON.stringify(false);
                return args;
            });
    },
    devServer: {
        proxy: {
            '^/api': {
                target: 'http://127.0.0.1:8081',
                changeOrigin: true,
            },
            '/ws': {
                target: 'http://127.0.0.1:8081',
                ws: true,
                changeOrigin: true,
                logLevel: 'debug',
            },
        },
    },
};
