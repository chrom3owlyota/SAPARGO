const { test: base, expect } = require('@playwright/test');
const { randomUUID } = require('node:crypto');
const fs = require('node:fs/promises');
const path = require('node:path');
const { change } = require('./responses');

const demo = process.env.E2E_DEMO === '1';
const delay = Number(process.env.E2E_HOLD_MS || 2500);
if (!Number.isFinite(delay) || delay < 0 || delay > 30000) throw new Error('E2E_HOLD_MS: число от 0 до 30000');
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

function keyed(root, key) {
    return root.locator(`[data-i18n="${key}"]`);
}

async function status(root, kind, value) {
    const badge = keyed(root, `status.${kind}.${value}`).first();
    await expect(badge).toBeVisible();
    const page = typeof root.page === 'function' ? root.page() : root;
    const language = await page.locator('html').getAttribute('lang');
    const dictionary = require(`../../src/main/resources/static/i18n/${language === 'ky' ? 'kg' : 'ru'}.json`);
    const text = dictionary.status?.[kind]?.[value];
    expect(typeof text, `Перевод ${kind}.${value} (${language})`).toBe('string');
    await expect(badge).toHaveText(text);
}

async function json(actor, url) {
    const response = await actor.context.request.get(url);
    expect(response.status(), `${url}: ${await response.text()}`).toBe(200);
    return response.json();
}

async function fill(page, selector, value) {
    const input = page.locator(selector);
    await input.scrollIntoViewIfNeeded();
    const type = await input.getAttribute('type');
    if (demo && !['date', 'time', 'number'].includes(type)) {
        await input.fill('');
        await input.pressSequentially(String(value), { delay: 35 });
    } else {
        await input.fill(String(value));
    }
}

async function hold(page, locator) {
    if (locator) await locator.scrollIntoViewIfNeeded();
    if (demo) await page.waitForTimeout(delay);
}

async function open(actor, url) {
    await actor.page.bringToFront();
    await actor.page.goto(url);
    await expect(actor.page.locator('body')).toHaveClass(/is-ready/);
}

async function details(actor, publication) {
    await open(actor, `/details.html?type=${publication.kind}&id=${publication.id}`);
    await expect(actor.page.locator('.details-layout')).toBeVisible();
}

async function choosePlace(page, selector, query, localityKey) {
    await fill(page, selector, query);
    const field = page.locator('.sg-field').filter({ has: page.locator(selector) });
    const controls = field.locator('.sg-place-search');
    const [response] = await Promise.all([
        page.waitForResponse(r => {
            const url = new URL(r.url());
            return url.pathname === '/api/maps/places' && url.searchParams.get('q') === query;
        }),
        controls.locator('button').first().click()
    ]);
    expect(response.status(), `Поиск адреса «${query}»: ${await response.text()}`).toBe(200);
    const data = await response.json();
    const point = data.items.find(item => item.localityKey === localityKey);
    expect(point, `Нет точки «${query}» в ${localityKey}; проверьте доступ к Nominatim`).toBeTruthy();
    await controls.getByRole('button', { name: point.label, exact: true }).first().click();
    await expect(page.locator(selector)).toHaveValue(point.label);
    return point;
}

async function routeVisible(page, selector) {
    const disclosure = page.locator(selector).locator('xpath=ancestor::details[1]');
    if (await disclosure.count() && await disclosure.getAttribute('open') === null) await disclosure.locator(':scope > summary').click();
    await expect(page.locator(`${selector} .map-info`)).toContainText(/Расстояние:|Аралык:/, { timeout: 30000 });
    await expect(page.locator(`${selector} .leaflet-overlay-pane path`)).not.toHaveCount(0);
}

async function confirm(page, key) {
    await keyed(page, key).click();
    const dialog = page.locator('.uk-modal.uk-open');
    await expect(dialog).toBeVisible();
    await hold(page, dialog);
    await dialog.getByRole('button', { name: /^(Да|Ооба)$/ }).click();
}

async function selectLanguage(page, language) {
    let button = page.locator(`[data-language="${language}"]:visible`).first();
    if (!(await button.count())) {
        await page.locator('.sg-header__menu').click();
        button = page.locator(`[data-language="${language}"]:visible`).first();
    }
    await button.click();
    await expect(page.locator('html')).toHaveAttribute('lang', language);
    if (await page.locator('dialog#sg-offcanvas[open]').count()) await page.keyboard.press('Escape');
}

async function noOverflow(page) {
    const dimensions = await page.evaluate(() => ({
        page: document.documentElement.scrollWidth,
        viewport: document.documentElement.clientWidth
    }));
    expect(dimensions.page, 'Страница не должна прокручиваться по горизонтали').toBeLessThanOrEqual(dimensions.viewport + 1);
}

class Scenario {
    constructor(browser, testInfo) {
        this.browser = browser;
        this.info = testInfo;
        this.language = testInfo.project.metadata.language;
        this.actors = [];
        this.errors = [];
        this.date = new Date(Date.now() + 3 * 86400000).toISOString().slice(0, 10);
    }

    async actor(role, vehicleType = null, { phone = true, credentials = null } = {}) {
        const use = this.info.project.use;
        const context = await this.browser.newContext({
            baseURL: use.baseURL,
            viewport: use.viewport,
            locale: use.locale,
            timezoneId: use.timezoneId,
            isMobile: use.isMobile,
            hasTouch: use.hasTouch,
            serviceWorkers: 'block',
            recordVideo: { dir: this.info.outputPath('videos'), size: use.viewport }
        });
        context.setDefaultTimeout(15000);
        context.setDefaultNavigationTimeout(30000);
        await context.tracing.start({ screenshots: true, snapshots: true, sources: true });
        const page = await context.newPage();
        page.on('pageerror', error => this.errors.push(`${role}: ${error.stack || error.message}`));
        const suffix = randomUUID().slice(0, 8);
        const actor = {
            context, page, role,
            name: `${role} ${suffix}`,
            email: `e2e-${suffix}-${Date.now()}@example.com`,
            password: `Sapar-${randomUUID()}`,
            phone: phone ? '+996700000001' : null,
            ...credentials
        };
        this.actors.push(actor);
        if (credentials) {
            await this.login(actor);
            return actor;
        }
        await this.step(actor, `${role}: регистрация`, async () => {
            await open(actor, '/auth.html?mode=register');
            await expect(page.locator('#register-form')).toBeVisible();
            const realMode = await page.evaluate(async () => !(await import('/js/services.js')).isDemo);
            expect(realMode, 'Страницы должны использовать настоящий сервер').toBe(true);
            if (this.language === 'ky') await selectLanguage(page, 'ky');
            await expect(page.locator('#role-driver')).toHaveCount(0);
            await fill(page, '#register-name', actor.name);
            await fill(page, '#register-email', actor.email);
            await fill(page, '#register-password', actor.password);
            await fill(page, '#register-password-confirmation', actor.password);
            await change(page, '/api/auth/register', () => page.locator('#register-form [type="submit"]').click(), 201, { readBody: false });
            await expect(page).not.toHaveURL(/\/(auth|register)\.html/);
            await expect(page.locator('a[href="/profile.html"]:visible').first()).toBeVisible();
            if (vehicleType) {
                await open(actor, '/profile.html#vehicle');
                await expect(page.locator('#vehicle-form')).toBeVisible();
                await fill(page, '#vehicle-phone', actor.phone || '+996700000001');
                await page.locator('#profile-vehicle-type').selectOption(vehicleType);
                await fill(page, '#profile-vehicle-brand', vehicleType === 'CAR' ? 'Toyota' : 'Hyundai');
                await fill(page, '#profile-vehicle-model', vehicleType === 'CAR' ? 'Camry' : 'Porter');
                await fill(page, '#profile-vehicle-licensePlate', `E2E-${suffix}`);
                await fill(page, '#profile-vehicle-color', 'Белый');
                await fill(page, '#profile-vehicle-passengerCapacity', vehicleType === 'CAR' ? 4 : 2);
                if (vehicleType !== 'CAR') {
                    await fill(page, '#profile-vehicle-loadCapacityKg', 1000);
                    await page.locator('#profile-vehicle-bodyType').selectOption('CLOSED');
                }
                await change(page, '/api/account/vehicle', () => page.locator('#vehicle-form [type="submit"]').click(), 201);
                await expect(page.locator('#driver-ready')).toBeVisible();
                await page.locator('#driver-continue').click();
                await expect(page.locator('body')).toHaveClass(/is-ready/);
            } else if (actor.phone) {
                await open(actor, '/profile.html#personal-details');
                await fill(page, '#profile-phone-input', actor.phone);
                await change(page, '/api/account/phone', () => page.locator('#phone-form [type="submit"]').click());
            }
            actor.account = await json(actor, '/api/account');
            expect(actor.account.id).toMatch(uuid);
            await expect(page.locator('html')).toHaveAttribute('lang', this.language);
        });
        return actor;
    }

    async login(actor, next = '/') {
        await open(actor, `/auth.html?mode=login&next=${encodeURIComponent(next)}`);
        await fill(actor.page, '#login-email', actor.email);
        await fill(actor.page, '#login-password', actor.password);
        await change(actor.page, '/api/auth/login', () => actor.page.locator('#login-form [type="submit"]').click(), 204);
        await expect(actor.page).not.toHaveURL(/\/(auth|login)\.html/);
        await expect(actor.page.locator('a[href="/profile.html"]:visible').first()).toBeVisible();
        actor.account = await json(actor, '/api/account');
        await expect(actor.page.locator('html')).toHaveAttribute('lang', actor.account.language);
    }

    async logout(actor) {
        await open(actor, '/profile.html');
        await change(actor.page, '/api/auth/logout', () => actor.page.locator('#profile-logout').click(), 204);
        await expect(actor.page.locator('a[href*="login.html"]:visible').first()).toBeVisible();
    }

    async step(actor, title, action) {
        return base.step(title, async () => {
            await actor.page.bringToFront();
            const result = await action();
            await hold(actor.page);
            return result;
        });
    }

    async create(actor, kind, { parcel = false, seats = 3 } = {}) {
        return this.step(actor, `${actor.role}: публикация ${kind === 'cargo' ? 'груза' : 'поездки'}`, async () => {
            const page = actor.page;
            await open(actor, `/create.html?type=${kind}`);
            await expect(page.locator(`#${kind}-form`)).toBeVisible();
            const fromQuery = kind === 'cargo' ? 'Асанбай, Бишкек' : 'Бишкек';
            const toQuery = kind === 'cargo' ? '7 микрорайон, Бишкек' : parcel ? 'Чолпон-Ата' : 'Нарын';
            const toKey = kind === 'cargo' ? 'kg:bishkek' : parcel ? 'kg:cholpon-ata' : 'kg:naryn';
            const from = await choosePlace(page, `#${kind}-from`, fromQuery, 'kg:bishkek');
            const to = await choosePlace(page, `#${kind}-to`, toQuery, toKey);
            await routeVisible(page, `#${kind}-map`);
            await fill(page, `#${kind}-date`, this.date);
            await fill(page, `#${kind}-time`, '18:00');
            if (kind === 'trip') {
                await fill(page, '#trip-seats', seats);
                if (seats > 0) await fill(page, '#trip-price', '700');
                await page.locator('#trip-parcels').setChecked(parcel);
            } else {
                await page.locator('label[for="cargo-type-porter"]').click();
                await fill(page, '#cargo-type', 'Мебель');
                await fill(page, '#cargo-weight', '150');
                await fill(page, '#cargo-dimensions', 'Диван 200 × 90 × 80 см, два стула');
                await fill(page, '#cargo-budget', '2000');
            }
            await fill(page, `#${kind}-comment`, `Проверка E2E ${actor.name}`);
            await noOverflow(page);
            if (await page.locator('#preview').isVisible()) await hold(page, page.locator('#preview'));
            const endpoint = kind === 'trip' ? '/api/trips' : '/api/cargo-requests';
            await change(page, endpoint, () => page.locator(`#${kind}-form [type="submit"]`).click(), 201, { readBody: false });
            await expect(page).toHaveURL(new RegExp(`/details\\.html\\?type=${kind}&id=[0-9a-f-]{36}`));
            const id = new URL(page.url()).searchParams.get('id');
            expect(id).toMatch(uuid);
            const data = await json(actor, `${endpoint}/${id}`);
            expect(data.from).toEqual(from);
            expect(data.to).toEqual(to);
            await expect(page.locator('.details-layout')).toBeVisible();
            await hold(page, page.locator('.details-head'));
            return { ...data, kind, date: this.date, fromQuery, toQuery };
        });
    }

    async find(actor, publication, mode) {
        await this.step(actor, `${actor.role}: поиск публикации`, async () => {
            const page = actor.page;
            await open(actor, '/?view=search');
            await page.locator(`[data-mode="${mode}"]`).click();
            await choosePlace(page, '#search-from', publication.fromQuery, publication.from.localityKey);
            await choosePlace(page, '#search-to', publication.toQuery, publication.to.localityKey);
            await fill(page, '#search-date', publication.date);
            if (mode === 'cargo') await page.locator('#search-vehicle').selectOption('PORTER');
            const endpoint = mode === 'cargo' ? '/api/cargo-requests' : mode === 'parcelOrders' ? '/api/parcel-orders' : '/api/trips';
            const [response] = await Promise.all([
                page.waitForResponse(r => {
                    const url = new URL(r.url());
                    return url.pathname === endpoint && url.searchParams.get('date') === publication.date;
                }),
                page.locator('#search-submit').click()
            ]);
            expect(response.status()).toBe(200);
            await expect(page.locator('#results')).not.toHaveAttribute('aria-busy', 'true');
            const link = page.locator(`#results a[href="/details.html?type=${publication.kind}&id=${publication.id}"]`);
            for (let n = 0; n < 100 && !(await link.count()); n++) {
                const more = page.locator('#load-more');
                if (!(await more.isVisible())) break;
                const [next] = await Promise.all([
                    page.waitForResponse(r => new URL(r.url()).pathname === endpoint),
                    more.click()
                ]);
                expect(next.status()).toBe(200);
                const data = await next.json();
                await expect(page.locator('#results .feed-card')).toHaveCount(Math.min(data.totalElements, (data.page + 1) * data.size));
            }
            await expect(link).toBeVisible();
            await noOverflow(page);
            await hold(page, link);
            await link.click();
            await expect(page.locator('.details-layout')).toBeVisible();
            await noOverflow(page);
        });
    }

    async my(actor, publication, tab, kind, expectedStatus, price, scope = 'active') {
        await open(actor, scope === 'history' ? '/#my-history' : '/#my');
        await expect(actor.page.locator(`[data-my-scope="${scope}"]`)).toHaveAttribute('aria-selected', 'true');
        await actor.page.locator(`[data-my-tab="${tab}"]`).click();
        const row = actor.page.locator('#my-list .order-card').filter({
            has: actor.page.locator(`a[href="/details.html?type=${publication.kind}&id=${publication.id}"]`)
        });
        await expect(row).toHaveCount(1);
        await status(row, kind, expectedStatus);
        if (price !== null) {
            const money = row.locator('[data-money]');
            await expect(money).toContainText(new RegExp(String(price).split('').join('\\s*')));
            expect(Number(await money.getAttribute('data-money'))).toBe(price);
        }
        await noOverflow(actor.page);
        await hold(actor.page, row);
    }

    async save(name, publication, checks) {
        const result = {
            name,
            verifiedAt: new Date().toISOString(),
            baseURL: this.info.project.use.baseURL,
            project: this.info.project.name,
            publication,
            actors: this.actors.map(({ role, email, password, name, phone }) => ({ role, email, password, name, phone })),
            checks
        };
        await fs.mkdir(process.env.E2E_RUN_DIR, { recursive: true });
        const filename = path.join(process.env.E2E_RUN_DIR, `${this.info.project.name}-${name}.json`);
        await fs.writeFile(filename, JSON.stringify(result, null, 2), { mode: 0o600 });
    }

    async close() {
        const failed = this.errors.length > 0 || this.info.status !== this.info.expectedStatus;
        if (this.errors.length) {
            await this.info.attach('Ошибки JavaScript', {
                body: this.errors.join('\n\n'), contentType: 'text/plain'
            });
        }
        for (const [index, actor] of this.actors.entries()) {
            const label = `actor-${index + 1}`;
            try {
                if (failed) {
                    const screenshot = this.info.outputPath(`${label}.png`);
                    await actor.page.screenshot({ path: screenshot, fullPage: true, timeout: 5000 });
                    await this.info.attach(`${actor.role}: экран`, { path: screenshot, contentType: 'image/png' });
                }
            } finally {
                const trace = this.info.outputPath(`${label}-trace.zip`);
                await actor.context.tracing.stop(failed ? { path: trace } : {});
                if (failed) await this.info.attach(`${actor.role}: trace`, { path: trace, contentType: 'application/zip' });
                const video = actor.page.video();
                await actor.context.close();
                if (demo || failed) await this.info.attach(`${actor.role}: видео`, { path: await video.path(), contentType: 'video/webm' });
                else await video.delete();
            }
        }
    }
}

const test = base.extend({
    scenario: async ({ browser }, use, testInfo) => {
        const scenario = new Scenario(browser, testInfo);
        try {
            await use(scenario);
            expect(scenario.errors, 'Ошибки JavaScript в браузере').toEqual([]);
        } finally {
            await scenario.close();
        }
    }
});

module.exports = { test, expect, keyed, status, json, change, fill, hold, open, details, choosePlace, routeVisible, confirm, noOverflow, selectLanguage };
