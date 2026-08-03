import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    host: '0.0.0.0',
    port: 5173,
    // 允许 cloudflared 隧道的随机域名访问 dev server
    allowedHosts: true,
    proxy: {
      // 开发期把 /api 代理到 api-server, 避免跨域
      '/api': {
        target: 'http://localhost:8083',
        changeOrigin: true
      }
    }
  }
})
