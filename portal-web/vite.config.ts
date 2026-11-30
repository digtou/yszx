import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

/**
 * 学员端构建配置（02 §4.4、D20 同域分区部署）。
 *
 * 开发态代理：
 *  - /api  → 后端 8080（生产由 Nginx 统一代理，见 deploy/nginx）
 *  - /files → MinIO 9000（去掉 /files 前缀，直连桶对象）
 */
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  return {
    plugins: [vue()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
    },
    server: {
      port: 5173,
      proxy: {
        '/api': {
          target: env.VITE_PROXY_TARGET || 'http://127.0.0.1:8080',
          changeOrigin: true,
        },
        '/files': {
          target: env.VITE_MINIO_TARGET || 'http://127.0.0.1:9000',
          changeOrigin: true,
          rewrite: (path) => path.replace(/^\/files/, ''),
        },
      },
    },
  }
})
