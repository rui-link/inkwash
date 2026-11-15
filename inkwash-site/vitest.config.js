import { fileURLToPath } from 'node:url';

import vue from '@vitejs/plugin-vue';
import { defineConfig, configDefaults } from 'vitest/config';

const r = (p) => fileURLToPath(new URL(p, import.meta.url));

export default defineConfig({
  configLoader: 'bundled',
  test: {
    environment: 'jsdom',
    exclude: [...configDefaults.exclude, 'e2e/**'],
    root: fileURLToPath(new URL('./', import.meta.url)),
    projects: [
      {
        extends: true,
        test: { name: 'share', include: ['packages/share/tests/**/*.spec.js'] },
      },
      {
        extends: true,
        test: { name: 'admin', include: ['packages/admin/tests/**/*.spec.js'] },
        plugins: [vue()],
        resolve: {
          alias: {
            '@': r('./packages/admin/src'),
            // SFC 模板的静态 <img src="/logo.svg"> 会被 vue 插件转成 asset
            // import，测试环境里 fileURLToPath 解析失败 → 别名指到真实文件
            '/logo.svg': r('./packages/admin/src/assets/logo.svg'),
          },
        },
      },
      {
        extends: true,
        test: { name: 'web', include: ['packages/web/tests/**/*.spec.js'] },
        plugins: [vue()],
        resolve: {
          alias: {
            '@': r('./packages/web/src'),
            '/logo.svg': r('./packages/admin/src/assets/logo.svg'),
            // share SFC 组件按相对路径进测试时, element-plus 的解析起点是
            // packages/share/src(该包未声明 element-plus 依赖) → 指到 web 自身依赖
            'element-plus': r('./packages/web/node_modules/element-plus'),
          },
        },
      },
    ],
  },
});
