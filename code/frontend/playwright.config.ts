import { defineConfig } from '@playwright/test';
const database = `data/e2e-${Date.now()}-${process.pid}.db`;
export default defineConfig({
  testDir: 'tests/e2e',
  timeout: 60000,
  expect: { timeout: 10000 },
  workers: 1,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: 'http://127.0.0.1:15173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  webServer: [
    {
      command: `java --enable-native-access=ALL-UNNAMED -jar target/takeaway-1.0.0.jar --server.port=18080 --spring.profiles.active=demo --app.database=${database}`,
      cwd: '../backend',
      url: 'http://127.0.0.1:18080/openapi.json',
      reuseExistingServer: false,
      timeout: 60000,
    },
    {
      command: 'npm run dev -- --port 15173',
      url: 'http://127.0.0.1:15173',
      env: { VITE_API_TARGET: 'http://127.0.0.1:18080' },
      reuseExistingServer: false,
      timeout: 30000,
    },
  ],
});
