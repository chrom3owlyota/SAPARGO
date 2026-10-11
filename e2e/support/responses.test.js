const { test } = require('node:test');
const assert = require('node:assert/strict');
const { change } = require('./responses');

function exchange(status, body, { navigation = false, delayClick = false } = {}) {
    let reads = 0;
    let navigated = false;
    let completed;
    let observed;
    const completion = new Promise(resolve => { completed = resolve; });
    const response = {
        url: () => 'http://localhost:8080/api/auth/register',
        request: () => ({ method: () => 'POST' }),
        status: () => status,
        text: async () => {
            reads++;
            if (navigated) throw new Error('Response body is not available after navigation');
            completed();
            return JSON.stringify(body);
        },
        json: async () => {
            reads++;
            if (navigated) throw new Error('Response body is not available after navigation');
            completed();
            return body;
        }
    };
    return {
        page: {
            waitForResponse: predicate => {
                assert.equal(predicate(response), true);
                return new Promise(resolve => { observed = resolve; });
            }
        },
        action: async () => {
            observed(response);
            if (navigation) navigated = true;
            if (delayClick) await completion;
        },
        reads: () => reads
    };
}

test('registration can navigate without a subsequent browser response body read', async () => {
    const run = exchange(201, { id: 'created' }, { navigation: true });
    assert.equal(await change(run.page, '/api/auth/register', run.action, 201, { readBody: false }), null);
    assert.equal(run.reads(), 0);
});

test('a no-content response is never read', async () => {
    const run = exchange(204, null, { navigation: true });
    assert.equal(await change(run.page, '/api/auth/register', run.action, 204), null);
    assert.equal(run.reads(), 0);
});

test('JSON is captured without waiting for the click action to finish', { timeout: 1000 }, async () => {
    const run = exchange(200, { status: 'CONFIRMED' }, { delayClick: true });
    assert.deepEqual(await change(run.page, '/api/auth/register', run.action), { status: 'CONFIRMED' });
    assert.equal(run.reads(), 1);
});

test('validation errors retain the actual status and response details', async () => {
    const run = exchange(400, { fieldErrors: { departureAt: 'invalid' } });
    await assert.rejects(change(run.page, '/api/auth/register', run.action, 201, { readBody: false }), /departureAt/);
    assert.equal(run.reads(), 1);
});

test('navigation cannot turn an unexpected HTTP status into success', async () => {
    const run = exchange(500, {}, { navigation: true });
    await assert.rejects(change(run.page, '/api/auth/register', run.action, 201, { readBody: false }), /500/);
});
