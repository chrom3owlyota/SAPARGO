const { test, expect, keyed, status, json, change, fill, open, details, choosePlace, routeVisible, confirm, noOverflow, selectLanguage } = require('../support/scenario');

async function fillOrder(scenario, actor) {
    const page = actor.page;
    const from = await choosePlace(page, '#parcel-from', 'Бишкек', 'kg:bishkek');
    const to = await choosePlace(page, '#parcel-to', 'Каракол', 'kg:karakol');
    await routeVisible(page, '#parcel-map');
    await page.locator('#parcel-category').selectOption('CLOTHES');
    await fill(page, '#parcel-description', `Коробка с одеждой ${actor.name}`);
    await fill(page, '#parcel-weight', '3');
    await fill(page, '#parcel-dimensions', '40 × 30 × 20 см');
    await fill(page, '#parcel-date', scenario.date);
    await fill(page, '#parcel-budget', '300');
    return { from, to, category: 'CLOTHES', description: `Коробка с одеждой ${actor.name}`, weightKg: '3.000', dimensions: '40 × 30 × 20 см', date: scenario.date, budget: '300.00' };
}

async function publish(actor, expected) {
    const page = actor.page;
    await change(page, '/api/parcel-orders', () => page.locator('#parcel-form [type="submit"]').click(), 201, { readBody: false });
    await expect(page).toHaveURL(/\/details\.html\?type=parcel&id=[0-9a-f-]{36}/);
    await expect(page.locator('.details-layout')).toBeVisible();
    const id = new URL(page.url()).searchParams.get('id');
    const saved = await json(actor, `/api/parcel-orders/${id}`);
    expect(saved).toMatchObject({ ...expected, active: true, status: 'OPEN', sender: { id: actor.account.id, name: actor.account.name } });
    expect(Object.keys(saved.sender).sort()).toEqual(['id', 'name']);
    await status(page.locator('.details-head'), 'parcelOrder', 'OPEN');
    await noOverflow(page);
    return { ...saved, kind: 'parcel', fromQuery: 'Бишкек', toQuery: 'Каракол' };
}

test('Самостоятельная посылка: PARCEL-1–PARCEL-6 @parcel-order', async ({ scenario }) => {
    const sender = await scenario.actor('Отправитель посылки');
    const driver = await scenario.actor('Водитель посылки', 'CAR');
    const page = sender.page;
    await open(sender, '/');
    await page.locator('[data-nav="create"]:visible').first().click();
    await page.locator('#create-chooser [data-i18n="create.choose.parcel"]').click();
    await expect(page.locator('#parcel-form')).toBeVisible();
    const body = await fillOrder(scenario, sender);
    await fill(page, '#parcel-weight', '0');
    await page.locator('#parcel-category').selectOption('');
    await page.locator('#parcel-form [type="submit"]').click();
    await expect(page.locator('#parcel-weight')).toHaveAttribute('aria-invalid', 'true');
    await expect(page.locator('#parcel-category')).toHaveAttribute('aria-invalid', 'true');
    await expect(page.locator('#parcel-description')).toHaveValue(body.description);
    expect((await json(sender, '/api/my/parcel-orders')).totalElements).toBe(0);
    await fill(page, '#parcel-weight', '3');
    await page.locator('#parcel-category').selectOption('CLOTHES');
    if (await page.locator('html').getAttribute('lang') !== 'ky') {
        await change(page, '/api/account/language', () => selectLanguage(page, 'ky'));
    }
    await expect(page.locator('#parcel-category option[value="CLOTHES"]')).toHaveText('Кийим');
    await expect(page.locator('#parcel-description')).toHaveValue(body.description);
    await expect(page.locator('#parcel-from')).toHaveValue(body.from.label);
    await noOverflow(page);
    const parcel = await publish(sender, body);
    await scenario.my(sender, parcel, 'publications', 'parcelOrder', 'OPEN', 300);
    await scenario.find(driver, parcel, 'parcelOrders');
    await expect(driver.page.locator('#details-root')).not.toContainText(sender.phone);
    await expect(keyed(driver.page, 'details.parcelOrder.cancel')).toHaveCount(0);
    expect((await json(driver, '/api/my/parcel-orders')).totalElements).toBe(0);
    const driverCsrf = await json(driver, '/api/csrf');
    const forbidden = await driver.context.request.post(`/api/parcel-orders/${parcel.id}/cancel`, { headers: { [driverCsrf.headerName]: driverCsrf.token } });
    expect(forbidden.status()).toBe(403);
    expect((await forbidden.json()).code).toBe('forbidden');
    expect((await json(driver, `/api/parcel-orders/${parcel.id}`)).status).toBe('OPEN');
    await details(sender, parcel);
    const cancelled = await change(page, `/api/parcel-orders/${parcel.id}/cancel`, () => confirm(page, 'details.parcelOrder.cancel'));
    await status(page.locator('.details-head'), 'parcelOrder', 'CANCELLED');
    await expect(keyed(page, 'details.parcelOrder.cancel')).toHaveCount(0);
    const csrf = await json(sender, '/api/csrf');
    const repeated = await sender.context.request.post(`/api/parcel-orders/${parcel.id}/cancel`, { headers: { [csrf.headerName]: csrf.token } });
    expect(repeated.status()).toBe(200);
    expect(await repeated.json()).toEqual(cancelled);
    const results = await json(driver, `/api/parcel-orders?fromLocalityKey=${encodeURIComponent(parcel.from.localityKey)}&toLocalityKey=${encodeURIComponent(parcel.to.localityKey)}&date=${parcel.date}&size=50`);
    expect(results.items.some(item => item.id === parcel.id)).toBe(false);
    await scenario.my(sender, parcel, 'publications', 'parcelOrder', 'CANCELLED', 300, 'history');
    await scenario.save('parcel-order-cancelled', { ...parcel, ...cancelled }, [
        { actor: 0, path: `/api/parcel-orders/${parcel.id}`, fields: { ...body, status: 'CANCELLED', active: false } },
        { actor: 0, path: '/api/my/parcel-orders', id: parcel.id, fields: { status: 'CANCELLED' } }
    ]);
});

test('Посылка: вход с возвратом, телефон и сохранённая открытая заявка @parcel-order', async ({ scenario }) => {
    const sender = await scenario.actor('Отправитель без телефона', null, { phone: false });
    const page = sender.page;
    await scenario.logout(sender);
    await page.locator('[data-nav="create"]:visible').first().click();
    await page.locator('#create-chooser [data-i18n="create.choose.parcel"]').click();
    await expect(page.locator('#create-guard')).toBeVisible();
    await page.locator('#create-guard a').click();
    await expect(page.locator('#login-form')).toBeVisible();
    expect(new URL(page.url()).searchParams.get('next')).toBe('/create.html?type=parcel');
    await fill(page, '#login-email', sender.email);
    await fill(page, '#login-password', sender.password);
    await change(page, '/api/auth/login', () => page.locator('#login-form [type="submit"]').click(), 204);
    await expect(page.locator('#parcel-form')).toBeVisible();
    const body = await fillOrder(scenario, sender);
    const csrf = await json(sender, '/api/csrf');
    const rejected = await sender.context.request.post('/api/parcel-orders', { headers: { [csrf.headerName]: csrf.token }, data: body });
    expect(rejected.status()).toBe(409);
    expect((await rejected.json()).code).toBe('phone_required');
    await page.locator('#parcel-form [type="submit"]').click();
    await expect(page.locator('#parcel-phone')).toHaveAttribute('aria-invalid', 'true');
    expect((await json(sender, '/api/my/parcel-orders')).totalElements).toBe(0);
    await fill(page, '#parcel-phone', '+996700000003');
    const parcel = await publish(sender, body);
    expect((await json(sender, '/api/account')).phone).toBe('+996700000003');
    await scenario.logout(sender);
    await details(sender, parcel);
    await expect(page.locator('#details-root')).not.toContainText('+996700000003');
    await expect(keyed(page, 'details.parcelOrder.cancel')).toHaveCount(0);
    await scenario.login(sender);
    await scenario.my(sender, parcel, 'publications', 'parcelOrder', 'OPEN', 300);
    await scenario.save('parcel-order-open', parcel, [
        { actor: 0, path: `/api/parcel-orders/${parcel.id}`, fields: { ...body, status: 'OPEN', active: true } },
        { actor: 0, path: '/api/my/parcel-orders', id: parcel.id, fields: { status: 'OPEN' } }
    ]);
});
