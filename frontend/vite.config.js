import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  return {
    plugins: [vue()],
    server: {
      proxy: {
        '/api/v1': { target: env.PAPER_READER_API_TARGET || 'http://localhost:8080' },
      },
    },
  }
})
