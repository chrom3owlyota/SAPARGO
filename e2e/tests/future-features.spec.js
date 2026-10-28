const { test, expect } = require('@playwright/test');
const fs = require('node:fs/promises');
const path = require('node:path');

const staticRoot = path.resolve(__dirname, '../../src/main/resources/static');
const pendingPages = [
    'notifications.html', 'favorites.html', 'forgot-password.html', 'reset-password.html',
    'reset-password.html?token=valid', 'animals.html', 'animals.html?view=search', 'admin.html'
];
test.beforeEach(async ({}, testInfo) => {
    test.skip(testInfo.project.name !== 'desktop-ru', 'The suite covers both languages and widths itself.');
});

const adapters = `
const notifications = [{id:'one',type:'NEW_CARGO_OFFER',message:'Длинноеописание'.repeat(60),createdAt:new Date().toISOString(),read:false,href:'/details.html?type=cargo&id=one'}, {id:'two',type:'CARGO_OFFER_ACCEPTED',message:'Второе событие',createdAt:new Date().toISOString(),read:false,href:'/details.html?type=cargo&id=two'}];
export const featureServices = {
    notifications: { list: async()=>({items:notifications,totalElements:2}), markRead: async id=>{sessionStorage.setItem('checkedNotifications',JSON.stringify([id]));} },
    favorites: {
        list: async()=>({items:window.removedFavorite?[]:[{id:'one',title:'Бишкек → Ош',price:1800,statusLabel:'Снято',href:'/details.html?type=trip&id=one'}],totalElements:window.removedFavorite?0:1}),
        remove: async()=>{window.removedFavorite=true;window.savedFavorite=null;},
        getSaved: async()=>window.savedFavorite || null,
        add: async publication=>{window.addedFavorite=publication;return window.savedFavorite={id:'saved-one'};}
    },
    passwordReset: {
        requestReset: async body=>{window.resetRequest=body;},
        resetPassword: async body=>{window.changedPassword=body;}
    },
    animals: {
        search: async()=>({items:[{route:'Бишкек → Кант',animalType:'HORSE',animalCount:2,budget:1000,href:'/details.html?type=cargo&id=animal'}]}),
        create: async(data,files)=>{sessionStorage.setItem('createdAnimal',JSON.stringify({data,count:files.length}));return {href:'/details.html?type=cargo&id=animal'};}
    },
    admin: {
        list: async()=>({items:[{id:'one',name:'Алина',email:'longemail'.repeat(30)+'@demo.test'}],totalElements:1}),
        getUser: async()=>({name:'Алина',email:'client@demo.test',phone:'+996700123456',vehicle:{type:'PORTER',brand:'Hyundai',model:'Porter'}})
    }
};
export const isFeatureAvailable = name => Boolean(featureServices[name]);
export const hasAdminAccess = account => account?.roles?.includes('ADMIN');
`;

async function prepare(page, { language = 'ru', admin = false, connected = false } = {}) {
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await page.addInitScript(value => localStorage.setItem('sapargo.language', value), language);
    await page.route('**/api/account', route => route.fulfill({ json: {
        id: 'future-client', name: 'Алина', email: 'client@demo.test', phone: '+996700123456',
        language, roles: admin ? ['ADMIN'] : ['CLIENT'], vehicle: null
    } }));
    await page.route('**/api/account/language', route => route.fulfill({ json: {} }));
    await page.route('**/admin.html', async route => route.fulfill({
        contentType: 'text/html', body: await fs.readFile(path.join(staticRoot, 'admin.html'), 'utf8')
    }));
    if (connected) await page.route('**/js/features.js', route => route.fulfill({ contentType: 'text/javascript', body: adapters }));
    return errors;
}

async function verifyPage(page, errors) {
    await expect(page.locator('body')).toHaveClass(/is-ready/);
    await expect(page.locator('#feature-content > *').first()).toBeVisible();
    expect(errors).toEqual([]);
    const layout = await page.evaluate(() => ({
        overflow: document.documentElement.scrollWidth > innerWidth + 1,
        missing: [...document.querySelectorAll('[data-i18n]')]
            .filter(element => element.getBoundingClientRect().width && element.textContent === element.dataset.i18n)
            .map(element => element.dataset.i18n)
    }));
    expect(layout.overflow).toBe(false);
    expect(layout.missing).toEqual([]);
}

for (const width of [360, 1440]) {
    for (const language of ['ru', 'ky']) {
        test(`Новые разделы без API: ${language}, ${width}px`, async ({ page }, testInfo) => {
            await page.setViewportSize({ width, height: 900 });
            const errors = await prepare(page, { language });
            const apiCalls = [];
            page.on('request', request => {
                if (new URL(request.url()).pathname.startsWith('/api/')) apiCalls.push(new URL(request.url()).pathname);
            });
            for (const url of pendingPages) {
                await page.goto('/' + url);
                await verifyPage(page, errors);
                if (url === 'forgot-password.html' || url === 'reset-password.html?token=valid' || url.startsWith('animals')) {
                    await expect(page.locator('button[type="submit"]')).toBeDisabled();
                }
                const screenshot = testInfo.outputPath(`${language}-${width}-${url.replace(/[^a-z0-9.-]/gi, '-')}.png`);
                await page.screenshot({ path: screenshot, fullPage: true });
                await testInfo.attach(url, { path: screenshot, contentType: 'image/png' });
            }
            expect(apiCalls.every(url => ['/api/account', '/api/account/language'].includes(url))).toBe(true);
        });
    }
}

test('Восстановление: валидация email и пауза после отправки', async ({ page }) => {
    const errors = await prepare(page, { connected: true });
    await page.goto('/forgot-password.html');
    await verifyPage(page, errors);
    await page.locator('[name="email"]').fill('not-email');
    await page.locator('button[type="submit"]').click();
    await expect(page.locator('[name="email"]')).toHaveAttribute('aria-invalid', 'true');
    await page.locator('[name="email"]').fill('client@demo.test');
    await page.locator('button[type="submit"]').click();
    await expect.poll(() => page.evaluate(() => window.resetRequest?.email)).toBe('client@demo.test');
    await expect(page.locator('button[type="submit"]')).toBeDisabled();
    await expect(page.getByText('Если аккаунт с таким email существует', { exact: false })).toBeVisible();
    expect(errors).toEqual([]);
});

test('Новый пароль: совпадение и удаление использованного токена из URL', async ({ page }) => {
    const errors = await prepare(page, { connected: true });
    await page.goto('/reset-password.html?token=valid');
    await verifyPage(page, errors);
    await page.locator('[name="password"]').fill('newPassword8');
    await page.locator('[name="passwordConfirmation"]').fill('different');
    await page.locator('button[type="submit"]').click();
    await expect(page.locator('[name="passwordConfirmation"]')).toHaveAttribute('aria-invalid', 'true');
    await page.locator('[name="passwordConfirmation"]').fill('newPassword8');
    await page.locator('button[type="submit"]').click();
    await expect(page.getByRole('heading', { name: 'Пароль изменён' })).toBeVisible();
    expect(new URL(page.url()).search).toBe('');
    expect(await page.evaluate(() => window.changedPassword.token)).toBe('valid');
    expect(errors).toEqual([]);
});

test('Избранное: удаление после успешного ответа и пустое состояние', async ({ page }) => {
    const errors = await prepare(page, { connected: true });
    await page.goto('/favorites.html');
    await expect(page.getByRole('heading', { name: 'Бишкек → Ош' })).toBeVisible();
    await page.getByRole('button', { name: 'Убрать из избранного' }).click();
    await expect(page.getByText('Пока ничего не сохранено')).toBeVisible();
    expect(errors).toEqual([]);
});

test('Уведомление: длинный текст помещается при 360px, открытие отмечает только его', async ({ page }) => {
    await page.setViewportSize({ width: 360, height: 900 });
    const errors = await prepare(page, { connected: true });
    await page.goto('/notifications.html');
    await expect(page.getByRole('heading', { name: 'Новое предложение по грузу' })).toBeVisible();
    await verifyPage(page, errors);
    await page.route('**/details.html?**', route => route.fulfill({ contentType: 'text/html', body: '<p>Заказ</p>' }));
    const marked = page.waitForURL('**/details.html?type=cargo&id=one');
    await page.getByRole('button', { name: 'Открыть', exact: true }).first().click();
    await marked;
    expect(await page.evaluate(() => JSON.parse(sessionStorage.getItem('checkedNotifications')))).toEqual(['one']);
    expect(errors).toEqual([]);
});

test('Администратор: длинный email и просмотр данных пользователя при 360px', async ({ page }) => {
    await page.setViewportSize({ width: 360, height: 900 });
    const errors = await prepare(page, { admin: true, connected: true });
    await page.goto('/admin.html');
    await expect(page.getByRole('button', { name: 'Открыть', exact: true })).toBeVisible();
    await verifyPage(page, errors);
    await page.getByRole('button', { name: 'Открыть', exact: true }).click();
    await expect(page.getByText('Hyundai Porter')).toBeVisible();
    await verifyPage(page, errors);
});

test('Фотографии: неверный файл не удаляет выбранный, смена языка сохраняет превью', async ({ page }) => {
    const errors = await prepare(page);
    await page.goto('/animals.html');
    await verifyPage(page, errors);
    const input = page.locator('input[type="file"]');
    const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Y9ZntkAAAAASUVORK5CYII=', 'base64');
    await input.setInputFiles({ name: 'horse.png', mimeType: 'image/png', buffer: png });
    await expect(page.locator('.photo-picker__image')).toHaveCount(1);
    await input.setInputFiles({ name: 'document.txt', mimeType: 'text/plain', buffer: Buffer.from('not an image') });
    await expect(page.locator('.photo-picker__error')).toBeVisible();
    await expect(page.locator('.photo-picker__image')).toHaveCount(1);
    await page.evaluate(async () => { const { setLanguage } = await import('/js/i18n.js'); await setLanguage('ky'); });
    await expect(page.locator('.photo-picker__image')).toHaveCount(1);
    await page.locator('.photo-picker__remove').click();
    await expect(page.locator('.photo-picker__image')).toHaveCount(0);
    expect(errors).toEqual([]);
});

test('Животные: поля, выбранный маршрут и создание через подключённый адаптер', async ({ page }) => {
    const errors = await prepare(page, { connected: true });
    await page.route('**/api/maps/places?**', route => {
        const label = new URL(route.request().url()).searchParams.get('q');
        return route.fulfill({ json: { items: [{ label, lat: 42.87, lon: 74.60 }] } });
    });
    await page.goto('/animals.html');
    await verifyPage(page, errors);
    await page.locator('button[type="submit"]').click();
    await expect(page.locator('[name="animalType"]')).toHaveAttribute('aria-invalid', 'true');
    await page.locator('[name="animalType"]').selectOption('HORSE');
    await page.locator('[name="animalCount"]').fill('2');
    for (const [name, label] of [['from', 'Бишкек'], ['to', 'Кант']]) {
        const field = page.locator(`[name="${name}"]`).locator('..');
        await field.locator('input').fill(label);
        await field.locator('.sg-place-search > button').click();
        await field.getByRole('button', { name: label, exact: true }).click();
    }
    await page.locator('[name="date"]').fill('2099-01-01');
    await page.locator('[name="time"]').fill('12:30');
    await page.locator('[name="vehicleType"]').selectOption('TRUCK');
    await page.locator('[name="budget"]').fill('1500');
    await page.route('**/details.html?**', route => route.fulfill({ contentType: 'text/html', body: '<p>Животные</p>' }));
    await page.locator('button[type="submit"]').click();
    await page.waitForURL('**/details.html?type=cargo&id=animal');
    const record = await page.evaluate(() => JSON.parse(sessionStorage.getItem('createdAnimal')));
    expect(record.data).toMatchObject({ animalType: 'HORSE', animalCount: 2, budget: 1500, vehicleType: 'TRUCK', departureAt: '2099-01-01T12:30:00+06:00' });
    expect(record.data).not.toHaveProperty('weight');
    expect(errors).toEqual([]);
});

test('Кнопка избранного: состояние приходит с сервера, добавление и удаление меняют его', async ({ page }) => {
    const errors = await prepare(page, { connected: true });
    await page.goto('/favorites.html');
    await expect(page.getByRole('heading', { name: 'Бишкек → Ош', exact: true })).toBeVisible();
    await page.evaluate(async () => {
        const { createFavoriteButton } = await import('/js/favorite-button.js');
        const button = createFavoriteButton({ account: { id: 'future-client' }, publication: { type: 'trip', id: 'trip-one' } });
        document.getElementById('feature-content').replaceChildren(button);
    });
    const button = page.locator('.favorite-button');
    await expect(button).toHaveAttribute('aria-pressed', 'false');
    await expect(button).toBeEnabled();
    await button.click();
    await expect(button).toHaveAttribute('aria-pressed', 'true');
    expect(await page.evaluate(() => window.addedFavorite)).toEqual({ type: 'trip', id: 'trip-one' });
    await button.click();
    await expect(button).toHaveAttribute('aria-pressed', 'false');
    expect(errors).toEqual([]);
});
