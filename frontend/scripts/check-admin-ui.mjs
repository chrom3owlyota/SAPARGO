import assert from 'node:assert/strict';
import { createServer } from 'vite';
import { readFile } from 'node:fs/promises';

const server = await createServer({ server: { middlewareMode: true }, appType: 'custom' });
try {
    const checks = await server.ssrLoadModule('/scripts/admin-ui-checks.tsx');
    const result = checks.run();
    const ru = JSON.parse(await readFile(new URL('../src/i18n/ru.json', import.meta.url)));
    const ky = JSON.parse(await readFile(new URL('../src/i18n/kg.json', import.meta.url)));
    const source = await readFile(
        new URL(
            '../../src/main/java/kg/attractor/sapargo/models/enums/NotificationType.java',
            import.meta.url,
        ),
        'utf8',
    );
    for (const type of source.match(/\b[A-Z][A-Z_]+\b/g) || []) {
        assert.equal(typeof ru.notifications.types[type], 'string', `Russian notification: ${type}`);
        assert.equal(typeof ky.notifications.types[type], 'string', `Kyrgyz notification: ${type}`);
    }
    console.log(`Admin UI checks passed: ${result}. All server notification types have RU/KY titles.`);
} finally {
    await server.close();
}
