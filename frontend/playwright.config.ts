import { defineConfig } from '@playwright/test';

export default defineConfig({
    testDir: './tests',
    fullyParallel: true,
    retries: 0,
    use: {
        baseURL: 'http://127.0.0.1:5173',
        trace: 'retain-on-failure',
        launchOptions: process.env.CHROMIUM_PATH
            ? { executablePath: process.env.CHROMIUM_PATH, args: ['--no-sandbox'] }
            : undefined,
    },
    webServer: {
        command: 'npm run build && npm run preview -- --host 127.0.0.1 --port 5173 --strictPort',
        url: 'http://127.0.0.1:5173',
        reuseExistingServer: false,
        timeout: 120_000,
    },
    projects: [
        { name: 'mobile-ru', use: { viewport: { width: 360, height: 800 } } },
        { name: 'desktop-ru', use: { viewport: { width: 1280, height: 900 } } },
    ],
});
