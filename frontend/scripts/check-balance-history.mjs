import { JSDOM } from 'jsdom';
import { createServer } from 'vite';
const dom = new JSDOM('<!doctype html><html><body><div id="root"></div></body></html>', {
    url: 'http://localhost/balance.html',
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
    'HTMLDialogElement',
    'Event',
    'MouseEvent',
    'FormData',
])
    globalThis[key] = dom.window[key];
Object.defineProperty(globalThis, 'navigator', { configurable: true, value: dom.window.navigator });
globalThis.IS_REACT_ACT_ENVIRONMENT = true;
globalThis.requestAnimationFrame = dom.window.requestAnimationFrame.bind(dom.window);
globalThis.cancelAnimationFrame = dom.window.cancelAnimationFrame.bind(dom.window);
globalThis.matchMedia = () => ({ matches: false, addEventListener() {}, removeEventListener() {} });
globalThis.ResizeObserver = class {
    observe() {}
    unobserve() {}
    disconnect() {}
};
// JSDOM does not implement native dialog display. Keep event handlers and form submission real.
HTMLDialogElement.prototype.showModal = function () {
    this.setAttribute('open', '');
};
HTMLDialogElement.prototype.close = function () {
    this.removeAttribute('open');
};
const server = await createServer({ server: { middlewareMode: true, ws: false }, appType: 'custom' });
try {
    const checks = await server.ssrLoadModule('/scripts/balance-history-checks.tsx');
    await checks.run();
    console.log('Balance history checks passed.');
} finally {
    await server.close();
    dom.window.close();
}
