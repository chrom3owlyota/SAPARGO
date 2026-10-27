const { defineConfig } = require('@playwright/test');
const { randomUUID } = require('node:crypto');
const path = require('node:path');

const demo = process.env.E2E_DEMO === '1';
const persistence = process.env.E2E_PERSISTENCE === '1';
const baseURL = process.env.E2E_BASE_URL || 'http://localhost:8080';
const target = new URL(baseURL);
if (!['localhost', '127.0.0.1', '[::1]'].includes(target.hostname)) {
    throw new Error('E2E_BASE_URL должен указывать на локальное приложение с тестовой БД.');
}
process.env.E2E_RUN_DIR ||= path.join(__dirname, '.runs',
    `${new Date().toISOString().replace(/[:.]/g, '-')}-${randomUUID().slice(0, 8)}`);

module.exports = defineConfig({
    testDir: './tests',
    testMatch: persistence ? 'persistence.spec.js' : /(?:flows|checks|ui75|future-features|auth-profile)\.spec\.js/,
    timeout: demo ? 600000 : 180000,
    expect: { timeout: 15000 },
    fullyParallel: false,
    workers: 1,
    retries: 0,
    forbidOnly: Boolean(process.env.CI),
    globalSetup: './support/ready.js',
    reporter: [['list'], ['html', { open: 'never' }]],
    outputDir: './test-results',
    use: {
        baseURL,
        browserName: 'chromium',
        channel: 'chromium',
        headless: !demo,
        screenshot: 'only-on-failure',
        trace: 'retain-on-failure',
        locale: 'ru-RU',
        timezoneId: 'Asia/Bishkek',
        actionTimeout: 15000,
        navigationTimeout: 30000,
        launchOptions: { slowMo: demo ? 250 : 0 }
    },
    projects: [
        { name: 'desktop-ru', use: { viewport: { width: 1280, height: 800 } }, metadata: { language: 'ru' } },
        { name: 'desktop-ky', use: { viewport: { width: 1280, height: 800 } }, metadata: { language: 'ky' } },
        { name: 'mobile-ru', use: { viewport: { width: 360, height: 800 }, isMobile: true, hasTouch: true }, metadata: { language: 'ru' } }
    ]
});
