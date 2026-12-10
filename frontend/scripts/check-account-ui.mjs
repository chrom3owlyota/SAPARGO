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
    'sessionStorage',
    'HTMLElement',
    'HTMLInputElement',
    'HTMLSelectElement',
    'HTMLTextAreaElement',
    'AbortController',
    'AbortSignal',
    'Event',
    'MouseEvent',
    'FormData',
])
    globalThis[key] = dom.window[key];
Object.defineProperty(globalThis, 'navigator', { configurable: true, value: dom.window.navigator });
globalThis.IS_REACT_ACT_ENVIRONMENT = true;
globalThis.requestAnimationFrame = dom.window.requestAnimationFrame.bind(dom.window);
globalThis.cancelAnimationFrame = dom.window.cancelAnimationFrame.bind(dom.window);
// JSDOM has no layout engine; navigation checks do not simulate element resizing.
dom.window.HTMLElement.prototype.scrollIntoView = () => {};
globalThis.ResizeObserver = class {
    observe() {}
    unobserve() {}
    disconnect() {}
};
globalThis.matchMedia = () => ({ matches: false, addEventListener() {}, removeEventListener() {} });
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
    const rulesSource = await readFile(
        new URL('../../src/main/java/kg/attractor/sapargo/validation/AccountRules.java', import.meta.url),
        'utf8',
    );
    const policy = Object.fromEntries(
        [...rulesSource.matchAll(/public static final int (\w+) = (\d+);/g)].map(([, name, value]) => [
            name,
            Number(value),
        ]),
    );
    const rules = {
        nameMinLength: policy.NAME_MIN_LENGTH,
        nameMaxLength: policy.NAME_MAX_LENGTH,
        passwordMinLength: policy.PASSWORD_MIN_LENGTH,
        passwordMaxLength: policy.PASSWORD_MAX_LENGTH,
        passwordMaxUtf8Bytes: policy.PASSWORD_MAX_UTF8_BYTES,
    };
    assert.equal(Object.keys(policy).length, 5);
    const checks = await server.ssrLoadModule('/scripts/account-ui-checks.tsx');
    await checks.run(rules, countries);
    console.log(
        'Account UI checks passed: home/create navigation, separate password card, shared policy, registration, recovery, failed saves, RU/KY.',
    );
} finally {
    await server.close();
    dom.window.close();
}
