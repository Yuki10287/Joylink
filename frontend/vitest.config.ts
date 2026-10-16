import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'
export default defineConfig({ plugins: [vue()], test: {
 environment: 'happy-dom', restoreMocks: true,
 // 与 Vite 保持相同的 CJS 互操作，确保 Element Plus 的 async-validator 真正执行。
 server: { deps: { inline: ['element-plus'] } },
} })
