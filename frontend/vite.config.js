import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    // ポートは 5173 固定（使用中なら別ポートにせずエラーにする。CLAUDE.md のサーバー起動ルール）
    port: 5173,
    strictPort: true,
    // /api は Spring Boot（8080）へ中継する。画面と API が同一オリジンになるので Cookie がそのまま使える
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
