import assert from 'node:assert/strict';
import { JSDOM, VirtualConsole } from 'jsdom';
import { createServer } from 'vite';

const runtimeErrors = [];
const virtualConsole = new VirtualConsole();
virtualConsole.on('jsdomError', (error) => runtimeErrors.push(error));
const dom = new JSDOM('<!doctype html><html><body><div id="root"></div></body></html>', {
    url: 'http://localhost/',
    pretendToBeVisual: true,
    virtualConsole,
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
    'Event',
    'MouseEvent',
    'FormData',
])
    globalThis[key] = dom.window[key];
Object.defineProperty(globalThis, 'navigator', { configurable: true, value: dom.window.navigator });
globalThis.IS_REACT_ACT_ENVIRONMENT = true;
globalThis.requestAnimationFrame = dom.window.requestAnimationFrame.bind(dom.window);
globalThis.cancelAnimationFrame = dom.window.cancelAnimationFrame.bind(dom.window);
globalThis.ResizeObserver = class {
    observe() {}
    disconnect() {}
};
globalThis.matchMedia = () => ({ matches: true, addEventListener() {}, removeEventListener() {} });
dom.window.HTMLElement.prototype.scrollIntoView = () => {};
dom.window.scrollTo = () => {};
dom.window.HTMLDialogElement.prototype.showModal = function () {
    this.open = true;
};
dom.window.HTMLDialogElement.prototype.close = function () {
    this.open = false;
};
const server = await createServer({ server: { middlewareMode: true, ws: false }, appType: 'custom' });
try {
    const checks = await server.ssrLoadModule('/scripts/search-ui-checks.tsx');
    await checks.run();
    assert.deepEqual(runtimeErrors, [], 'Search must not produce uncaught browser errors');
    console.log('Search UI checks passed.');
} finally {
    await server.close();
    dom.window.close();
}
