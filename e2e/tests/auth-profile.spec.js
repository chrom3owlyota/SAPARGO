const { test, expect, change, fill, open, json, noOverflow, selectLanguage } = require('../support/scenario');

test('Регистрация: ошибки, показ пароля и смена языка сохраняют поля', async ({ page }, testInfo) => {
    await page.goto('/register.html?next=%2Fprofile.html');
    await expect(page.locator('body')).toHaveClass(/is-ready/);
    await selectLanguage(page, testInfo.project.metadata.language);
    await fill(page, '#register-name', 'Асан');
    await fill(page, '#register-email', 'asan@example.com');
    await fill(page, '#register-password', 'short');
    await fill(page, '#register-password-confirmation', 'another');
    const submissions = [];
    page.on('request', request => {
        if (new URL(request.url()).pathname === '/api/auth/register') submissions.push(request);
    });
    await page.locator('#register-form [type="submit"]').click();
    await expect(page.locator('#register-password')).toHaveAttribute('aria-invalid', 'true');
    await expect(page.locator('#register-password-confirmation')).toHaveAttribute('aria-invalid', 'true');
    expect(submissions).toHaveLength(0);
    await page.locator('[data-password-toggle="register-password"]').click();
    await expect(page.locator('#register-password')).toHaveAttribute('type', 'text');
    await expect(page.locator('[data-password-toggle="register-password"]')).toHaveAttribute('aria-pressed', 'true');
    await selectLanguage(page, testInfo.project.metadata.language === 'ru' ? 'ky' : 'ru');
    await expect(page.locator('#register-name')).toHaveValue('Асан');
    await expect(page.locator('#register-email')).toHaveValue('asan@example.com');
    await expect(page.locator('#register-password')).toHaveValue('short');
    await expect(page.locator('#register-password-confirmation')).toHaveValue('another');
    await expect(page.locator('[data-auth-link="login"]')).toHaveAttribute('href', '/login.html?next=%2Fprofile.html');
    await noOverflow(page);
});

test('Неудачный вход сохраняет пароль, успешный возвращает к нужной странице', async ({ scenario }) => {
    const actor = await scenario.actor('Вход', null, { phone: false });
    await scenario.logout(actor);
    const page = actor.page;
    await open(actor, '/login.html?next=%2Fprofile.html%23settings');
    await fill(page, '#login-email', actor.email);
    await fill(page, '#login-password', 'incorrect-password');
    await change(page, '/api/auth/login', () => page.locator('#login-form [type="submit"]').click(), 401);
    await expect(page.locator('#login-form [role="alert"]')).toBeVisible();
    await expect(page.locator('#login-password')).toHaveValue('incorrect-password');
    await fill(page, '#login-password', actor.password);
    await change(page, '/api/auth/login', () => page.locator('#login-form [type="submit"]').click(), 204);
    await expect(page).toHaveURL(/\/profile\.html#settings$/);
    await expect(page.locator('#settings')).toHaveAttribute('open', '');
    await expect(page.locator('button[data-role-choice]')).toHaveCount(0);
    await noOverflow(page);
});

test('Клиент добавляет грузовой автомобиль, выбирает режим и возвращается к объявлению', async ({ scenario }) => {
    const actor = await scenario.actor('Новый водитель', null, { phone: false });
    const page = actor.page;
    await open(actor, '/profile.html?next=%2Fcreate.html%3Ftype%3Dfree-transport#vehicle');
    await expect(page.locator('#vehicle-form')).toBeVisible();
    await expect(page.locator('#vehicle-phone')).toBeVisible();
    await expect(page.locator('button[data-role-choice]')).toHaveCount(0);
    await page.locator('#profile-vehicle-type').selectOption('PORTER');
    await fill(page, '#profile-vehicle-brand', 'Hyundai');
    await fill(page, '#profile-vehicle-model', 'Porter');
    await fill(page, '#profile-vehicle-licensePlate', 'E2E-UI75');
    await fill(page, '#profile-vehicle-color', 'Белый');
    await fill(page, '#profile-vehicle-passengerCapacity', '2');
    await fill(page, '#profile-vehicle-loadCapacityKg', '0.0001');
    await page.locator('#profile-vehicle-bodyType').selectOption('CLOSED');
    await page.locator('#vehicle-form [type="submit"]').click();
    await expect(page.locator('#vehicle-phone')).toHaveAttribute('aria-invalid', 'true');
    await expect(page.locator('#profile-vehicle-loadCapacityKg')).toHaveAttribute('aria-invalid', 'true');
    await expect(page.locator('#profile-vehicle-brand')).toHaveValue('Hyundai');
    await fill(page, '#vehicle-phone', '+996700000001');
    await fill(page, '#profile-vehicle-loadCapacityKg', '0.001');
    await change(page, '/api/account/vehicle', () => page.locator('#vehicle-form [type="submit"]').click(), 201);
    await expect(page.locator('#driver-ready')).toBeVisible();
    await expect(page.locator('#vehicle-form')).toBeHidden();
    const account = await json(actor, '/api/account');
    expect(account.vehicle.type).toBe('PORTER');
    expect(account.vehicle.loadCapacityKg).toBe(0.001);
    expect(account.phone).toBe('+996700000001');
    expect(account.roles).toContain('CLIENT');
    expect(account.roles).toContain('DRIVER');
    await expect(page.locator('html')).toHaveAttribute('data-role', 'client');
    await page.locator('#driver-continue').click();
    await expect(page).toHaveURL(/\/create\.html\?type=free-transport$/);
    await expect(page.locator('html')).toHaveAttribute('data-role', 'driver');
    await open(actor, `/user.html?id=${account.id}`);
    await expect(page.locator('#public-profile h1')).toHaveText(actor.name);
    const publicProfile = page.locator('#public-profile');
    await expect(publicProfile).not.toContainText('E2E-UI75');
    await expect(publicProfile).not.toContainText(account.phone);
    await expect(publicProfile).not.toContainText(account.email);
    await noOverflow(page);
});

test('Пригодность для животных: неподключённая настройка и подтверждённое сервером сохранение', async ({ page }, testInfo) => {
    const language = testInfo.project.metadata.language;
    const account = {
        id: 'animal-driver', name: 'Водитель', email: 'driver@example.com', phone: '+996700000001',
        language, roles: ['CLIENT', 'DRIVER'],
        vehicle: { id: 'animal-vehicle', type: 'PORTER', brand: 'Hyundai', model: 'Porter', licensePlate: 'E2E-ANIMAL', color: 'Белый', passengerCapacity: 2, loadCapacityKg: 1000, bodyType: 'CLOSED' }
    };
    await page.route('**/api/account', route => route.fulfill({ json: account }));
    await page.route('**/api/users/animal-driver', route => route.fulfill({ json: { rating: null, reviewsCount: 0 } }));
    const writes = [];
    page.on('request', request => {
        if (new URL(request.url()).pathname.startsWith('/api/') && request.method() !== 'GET') writes.push(request.url());
    });
    await page.goto('/profile.html#vehicle');
    const checkbox = page.locator('#vehicle-animal-suitable');
    const save = page.locator('#vehicle-animal-save');
    await expect(checkbox).toBeVisible();
    await expect(checkbox).toBeDisabled();
    await expect(checkbox).toHaveJSProperty('indeterminate', true);
    await expect(save).toBeDisabled();
    await expect(page.locator('#vehicle-animal-status')).toHaveAttribute('data-i18n', 'profileUi.vehicleAnimalPending');

    await page.route('**/js/features.js', route => route.fulfill({ contentType: 'text/javascript', body: `
        export const featureServices = { animals: {
            getVehicleCapability: async id => { window.loadedVehicle = id; return true; },
            setVehicleCapability: async (id, value) => {
                window.vehicleSettingRequest = { id, value };
                if (window.failVehicleSetting) throw new Error('offline');
                return window.acceptVehicleSetting ? value : true;
            }
        } };
    ` }));
    await page.reload();
    await expect(checkbox).toBeEnabled();
    await expect(checkbox).toBeChecked();
    expect(await page.evaluate(() => window.loadedVehicle)).toBe('animal-vehicle');
    await checkbox.uncheck();
    await save.click();
    await expect(checkbox).toBeChecked();
    await expect(save).toBeDisabled();
    expect(await page.evaluate(() => window.vehicleSettingRequest)).toEqual({ id: 'animal-vehicle', value: false });

    await page.evaluate(() => { window.failVehicleSetting = true; });
    await checkbox.uncheck();
    await save.click();
    await expect(checkbox).toBeChecked();
    await expect(page.locator('#vehicle-animal-status')).toHaveAttribute('data-i18n', 'profileUi.vehicleAnimalSaveError');

    await page.evaluate(() => { window.failVehicleSetting = false; window.acceptVehicleSetting = true; });
    await checkbox.uncheck();
    await save.click();
    await expect(checkbox).not.toBeChecked();
    await expect(page.locator('#vehicle-animal-status')).toHaveAttribute('data-i18n', 'profileUi.vehicleAnimalSaved');
    expect(writes, 'Флаг животных не отправляется в существующий API автомобиля').toEqual([]);
    await noOverflow(page);
});
