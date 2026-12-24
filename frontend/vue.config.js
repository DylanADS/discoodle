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
