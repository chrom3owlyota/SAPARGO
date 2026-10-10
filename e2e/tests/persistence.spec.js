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
            await status(actor.page.locator('.details-head'), saved.publication.kind, 'COMPLETED');
            const actual = await json(actor, `/api/${saved.publication.kind === 'trip' ? 'trips' : 'cargo-requests'}/${saved.publication.id}`);
            expect(actual.from).toEqual(saved.publication.from);
            expect(actual.to).toEqual(saved.publication.to);
        }
    });
}
