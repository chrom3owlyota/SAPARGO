const { test, expect, keyed, status, json, change, fill, hold, details, confirm } = require('../support/scenario');

async function seats(actor, trip, available) {
    const saved = await json(actor, `/api/trips/${trip.id}`);
    expect(saved.availableSeats).toBe(available);
    expect(saved.offeredSeats).toBe(3);
    await expect(keyed(actor.page, 'details.seatsOf')).toHaveAttribute('data-i18n-params', JSON.stringify({ available, offered: 3 }));
}

async function contacts(actor) {
    await keyed(actor.page, 'details.contacts.show').click();
    await expect(actor.page.locator('.details-contacts a[href^="tel:"]')).toBeVisible();
    await hold(actor.page, actor.page.locator('.details-contacts'));
}

async function completedTrip(scenario, driver, customer, trip, requestKind, listPath, requestId, price, priceField) {
    await scenario.step(driver, 'Водитель завершает поездку', async () => {
        await details(driver, trip);
        await change(driver.page, `/api/trips/${trip.id}/complete`, () => confirm(driver.page, 'details.manage.complete'));
        await status(driver.page.locator('.details-head'), 'trip', 'COMPLETED');
        await status(driver.page, requestKind, 'COMPLETED');
    });
    await scenario.step(customer, 'Клиент: результат после обновления и повторного входа', async () => {
        await details(customer, trip);
        await status(customer.page, requestKind, 'COMPLETED');
        await contacts(customer);
        const requests = await json(customer, listPath);
        const saved = requests.items.find(item => item.id === requestId);
        expect(saved.status).toBe('COMPLETED');
        expect(Number(saved[priceField])).toBe(price);
        await scenario.my(customer, trip, 'requests', requestKind, 'COMPLETED', price, 'history');
        await scenario.logout(customer);
        await scenario.login(customer, '/#my');
        await scenario.my(customer, trip, 'requests', requestKind, 'COMPLETED', price, 'history');
    });
    await scenario.step(driver, 'Водитель: завершённая публикация в «Моих»', async () => {
        await scenario.my(driver, trip, 'publications', 'trip', 'COMPLETED', 700, 'history');
    });
}

test('Пассажир: поиск → заявка → подтверждение → завершение @demo @passenger', async ({ scenario }) => {
    const driver = await scenario.actor('Водитель', 'CAR');
    const passenger = await scenario.actor('Пассажир', null, { phone: false });
    const trip = await scenario.create(driver, 'trip');
    await scenario.find(passenger, trip, 'passenger');
    let request;
    await scenario.step(passenger, 'Пассажир оставляет заявку и добавляет телефон', async () => {
        request = await change(passenger.page, `/api/trips/${trip.id}/passenger-requests`, async () => {
            await keyed(passenger.page, 'details.passenger.send').click();
            await expect(passenger.page.locator('#phone-modal')).toBeVisible();
            await fill(passenger.page, '#phone-form [name="phone"]', '+996700000002');
            await change(passenger.page, '/api/account/phone', () => passenger.page.locator('#phone-form [type="submit"]').click());
        }, 201);
        await status(passenger.page, 'passenger', 'PENDING');
        await expect(keyed(passenger.page, 'details.contacts.show')).toHaveCount(0);
        await seats(passenger, trip, 3);
        await hold(passenger.page, keyed(passenger.page, 'status.passenger.PENDING'));
    });
    await scenario.step(driver, 'Водитель подтверждает: свободных мест становится два', async () => {
        await details(driver, trip);
        await seats(driver, trip, 3);
        await change(driver.page, `/api/passenger-requests/${request.id}/confirm`, () => keyed(driver.page, 'details.manage.confirm').click());
        await status(driver.page, 'passenger', 'CONFIRMED');
        await seats(driver, trip, 2);
        await contacts(driver);
    });
    await scenario.step(passenger, 'Пассажир видит подтверждение и контакты водителя', async () => {
        await details(passenger, trip);
        await status(passenger.page, 'passenger', 'CONFIRMED');
        await seats(passenger, trip, 2);
        await contacts(passenger);
    });
    await completedTrip(scenario, driver, passenger, trip, 'passenger', '/api/my/passenger-requests', request.id, 700, 'agreedPrice');
    await scenario.save('passenger', trip, [
        { actor: 0, path: `/api/trips/${trip.id}`, fields: { status: 'COMPLETED', availableSeats: 2 } },
        { actor: 1, path: '/api/my/passenger-requests', id: request.id, fields: { status: 'COMPLETED' }, money: { agreedPrice: 700 } }
    ]);
});

test('Посылка: описание → цена → согласие → завершение @demo @parcel', async ({ scenario }) => {
    const driver = await scenario.actor('Водитель', 'CAR');
    const sender = await scenario.actor('Отправитель');
    const trip = await scenario.create(driver, 'trip', { parcel: true });
    await scenario.find(sender, trip, 'parcel');
    let parcel;
    await scenario.step(sender, 'Отправитель описывает посылку', async () => {
        await fill(sender.page, '#parcel-description', 'Коробка с книгами, 3 кг, 40 × 30 × 20 см');
        parcel = await change(sender.page, `/api/trips/${trip.id}/parcel-requests`, () => keyed(sender.page, 'details.parcel.send').click(), 201);
        await status(sender.page, 'parcel', 'WAITING_PRICE');
        await seats(sender, trip, 3);
        await hold(sender.page, keyed(sender.page, 'status.parcel.WAITING_PRICE'));
    });
    await scenario.step(driver, 'Водитель предлагает цену 300 сом', async () => {
        await details(driver, trip);
        await fill(driver.page, `#quote-${parcel.id}`, 300);
        await change(driver.page, `/api/parcel-requests/${parcel.id}/quote`, () => keyed(driver.page, 'details.parcel.quote').click());
        await status(driver.page, 'parcel', 'PRICE_OFFERED');
        await hold(driver.page, keyed(driver.page, 'status.parcel.PRICE_OFFERED'));
    });
    await scenario.step(sender, 'Отправитель принимает цену', async () => {
        await details(sender, trip);
        await status(sender.page, 'parcel', 'PRICE_OFFERED');
        const agreed = await change(sender.page, `/api/parcel-requests/${parcel.id}/accept`, () => keyed(sender.page, 'details.parcel.accept').click());
        expect(Number(agreed.price)).toBe(300);
        await status(sender.page, 'parcel', 'CONFIRMED');
        await seats(sender, trip, 3);
        await contacts(sender);
    });
    await completedTrip(scenario, driver, sender, trip, 'parcel', '/api/my/parcel-requests', parcel.id, 300, 'price');
    await scenario.save('parcel', trip, [
        { actor: 0, path: `/api/trips/${trip.id}`, fields: { status: 'COMPLETED', availableSeats: 3 } },
        { actor: 1, path: '/api/my/parcel-requests', id: parcel.id, fields: { status: 'COMPLETED' }, money: { price: 300 } }
    ]);
});

test('Груз: заявка → предложение → выбор водителя → завершение @demo @cargo', async ({ scenario }) => {
    const client = await scenario.actor('Заказчик');
    const driver = await scenario.actor('Перевозчик', 'PORTER');
    const cargo = await scenario.create(client, 'cargo');
    await scenario.find(driver, cargo, 'cargo');
    let offer;
    await scenario.step(driver, 'Перевозчик предлагает доставку за 2300 сом', async () => {
        await fill(driver.page, '#offer-price', '2300');
        await fill(driver.page, '#offer-comment', 'Закрытый кузов, помогу с погрузкой');
        offer = await change(driver.page, `/api/cargo-requests/${cargo.id}/offers`, () => keyed(driver.page, 'details.offers.send').click(), 201);
        await status(driver.page, 'offer', 'PENDING');
        await hold(driver.page, keyed(driver.page, 'status.offer.PENDING'));
    });
    await scenario.step(client, 'Заказчик выбирает перевозчика и предложенную цену', async () => {
        await details(client, cargo);
        await change(client.page, `/api/cargo-offers/${offer.id}/accept`, () => confirm(client.page, 'details.offers.accept'));
        await status(client.page.locator('.details-head'), 'cargo', 'DRIVER_SELECTED');
        await status(client.page, 'offer', 'ACCEPTED');
        await contacts(client);
    });
    await scenario.step(driver, 'Выбранный перевозчик завершает доставку', async () => {
        await details(driver, cargo);
        await status(driver.page, 'offer', 'ACCEPTED');
        await driver.page.locator('[data-role-choice="client"]:visible').first().click();
        await expect(driver.page.locator('html')).toHaveAttribute('data-role', 'client');
        await contacts(driver);
        await change(driver.page, `/api/cargo-requests/${cargo.id}/complete`, () => confirm(driver.page, 'details.cargo.complete'));
        await status(driver.page.locator('.details-head'), 'cargo', 'COMPLETED');
        await driver.page.locator('[data-role-choice="driver"]:visible').first().click();
    });
    await scenario.step(client, 'Заказчик: сохранены водитель, цена и результат', async () => {
        await details(client, cargo);
        await status(client.page.locator('.details-head'), 'cargo', 'COMPLETED');
        const offers = await json(client, `/api/cargo-requests/${cargo.id}/offers`);
        const saved = offers.items.find(item => item.id === offer.id);
        expect(saved.status).toBe('ACCEPTED');
        expect(saved.driver.id).toBe(driver.account.id);
        expect(saved.vehicle.id).toBe(driver.account.vehicle.id);
        expect(Number(saved.price)).toBe(2300);
        await expect(client.page.locator('.details-offer [data-money]')).toContainText(/2\s*300/);
        await scenario.my(client, cargo, 'publications', 'cargo', 'COMPLETED', 2300, 'history');
        await scenario.logout(client);
        await scenario.login(client);
        await details(client, cargo);
        await status(client.page.locator('.details-head'), 'cargo', 'COMPLETED');
    });
    await scenario.step(driver, 'Перевозчик: согласованные 2300 сом в «Моих»', async () => {
        await scenario.my(driver, cargo, 'requests', 'cargo', 'COMPLETED', 2300, 'history');
    });
    await scenario.save('cargo', cargo, [
        { actor: 0, path: `/api/cargo-requests/${cargo.id}`, fields: { status: 'COMPLETED' }, money: { budget: 2000 } },
        { actor: 1, path: '/api/my/cargo-offers', id: offer.id, fields: { status: 'ACCEPTED' }, money: { price: 2300 }, driverId: driver.account.id, vehicleId: driver.account.vehicle.id }
    ]);
});
