import { defineConfig } from '@playwright/test'

const baseURL = 'http://localhost:5173'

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
    command: 'node node_modules/vite/bin/vite.js --host localhost',
    url: baseURL,
    reuseExistingServer: !process.env.CI,
  },
})
