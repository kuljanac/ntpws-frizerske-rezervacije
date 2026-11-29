import { defineConfig } from '@playwright/test'

const port = Number(process.env.SALON_FRONTEND_PORT || 5173)
const baseURL = 'http://localhost:' + port

export default defineConfig({
  testDir: './e2e',
  timeout: 45_000,
  forbidOnly: Boolean(process.env.CI),
  use: {
    baseURL,
    channel: process.env.PLAYWRIGHT_CHANNEL || undefined,
    actionTimeout: 10_000,
  },
  webServer: {
    command: 'node node_modules/vite/bin/vite.js --host localhost --port ' + port,
    url: baseURL,
    reuseExistingServer: !process.env.CI,
  },
})
