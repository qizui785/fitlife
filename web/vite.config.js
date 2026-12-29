import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 本地开发：前端跑在 5173，/api 代理到本机 Spring Boot（8080），同源无 CORS
// 线上部署：构建产物交给 nginx 托管，/api 由同一个 nginx 反代
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  },
  build: {
    outDir: 'dist',
    assetsDir: 'assets'
  }
})
