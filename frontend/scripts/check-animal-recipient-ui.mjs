import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { JSDOM } from 'jsdom';
import { createServer } from 'vite';

const dom = new JSDOM('<!doctype html><html><body><div id="root"></div></body></html>', {
    url: 'http://localhost/profile.html',
    pretendToBeVisual: true,
});
for (const key of [
    'window',
    'document',
    'localStorage',
    'HTMLElement',
    'HTMLInputElement',
    'HTMLSelectElement',
    'HTMLTextAreaElement',
    'Event',
    'MouseEvent',
])
    globalThis[key] = dom.window[key];
Object.defineProperty(globalThis, 'navigator', { configurable: true, value: dom.window.navigator });
globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const server = await createServer({ server: { middlewareMode: true, ws: false }, appType: 'custom' });
try {
    // Exercise the exact server catalog, without maintaining a second rules table.
    const source = await readFile(
        new URL('../../src/main/java/kg/attractor/sapargo/models/enums/PhoneCountry.java', import.meta.url),
        'utf8',
    );
    const countries = [...source.matchAll(/^    ([A-Z]{2})\((.+)\)[,;]/gm)].map((match) => {
        const strings = [...match[2].matchAll(/"(?:\\.|[^"\\])*"/g)].map((item) => JSON.parse(item[0]));
        const lengths = /List\.of\(([^)]+)\)/.exec(match[2])[1].split(',').map(Number);
        return {
            id: match[1],
            nameRu: strings[0],
            nameKy: strings[1],
            callingCode: strings[2],
            nationalPattern: strings[3],
            nationalLengths: lengths,
            example: strings[4],
        };
    });
    assert.equal(countries.length, 10);
    const checks = await server.ssrLoadModule('/scripts/animal-recipient-ui-checks.tsx');
    await checks.run(countries);
    console.log(
        'Animal recipient UI checks passed: sender/other, validation, editing, failed save, locking, contacts, legacy data, RU/KY.',
    );
} finally {
    await server.close();
    dom.window.close();
}
