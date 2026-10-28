const { test, expect } = require('@playwright/test');
const { change } = require('../support/responses');
const { selectLanguage } = require('../support/scenario');

const driverId = 'ce644917-2810-58dc-bb37-c5d765d2b13d';
const tripId = 'ef6630bb-4f67-5f32-a1e5-3a76a5f0ebcc';

async function ready(page, url) {
    await page.goto(url);
    await expect(page.locator('body')).toHaveClass(/is-ready/);
    await page.evaluate(() => document.fonts.ready);
    await expect(page.locator('.sg-state--loading:visible')).toHaveCount(0);
}

async function login(page, email, language) {
    await ready(page, '/login.html');
    await page.locator('#login-email').fill(email);
    await page.locator('#login-password').fill('qwer');
    await change(page, '/api/auth/login', () => page.locator('#login-form [type="submit"]').click(), 204);
    await expect(page).not.toHaveURL(/login\.html/);
    await expect(page.locator('body')).toHaveClass(/is-ready/);
    if (await page.locator('html').getAttribute('lang') !== language) {
        await change(page, '/api/account/language', () => selectLanguage(page, language));
    }
}

async function checkScreen(page, testInfo, name) {
    await page.evaluate(() => document.fonts.ready);
    const overflow = await page.evaluate(() => {
        const root = document.documentElement;
        return { viewport: root.clientWidth, content: root.scrollWidth };
    });
    expect(overflow.content, `${name}: горизонтальное переполнение`).toBeLessThanOrEqual(overflow.viewport + 1);
    const untranslated = await page.locator('[data-i18n]:visible').evaluateAll(elements => elements
        .filter(element => element.textContent.trim() === element.dataset.i18n)
        .map(element => element.dataset.i18n));
    expect(untranslated, `${name}: непереведённые подписи`).toEqual([]);
    const screenshot = testInfo.outputPath(`${name}.png`);
    await page.screenshot({ path: screenshot, fullPage: true });
    await testInfo.attach(name, { path: screenshot, contentType: 'image/png' });
}

test('Главная, поиск и мои заказы переключаются без загрузки документа и общих файлов', async ({ page }, testInfo) => {
    await login(page, 'client1@demo.test', testInfo.project.metadata.language);
    await ready(page, '/');
    await page.evaluate(() => { window.navigationCheck = 'same-document'; });
    const documents = [];
    const assets = [];
    const requests = [];
    page.on('request', request => {
        const url = new URL(request.url());
        if (request.isNavigationRequest()) documents.push(url.pathname);
        if (/\/(?:assets|i18n|vendor)\//.test(url.pathname)) assets.push(url.pathname);
        if (url.pathname.startsWith('/api/my/')) requests.push(url.pathname);
    });
    const nav = key => page.locator(`[data-nav="${key}"]:visible`).first();
    await nav('search').click();
    await expect(page.locator('html')).toHaveAttribute('data-view', 'search');
    await expect(page.locator('#search-form')).toBeVisible();
    await nav('my').click();
    await expect(page.locator('html')).toHaveAttribute('data-view', 'my');
    await expect(page.locator('#my-list .sg-state--loading')).toHaveCount(0);
    const initialRequests = requests.length;
    expect(initialRequests).toBeGreaterThan(0);
    await nav('home').click();
    await expect(page.locator('html')).toHaveAttribute('data-view', 'home');
    await page.goBack();
    await expect(page.locator('html')).toHaveAttribute('data-view', 'my');
    await expect(page.locator('#my-list .sg-state--loading')).toHaveCount(0);
    expect(requests.length).toBeGreaterThan(initialRequests);
    await page.goBack();
    await expect(page.locator('html')).toHaveAttribute('data-view', 'search');
    await page.goForward();
    await expect(page.locator('html')).toHaveAttribute('data-view', 'my');
    expect(await page.evaluate(() => window.navigationCheck)).toBe('same-document');
    expect(documents).toEqual([]);
    expect(assets).toEqual([]);
});

test('Общие файлы берутся из кеша при переходе на отдельную страницу', async ({ page }) => {
    await ready(page, '/');
    test.skip(!await page.locator('script[src^="/assets/"]').count(), 'Версии файлов включаются на сервере');
    await ready(page, '/profile.html');
    const resources = await page.evaluate(() => performance.getEntriesByType('resource')
        .filter(entry => /\/assets\/[^/]+\/(?:css\/common\.css|js\/layout\.js|i18n\/ru\.json|vendor\/onest\/onest-variable\.woff2)$/.test(new URL(entry.name).pathname))
        .map(entry => ({ url: entry.name, transferred: entry.transferSize })));
    expect(resources.length).toBe(4);
    expect(resources.filter(entry => entry.transferred !== 0)).toEqual([]);
});

test('Запрос аккаунта не ждёт загрузки переводов', async ({ page }) => {
    let translationsRequested = false;
    let releaseTranslations;
    const waiting = new Promise(resolve => { releaseTranslations = resolve; });
    await page.route('**/i18n/ru.json', async route => {
        translationsRequested = true;
        await waiting;
        await route.continue();
    });
    const accountRequest = page.waitForRequest(request => new URL(request.url()).pathname === '/api/account');
    await page.goto('/', { waitUntil: 'commit' });
    try {
        await accountRequest;
        await expect.poll(() => translationsRequested).toBe(true);
    } finally {
        releaseTranslations();
    }
    await expect(page.locator('body')).toHaveClass(/is-ready/);
});

test('Клиент: страницы, язык, навигация и отсутствие водительского переключателя', async ({ page }, testInfo) => {
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await login(page, 'client1@demo.test', testInfo.project.metadata.language);
    const pages = [
        ['home-client', '/'],
        ['search-client', '/?view=search'],
        ['orders-client', '/?view=my'],
        ['create-client', '/create.html'],
        ['ride-form', '/create.html?type=ride'],
        ['cargo-form', '/create.html?type=cargo'],
        ['parcel-form', '/create.html?type=parcel'],
        ['profile-client', '/profile.html'],
        ['become-driver', '/profile.html#vehicle'],
        ['settings', '/profile.html#settings'],
        ['public-profile', `/user.html?id=${driverId}`],
        ['trip-details', `/details.html?type=trip&id=${tripId}`]
    ];
    for (const [name, url] of pages) {
        await ready(page, url);
        await expect(page.locator('button[data-role-choice]')).toHaveCount(0);
        await expect(page.locator('html')).toHaveAttribute('lang', testInfo.project.metadata.language);
        await checkScreen(page, testInfo, name);
    }
    expect(errors).toEqual([]);
});

test('Водитель: смена режима, формы автомобиля и сохранение выбора', async ({ page }, testInfo) => {
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await login(page, 'driver2@demo.test', testInfo.project.metadata.language);
    await expect(page.locator('button[data-role-choice="driver"]:visible').first()).toBeVisible();
    await page.locator('button[data-role-choice="driver"]:visible').first().click();
    await expect(page.locator('html')).toHaveAttribute('data-role', 'driver');
    await page.reload();
    await expect(page.locator('body')).toHaveClass(/is-ready/);
    await expect(page.locator('html')).toHaveAttribute('data-role', 'driver');
    for (const [name, url] of [
        ['home-driver', '/'],
        ['search-driver', '/?view=search'],
        ['create-driver', '/create.html'],
        ['trip-form', '/create.html?type=trip'],
        ['free-transport-form', '/create.html?type=free-transport'],
        ['profile-driver', '/profile.html']
    ]) {
        await ready(page, url);
        await checkScreen(page, testInfo, name);
    }
    await page.locator('button[data-role-choice="client"]:visible').first().click();
    await expect(page.locator('html')).toHaveAttribute('data-role', 'client');
    await ready(page, '/');
    await expect(page.locator('html')).toHaveAttribute('data-role', 'client');
    await checkScreen(page, testInfo, 'driver-as-client');
    expect(errors).toEqual([]);
});

test('Подготовленные разделы не имитируют неподключённые операции', async ({ page }, testInfo) => {
    const requests = [];
    const errors = [];
    page.on('request', request => {
        const pathname = new URL(request.url()).pathname;
        if (/^\/api\/(notifications|favorites|animals|admin|password)/.test(pathname)) requests.push(pathname);
    });
    page.on('pageerror', error => errors.push(error.message));
    await login(page, 'client2@demo.test', testInfo.project.metadata.language);
    for (const [name, url] of [
        ['notifications', '/notifications.html'],
        ['favorites', '/favorites.html'],
        ['animals', '/animals.html'],
        ['forgot-password', '/forgot-password.html'],
        ['reset-password', '/reset-password.html?token=ui-audit-token']
    ]) {
        await ready(page, url);
        await checkScreen(page, testInfo, name);
    }
    const adminResponse = await page.request.get('/admin.html');
    expect(adminResponse.status(), 'Раздел администратора недоступен клиенту').toBe(403);
    expect(requests, 'Неподключённые функции не должны вызывать выдуманные API').toEqual([]);
    expect(errors).toEqual([]);
});

test('Отдельные вход и регистрация, безопасный возврат после входа', async ({ page }, testInfo) => {
    await ready(page, '/register.html');
    await selectLanguage(page, testInfo.project.metadata.language);
    await expect(page.locator('#register-form')).toBeVisible();
    await expect(page.locator('#login-form')).toHaveCount(0);
    await expect(page.locator('#role-driver')).toHaveCount(0);
    await checkScreen(page, testInfo, 'register');
    await ready(page, '/login.html?next=https%3A%2F%2Fexample.com%2F');
    await expect(page.locator('#login-form')).toBeVisible();
    await expect(page.locator('#register-form')).toHaveCount(0);
    await checkScreen(page, testInfo, 'login');
    await page.locator('#login-email').fill('client1@demo.test');
    await page.locator('#login-password').fill('qwer');
    await change(page, '/api/auth/login', () => page.locator('#login-form [type="submit"]').click(), 204);
    await expect(page).toHaveURL(new URL('/', testInfo.project.use.baseURL).href);
});

test('Размеры 360, 390, 768, 1440 и ручной выбор версии', async ({ page }, testInfo) => {
    test.skip(testInfo.project.name !== 'desktop-ru', 'Матрица размеров выполняется один раз');
    await login(page, 'client1@demo.test', 'ru');
    for (const width of [360, 390, 768, 1440]) {
        await page.setViewportSize({ width, height: 900 });
        for (const [name, url] of [['home', '/'], ['orders', '/?view=my'], ['profile', '/profile.html'], ['cargo', '/create.html?type=cargo']]) {
            await ready(page, url);
            await checkScreen(page, testInfo, `${name}-${width}`);
        }
    }
    await ready(page, '/profile.html#settings');
    await page.locator('#settings [data-layout-choice="mobile"]').click();
    await expect(page.locator('html')).toHaveAttribute('data-layout', 'mobile');
    await page.reload();
    await expect(page.locator('html')).toHaveAttribute('data-layout', 'mobile');
    await checkScreen(page, testInfo, 'mobile-on-desktop');
    await page.locator('#settings [data-layout-choice="desktop"]').click();
    await expect(page.locator('html')).toHaveAttribute('data-layout', 'desktop');
    await page.locator('#settings [data-layout-choice="auto"]').click();
    await expect(page.locator('html')).toHaveAttribute('data-layout-choice', 'auto');
});

test('Телефон открывает полную версию и возвращается к мобильной', async ({ page }, testInfo) => {
    test.skip(testInfo.project.name !== 'mobile-ru', 'Нужна эмуляция мобильного viewport');
    await login(page, 'client1@demo.test', 'ru');
    await ready(page, '/profile.html#settings');
    await page.locator('#settings [data-layout-choice="desktop"]').click();
    await expect(page.locator('html')).toHaveAttribute('data-layout', 'desktop');
    await expect(page.locator('meta[name="viewport"]')).toHaveAttribute('content', 'width=1200');
    await page.reload();
    await expect(page.locator('html')).toHaveAttribute('data-layout', 'desktop');
    await checkScreen(page, testInfo, 'desktop-on-phone');
    await page.locator('#settings [data-layout-choice="auto"]').click();
    await expect(page.locator('html')).toHaveAttribute('data-layout', 'mobile');
    await checkScreen(page, testInfo, 'phone-auto-restored');
});
