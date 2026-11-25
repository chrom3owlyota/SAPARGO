import { JSDOM } from 'jsdom';
import { createServer } from 'vite';

const dom = new JSDOM('<!doctype html><html><body><div id="root"></div></body></html>', {
    url: 'http://localhost/messages.html',
    pretendToBeVisual: true,
});
for (const key of [
    'window',
    'document',
    'localStorage',
    'HTMLElement',
    'Node',
    'HTMLTextAreaElement',
    'HTMLInputElement',
    'Event',
    'MouseEvent',
    'KeyboardEvent',
])
    globalThis[key] = dom.window[key];
Object.defineProperty(globalThis, 'navigator', { configurable: true, value: dom.window.navigator });
dom.window.scrollTo = () => {};
globalThis.matchMedia = () => ({ matches: false, addEventListener() {}, removeEventListener() {} });
globalThis.IS_REACT_ACT_ENVIRONMENT = true;
globalThis.requestAnimationFrame = dom.window.requestAnimationFrame.bind(dom.window);
const server = await createServer({
    server: { middlewareMode: true, hmr: false, ws: false },
    appType: 'custom',
});
try {
    const checks = await server.ssrLoadModule('/scripts/chat-ui-checks.tsx');
    await checks.run();
    const design = await server.ssrLoadModule('/scripts/chat-design-checks.tsx');
    await design.run();
    console.log('Chat UI checks passed.');
} finally {
    await server.close();
    dom.window.close();
}
