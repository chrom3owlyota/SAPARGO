const test = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = readFileSync(path.resolve(__dirname, '../../src/main/resources/static/js/role-mode.js'), 'utf8')
    .replaceAll('export function ', 'function ');

function setup({ storageAvailable = true, storageWritable = true } = {}) {
    const stored = new Map();
    const events = [];
    const context = {
        localStorage: {
            getItem(key) {
                if (!storageAvailable) throw new Error('Storage blocked');
                return stored.get(key) ?? null;
            },
            setItem(key, value) {
                if (!storageAvailable || !storageWritable) throw new Error('Storage write blocked');
                stored.set(key, value);
            }
        },
        document: { documentElement: { dataset: {} }, dispatchEvent: event => events.push(event) },
        CustomEvent: class { constructor(type, options) { this.type = type; this.detail = options.detail; } }
    };
    vm.createContext(context);
    vm.runInContext(source, context);
    return { ...context, events, stored };
}

test('A guest and an account without a vehicle only use client mode', () => {
    const env = setup();
    assert.equal(env.getRole(null), 'client');
    assert.equal(env.getRole({ id: 'client' }), 'client');
    assert.equal(env.setRole('driver', { id: 'client' }), false);
    assert.equal(env.events.length, 0);
});

test('Adding a vehicle keeps client mode until the user chooses driver mode', () => {
    const env = setup();
    const account = { id: 'driver', vehicle: { id: 'car' } };
    assert.equal(env.getRole(account), 'client');
    assert.equal(env.setRole('driver', account), true);
    assert.equal(env.getRole(account), 'driver');
    assert.equal(env.document.documentElement.dataset.role, 'driver');
    assert.equal(env.events.at(-1).type, 'sapargo:role');
    assert.equal(env.events.at(-1).detail.role, 'driver');
});

test('The selected mode belongs to the current account', () => {
    const env = setup();
    const first = { id: 'first', vehicle: {} };
    const second = { id: 'second', vehicle: {} };
    env.setRole('driver', first);
    assert.equal(env.getRole(first), 'driver');
    assert.equal(env.getRole(second), 'client');
    assert.equal(env.stored.get('sapargo.role.first'), 'driver');
});

test('Losing the vehicle makes a remembered driver mode unavailable', () => {
    const env = setup();
    env.setRole('driver', { id: 'driver', vehicle: {} });
    assert.equal(env.getRole({ id: 'driver', vehicle: null }), 'client');
});

test('A mode switch still works when browser storage is blocked', () => {
    const env = setup({ storageAvailable: false });
    const account = { id: 'driver', vehicle: {} };
    assert.equal(env.setRole('driver', account), true);
    assert.equal(env.getRole(account), 'driver');
    env.setRole('client', account);
    assert.equal(env.getRole(account), 'client');
});

test('Invalid role names do not change the current mode', () => {
    const env = setup();
    const account = { id: 'driver', vehicle: {} };
    assert.equal(env.setRole('admin', account), false);
    assert.equal(env.getRole(account), 'client');
    assert.equal(env.events.length, 0);
});

test('A failed storage write overrides an older saved role until writes recover', () => {
    const env = setup({ storageWritable: false });
    const account = { id: 'driver', vehicle: {} };
    env.stored.set('sapargo.role.driver', 'driver');
    assert.equal(env.getRole(account), 'driver');
    env.setRole('client', account);
    assert.equal(env.stored.get('sapargo.role.driver'), 'driver');
    assert.equal(env.getRole(account), 'client');
    assert.equal(env.document.documentElement.dataset.role, 'client');
    env.localStorage.setItem = (key, value) => env.stored.set(key, value);
    env.setRole('driver', account);
    assert.equal(env.getRole(account), 'driver');
});
