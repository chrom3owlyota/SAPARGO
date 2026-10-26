const fs = require('node:fs');
const path = require('node:path');
const { test, expect, json, details, status } = require('../support/scenario');

const directory = process.env.E2E_SAVED_RUN;
if (!directory) throw new Error('Задайте E2E_SAVED_RUN: каталог .runs успешного прогона.');
const files = fs.readdirSync(directory).filter(name => name.endsWith('.json'));
if (!files.length) throw new Error('В E2E_SAVED_RUN нет завершённых сценариев.');

for (const file of files) {
    const saved = JSON.parse(fs.readFileSync(path.join(directory, file), 'utf8'));
    test(`${saved.project}: ${saved.name} — данные сохранены после перезапуска`, async ({ scenario }) => {
        expect(scenario.info.project.use.baseURL).toBe(saved.baseURL);
        const actors = [];
        for (const credentials of saved.actors) {
            actors.push(await scenario.actor(credentials.role, null, { credentials }));
        }
        for (const check of saved.checks) {
            let actual = await json(actors[check.actor], check.path);
            if (check.id) actual = actual.items.find(item => item.id === check.id);
            expect(actual).toBeTruthy();
            expect(actual).toMatchObject(check.fields);
            for (const [key, value] of Object.entries(check.money || {})) expect(Number(actual[key])).toBe(value);
            if (check.driverId) expect(actual.driver.id).toBe(check.driverId);
            if (check.vehicleId) expect(actual.vehicle.id).toBe(check.vehicleId);
        }
        for (const actor of actors) {
            await details(actor, saved.publication);
            const parcel = saved.publication.kind === 'parcel';
            await status(actor.page.locator('.details-head'), parcel ? 'parcelOrder' : saved.publication.kind, parcel ? saved.publication.status : 'COMPLETED');
            const endpoint = { trip: 'trips', cargo: 'cargo-requests', parcel: 'parcel-orders' }[saved.publication.kind];
            const actual = await json(actor, `/api/${endpoint}/${saved.publication.id}`);
            expect(actual.from).toEqual(saved.publication.from);
            expect(actual.to).toEqual(saved.publication.to);
            if (parcel) {
                expect(actual).toMatchObject({
                    date: saved.publication.date, category: saved.publication.category,
                    description: saved.publication.description, dimensions: saved.publication.dimensions,
                    active: saved.publication.active
                });
                expect(actual.weightKg).toBe(saved.publication.weightKg);
                expect(actual.budget).toBe(saved.publication.budget);
                if (actor.account.id === actual.sender.id) {
                    const scope = actual.active || actual.status === 'DRIVER_SELECTED' ? 'active' : 'history';
                    await scenario.my(actor, saved.publication, 'publications', 'parcelOrder', actual.status, Number(actual.budget), scope);
                } else {
                    const mine = await json(actor, '/api/my/parcel-orders');
                    expect(mine.items.some(item => item.id === actual.id)).toBe(false);
                }
                const results = await json(actor, `/api/parcel-orders?fromLocalityKey=${encodeURIComponent(actual.from.localityKey)}&toLocalityKey=${encodeURIComponent(actual.to.localityKey)}&date=${actual.date}&size=50`);
                if (!actual.active) expect(results.items.some(item => item.id === actual.id)).toBe(false);
                else await scenario.find(actor, saved.publication, 'parcelOrders');
            }
        }
    });
}
