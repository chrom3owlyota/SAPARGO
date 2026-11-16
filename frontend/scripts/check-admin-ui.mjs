import assert from 'node:assert/strict';
import { createServer } from 'vite';
import { readFile } from 'node:fs/promises';

const server = await createServer({ server: { middlewareMode: true }, appType: 'custom' });
try {
    const { toCents, fromCents, amountCents } = await server.ssrLoadModule('/src/admin/balanceMoney.ts');
    assert.equal(fromCents(amountCents('10000000000.01') + toCents('0.01')), '10000000000.02');
    assert.equal(fromCents(amountCents('99999999999999999.99') - toCents('0.01')), '99999999999999999.98');
    assert.equal(fromCents(amountCents('-10000000000.01') + toCents('0,01')), '-10000000000.00');
    assert.equal(fromCents(amountCents('-0.01') + toCents('0.01')), '0.00');
    assert.equal(toCents('1.001'), null);
    assert.equal(toCents('10000000000'), null);
    assert.throws(() => amountCents('invalid'));
    const { keepsRequest } = await server.ssrLoadModule('/src/admin/balanceRequest.ts');
    const { ApiError } = await server.ssrLoadModule('/src/api.ts');
    assert.equal(keepsRequest(new ApiError(0, 'network_error')), true);
    assert.equal(keepsRequest(new ApiError(502, 'invalid_response')), true);
    assert.equal(keepsRequest(new ApiError(500, 'internal_error')), true);
    assert.equal(keepsRequest(new ApiError(409, 'request_id_reused')), true);
    assert.equal(keepsRequest(new TypeError('failed')), true);
    assert.equal(keepsRequest(new ApiError(400, 'validation_failed', { amount: 'invalid' })), false);
    assert.equal(keepsRequest(new ApiError(404, 'not_found')), false);
    const checks = await server.ssrLoadModule('/scripts/admin-ui-checks.tsx');
    const result = checks.run();
    const ru = JSON.parse(await readFile(new URL('../src/i18n/ru.json', import.meta.url)));
    const ky = JSON.parse(await readFile(new URL('../src/i18n/kg.json', import.meta.url)));
    for (const dictionary of [ru, ky]) {
        assert.equal(typeof dictionary.admin.tabs.cancellations, 'string');
        assert.equal(typeof dictionary.errors.review_closed, 'string');
        assert.match(dictionary.cancellations.counts, /\{cancelled\}/);
        for (const decision of ['NO_ACTION', 'RESTRICT', 'BLOCK']) {
            assert.equal(typeof dictionary.cancellations.decisions[decision], 'string');
            assert.equal(typeof dictionary.cancellations.decisionHints[decision], 'string');
        }
    }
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
    assert.match(ru.errors.request_id_reused, /Данные отличаются от уже выполненной операции/);
    assert.equal(typeof ky.errors.request_id_reused, 'string');
    assert.equal(typeof ru.adminBalances.retryHint, 'string');
    assert.equal(typeof ky.adminBalances.retryHint, 'string');
    console.log(`Admin UI checks passed: ${result}. All server notification types have RU/KY titles.`);
} finally {
    await server.close();
}
