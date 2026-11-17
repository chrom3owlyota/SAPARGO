import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { MemoryRouter, Route, Routes } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LanguageProvider, translate } from '../src/i18n';
import { SessionProvider } from '../src/session';
import { LayoutProvider } from '../src/layout';
import { resetCsrf } from '../src/api';
import { nameError, passwordErrors, type AccountRules } from '../src/accountRules';
import type { PhoneCountry } from '../src/phone';
import type { Account } from '../src/types';
import AuthPage from '../src/pages/AuthPage';
import ProfilePage from '../src/pages/ProfilePage';
import PasswordPage from '../src/pages/PasswordPage';

async function settle(condition: () => boolean, message = 'Expected account UI state') {
    for (let i = 0; i < 60 && !condition(); i++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), message);
}
function input(selector: string) {
    const element = document.querySelector<HTMLInputElement | HTMLSelectElement>(selector);
    assert.ok(element, selector);
    return element;
}
async function change(selector: string, value: string) {
    await act(async () => {
        const element = input(selector);
        const proto =
            element instanceof HTMLSelectElement ? HTMLSelectElement.prototype : HTMLInputElement.prototype;
        Object.getOwnPropertyDescriptor(proto, 'value')!.set!.call(element, value);
        element.dispatchEvent(
            new Event(element instanceof HTMLSelectElement ? 'change' : 'input', { bubbles: true }),
        );
    });
}
async function submit(selector: string) {
    await act(async () => {
        const form = document.querySelector(selector);
        assert.ok(form, selector);
        form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    });
}

export async function run(rules: AccountRules, countries: PhoneCountry[]) {
    for (const password of ['1234567', 'a'.repeat(65), 'я'.repeat(37), '😀'.repeat(19)])
        assert.equal(passwordErrors(password, password, rules).password, 'invalid_length');
    for (const password of ['12345678', 'a'.repeat(64), 'я'.repeat(36), '😀'.repeat(18)])
        assert.deepEqual(passwordErrors(password, password, rules), {});
    for (const password of [
        ' password123',
        'password123 ',
        'pass word123',
        'pass\tword123',
        'pass\nword123',
        'pass\u00a0word123',
        'pass\ufeffword123',
    ])
        assert.equal(passwordErrors(password, password, rules).password, 'password_whitespace');
    assert.equal(passwordErrors('        ', '        ', rules).password, 'required');
    assert.equal(passwordErrors('\u00a0'.repeat(8), '\u00a0'.repeat(8), rules).password, 'required');
    assert.equal(nameError('\u00a0\ufeff', rules), 'required');
    assert.equal(nameError('  ' + 'я'.repeat(100) + '  ', rules), '');
    assert.equal(nameError('a'.repeat(101), rules), 'invalid_length');

    const account: Account = {
        id: 'test-account',
        name: 'Account Name',
        email: 'owner@example.com',
        phone: '+996755123456',
        roles: ['CLIENT'],
        language: 'ru',
        vehicle: null,
    };
    let current: Account | null = null;
    let failRules = false;
    let failChange = true;
    let failReset = true;
    const writes: { path: string; body: Record<string, string> | undefined }[] = [];
    globalThis.fetch = async (value, options) => {
        const path = new URL(String(value), 'http://localhost').pathname;
        if (path === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (path === '/api/auth/rules')
            return failRules
                ? Response.json({ code: 'request_failed' }, { status: 503 })
                : Response.json(rules);
        if (path === '/api/phone-countries') return Response.json(countries);
        if (path === '/api/account')
            return current
                ? Response.json(current)
                : Response.json({ code: 'authentication_required' }, { status: 401 });
        if (!options?.method || options.method === 'GET') {
            if (path === '/api/users/test-account') return Response.json({ rating: null, reviewsCount: 0 });
            if (path.startsWith('/api/photos')) return Response.json([]);
            throw new Error(`Unexpected account UI read: ${path}`);
        }
        if (path === '/api/auth/password-reset/check') return new Response(null, { status: 204 });
        writes.push({ path, body: options.body ? JSON.parse(String(options.body)) : undefined });
        if (path === '/api/account/password') {
            if (failChange)
                return Response.json(
                    { code: 'validation_failed', fieldErrors: { currentPassword: 'incorrect_password' } },
                    { status: 400 },
                );
            current = null;
            return new Response(null, { status: 204 });
        }
        if (path === '/api/auth/password-reset/confirm')
            return failReset
                ? Response.json(
                      { code: 'validation_failed', fieldErrors: { password: 'invalid_length' } },
                      { status: 400 },
                  )
                : new Response(null, { status: 204 });
        if (path === '/api/account/password-reset' || path === '/api/auth/password-reset')
            return new Response(null, { status: 204 });
        if (path === '/api/auth/register')
            return Response.json(
                { code: 'email_taken', fieldErrors: { email: 'email_taken' } },
                { status: 409 },
            );
        if (path === '/api/account/phone')
            return Response.json(
                { code: 'validation_failed', fieldErrors: { phone: 'invalid_phone' } },
                { status: 400 },
            );
        throw new Error(`Unexpected account UI write: ${path}`);
    };
    const root = createRoot(document.querySelector('#root')!);
    const clients: QueryClient[] = [];
    let renderKey = 0;
    async function mount(path: string, signedIn = false, language: 'ru' | 'ky' = 'ru') {
        current = signedIn ? { ...account, language } : null;
        writes.length = 0;
        resetCsrf();
        localStorage.setItem('sapargo.language', language);
        const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } });
        clients.push(client);
        client.setQueryData(['account'], current);
        await act(async () =>
            root.render(
                <QueryClientProvider key={++renderKey} client={client}>
                    <LanguageProvider>
                        <LayoutProvider>
                            <SessionProvider>
                                <MemoryRouter initialEntries={[path]}>
                                    <Routes>
                                        <Route path="/register.html" element={<AuthPage register />} />
                                        <Route path="/login.html" element={<AuthPage />} />
                                        <Route path="/profile.html" element={<ProfilePage />} />
                                        <Route path="/forgot-password.html" element={<PasswordPage />} />
                                        <Route path="/reset-password.html" element={<PasswordPage reset />} />
                                    </Routes>
                                </MemoryRouter>
                            </SessionProvider>
                        </LayoutProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
    }
    try {
        await mount('/register.html');
        await settle(() => !!document.querySelector('#register-password-hint'));
        assert.ok(document.querySelector('#register-name-hint')!.textContent!.includes('100'));
        assert.equal(document.querySelector('#register-password-hint')!.textContent, 'От 8 до 64 символов.');
        await change('#register-name', 'x'.repeat(101));
        await change('#register-email', 'new@example.com');
        await change('#register-password', 'short');
        await change('#register-passwordConfirmation', 'short');
        await settle(() => !input('.phone-input__country').disabled);
        await change('#register-phone', '755123456');
        await submit('#register-form');
        assert.equal(writes.length, 0);
        assert.ok(document.querySelector('#register-name-error')!.textContent!.includes('100'));
        assert.ok(document.querySelector('#register-password-error')!.textContent!.includes('72'));
        await change('#register-name', 'Valid Name');
        await change('#register-password', 'я'.repeat(37));
        await change('#register-passwordConfirmation', 'я'.repeat(37));
        await submit('#register-form');
        assert.equal(writes.length, 0);
        await change('#register-password', 'я'.repeat(36));
        await change('#register-passwordConfirmation', 'я'.repeat(36));
        await submit('#register-form');
        await settle(() => !!document.querySelector('#register-email-error'));
        assert.equal(input('#register-name').value, 'Valid Name');
        assert.equal(input('#register-phone').value, '755123456');
        assert.equal(input('.phone-input__country').value, 'KG');
        assert.equal(writes[0].body?.phone, '+996755123456');
        assert.equal(input('#register-password').value, 'я'.repeat(36));

        failRules = true;
        await mount('/register.html');
        await settle(() => !!document.querySelector('.sg-form-alert'));
        assert.ok(
            document.querySelector<HTMLButtonElement>('#register-form button[type="submit"]')!.disabled,
        );
        failRules = false;
        await act(async () =>
            [...document.querySelectorAll<HTMLButtonElement>('button')]
                .find((b) => b.textContent === 'Загрузить правила снова')!
                .click(),
        );
        await settle(() => !!document.querySelector('#register-password-hint'));

        for (const language of ['ru', 'ky'] as const) {
            await mount('/profile.html#settings', true, language);
            await settle(() => !!document.querySelector('#change-password-hint'));
            await change('#profile-name-input', 'n'.repeat(101));
            await submit('#name-form');
            assert.ok(document.querySelector('#profile-name-input-error')!.textContent!.includes('100'));
            assert.equal(writes.length, 0);
            await change('#profile-phone-input', '75512345');
            await submit('#phone-form');
            assert.equal(writes.length, 0);
            await change('#profile-phone-input', '+998912345678');
            await submit('#phone-form');
            await settle(() => writes.some((w) => w.path === '/api/account/phone'));
            assert.equal(input('#profile-phone-input').value, '912345678');
            assert.equal(input('#phone-form .phone-input__country').value, 'UZ');
            await submit('#account-password-reset-form');
            await settle(() => !!document.querySelector('#account-password-reset-form [role="status"]'));
            assert.equal(writes.at(-1)!.path, '/api/account/password-reset');
            assert.equal(writes.at(-1)!.body, undefined);
            assert.equal(document.querySelector('#account-password-reset-form input'), null);
            assert.ok(
                document.querySelector('#account-password-reset-form')!.textContent!.includes(account.email),
            );
            const before: number = writes.length;
            await change('#change-currentPassword', 'valid-new-123');
            await change('#change-password', 'valid-new-123');
            await change('#change-passwordConfirmation', 'valid-new-123');
            await submit('#password-change-form');
            assert.equal(writes.length, before);
            assert.equal(
                document.querySelector('#change-password-error')!.textContent,
                translate(language, 'fieldErrors.password.password_unchanged'),
            );
            await change('#change-currentPassword', 'wrong-current');
            await change('#change-password', 'valid-new-123');
            await change('#change-passwordConfirmation', 'different');
            await submit('#password-change-form');
            assert.equal(writes.length, before);
            assert.equal(
                document.querySelector('#change-passwordConfirmation-error')!.textContent,
                translate(language, 'fieldErrors.password_mismatch'),
            );
            await change('#change-passwordConfirmation', 'valid-new-123');
            await submit('#password-change-form');
            await settle(() => !!document.querySelector('#change-currentPassword-error'));
            assert.equal(
                document.querySelector('#change-currentPassword-error')!.textContent,
                translate(language, 'fieldErrors.currentPassword.incorrect_password'),
            );
            assert.equal(input('#change-currentPassword').value, 'wrong-current');
            assert.equal(input('#change-password').value, 'valid-new-123');
            assert.equal(input('#change-passwordConfirmation').value, 'valid-new-123');
            assert.ok(!document.querySelector('#change-password-error'));
        }
        failChange = false;
        await submit('#password-change-form');
        await settle(() => !!document.querySelector('#login-form'));
        assert.ok(document.body.textContent!.includes(translate('ky', 'password.saved')));
        assert.equal(input('#login-password').value, '');

        await mount('/forgot-password.html', true);
        await change('#reset-email', 'other@example.com');
        await submit('form');
        await settle(() => writes.some((w) => w.path === '/api/auth/password-reset'));
        assert.equal(writes.at(-1)!.body?.email, 'other@example.com');

        await mount('/reset-password.html#token=valid-test-token');
        await settle(() => !!document.querySelector('#reset-password-hint'));
        await change('#reset-password', 'short');
        await change('#reset-passwordConfirmation', 'short');
        await submit('form');
        assert.equal(writes.length, 0);
        assert.ok(document.querySelector('#reset-password-error')!.textContent!.includes('72'));
        await change('#reset-password', 'valid-new-123');
        await change('#reset-passwordConfirmation', 'valid-new-123');
        await submit('form');
        await settle(() => writes.some((w) => w.path === '/api/auth/password-reset/confirm'));
        assert.equal(input('#reset-password').value, 'valid-new-123');
        assert.equal(input('#reset-passwordConfirmation').value, 'valid-new-123');
        assert.equal(writes.at(-1)!.body?.token, 'valid-test-token');
        failReset = false;
        await submit('form');
        await settle(() => document.body.textContent!.includes(translate('ru', 'password.saved')));
        assert.equal(document.querySelector('input[type="password"]'), null);
        for (const lang of ['ru', 'ky'] as const)
            for (const key of [
                'accountRules.passwordHint',
                'accountRules.nameHint',
                'fieldErrors.name.invalid_length',
                'fieldErrors.password.invalid_length',
            ]) {
                const text = translate(lang, key, { ...rules });
                assert.notEqual(text, key);
                assert.ok(!/\{\w+\}/.test(text), text);
            }
    } finally {
        await act(async () => root.unmount());
        for (const client of clients) client.clear();
    }
}
