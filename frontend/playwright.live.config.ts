import { defineConfig } from '@playwright/test';

const baseURL = process.env.E2E_BASE_URL || 'http://127.0.0.1:8080';
if (!['localhost', '127.0.0.1', '[::1]'].includes(new URL(baseURL).hostname)) {
    throw new Error('Live tests require a local application with a test database.');
}
export default defineConfig({
    testDir: './live-tests',
    workers: 1,
    timeout: 60_000,
    use: {
        baseURL,
        trace: 'retain-on-failure',
        screenshot: 'only-on-failure',
        viewport: { width: 390, height: 844 },
    },
});
