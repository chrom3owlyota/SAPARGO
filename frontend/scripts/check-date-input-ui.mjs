import assert from 'node:assert/strict';
import { JSDOM, VirtualConsole } from 'jsdom';
import { createServer } from 'vite';

const errors = [];
const virtualConsole = new VirtualConsole();
virtualConsole.on('jsdomError', (error) => errors.push(error));
const dom = new JSDOM('<!doctype html><html><body><div id="root"></div></body></html>', {
    url: 'http://localhost/',
    pretendToBeVisual: true,
    virtualConsole,
});
for (const key of [
    'window',
    'document',
    'localStorage',
    'HTMLElement',
    'HTMLInputElement',
    'Event',
    'MouseEvent',
    'AbortController',
    'AbortSignal',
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
dom.window.HTMLDialogElement.prototype.showModal = function () {
    this.open = true;
};
dom.window.HTMLDialogElement.prototype.close = function () {
    this.open = false;
};
dom.window.HTMLElement.prototype.hidePopover = function () {
    const event = new dom.window.Event('toggle');
    Object.defineProperty(event, 'newState', { value: 'closed' });
    this.dispatchEvent(event);
};
const server = await createServer({ server: { middlewareMode: true, ws: false }, appType: 'custom' });
try {
    const checks = await server.ssrLoadModule('/scripts/date-input-ui-checks.tsx');
    await checks.run();
    assert.deepEqual(errors, [], 'Date inputs must not produce uncaught browser errors');
    console.log(
        'Date UI checks passed: public/admin inputs, RU/KY switching, typing, paste, validation, calendars, time and period filters.',
    );
} finally {
    await server.close();
    dom.window.close();
}
