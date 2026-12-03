import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { LanguageProvider, translate, useLanguage } from '../src/i18n';
import { LayoutProvider } from '../src/layout';
import { SessionProvider } from '../src/session';
import { Shell } from '../src/components/Shell';
import { DateTime, Money } from '../src/components/ui';
import { dimensionLabel } from '../src/publications/itemSize';
import ru from '../src/i18n/ru.json';
import en from '../src/i18n/en.json';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

async function click(selector: string) {
    const element = document.querySelector<HTMLElement>(selector);
    assert.ok(element, selector);
    await act(async () => element.click());
}

type Tree = { [key: string]: unknown };
const pluralKeys = ['one', 'few', 'many', 'other'];
function leaves(tree: Tree, prefix = ''): Record<string, unknown> {
    const result: Record<string, unknown> = {};
    for (const [key, value] of Object.entries(tree)) {
        const plural =
            value && typeof value === 'object' && !Array.isArray(value)
                ? Object.keys(value).every((part) => pluralKeys.includes(part))
                : false;
        if (value && typeof value === 'object' && !Array.isArray(value) && !plural)
            Object.assign(result, leaves(value as Tree, `${prefix}${key}.`));
        else result[prefix + key] = value;
    }
    return result;
}
const placeholders = (value: unknown) => [...new Set(JSON.stringify(value).match(/\{\w+\}/g) || [])].sort();

function Sample() {
    const { t } = useLanguage();
    return (
        <section id="sample">
            <h1>{t('search.titles.passenger')}</h1>
            <p id="error">{t('errors.invalid_credentials')}</p>
            <p id="validation">{t('fieldErrors.required')}</p>
            <p id="status">{t('status.ride.OPEN')}</p>
            <p id="notification">{t('notifications.types.OFFER_ACCEPTED')}</p>
            <p id="plural">{t('card.passengers', { count: 2 })}</p>
            <p id="date">
                <DateTime value="2026-03-15T10:30:00+06:00" />
            </p>
            <p id="numeric">
                <DateTime value="2026-03-15" numeric />
            </p>
            <p id="money">
                <Money value="12500.5" />
            </p>
        </section>
    );
}

let account: Record<string, unknown> | null = null;
const patches: unknown[] = [];

export async function run() {
    const ruLeaves = leaves(ru as Tree);
    const enLeaves = leaves(en as Tree);
    for (const [key, value] of Object.entries(ruLeaves)) {
        assert.ok(key in enLeaves, `English translation for ${key}`);
        assert.deepEqual(placeholders(enLeaves[key]), placeholders(value), `Placeholders in ${key}`);
        if (!key.startsWith('profile.languages.'))
            assert.doesNotMatch(JSON.stringify(enLeaves[key]), /[А-Яа-яЁё]/u, `${key} is in English`);
    }
    assert.equal(translate('en', 'orders.offers', { count: 1 }), '1 offer');
    assert.equal(translate('en', 'orders.offers', { count: 5 }), '5 offers');
    const size = { lengthCm: '40.5', widthCm: '30', heightCm: '20' };
    assert.equal(dimensionLabel(size, 'en'), '40.5 × 30 × 20 cm');
    assert.equal(dimensionLabel(size, 'ru'), '40,5 × 30 × 20 см');

    globalThis.fetch = async (input, init) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (url.pathname === '/api/account') {
            if (init?.method === 'PATCH') return Response.json(account);
            return account
                ? Response.json(account)
                : Response.json({ code: 'authentication_required' }, { status: 401 });
        }
        if (url.pathname === '/api/account/language') {
            const body = JSON.parse(String(init?.body));
            patches.push(body.language);
            account = { ...account, language: body.language };
            return Response.json(account);
        }
        if (url.pathname.endsWith('unread-count')) return Response.json({ count: 0 });
        return Response.json({ items: [], page: 0, size: 20, totalElements: 0 });
    };

    let root: ReturnType<typeof createRoot> | undefined;
    async function mount() {
        if (root) await act(async () => root!.unmount());
        const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client}>
                    <LanguageProvider>
                        <LayoutProvider>
                            <SessionProvider>
                                <MemoryRouter initialEntries={['/']}>
                                    <Shell>
                                        <Sample />
                                    </Shell>
                                </MemoryRouter>
                            </SessionProvider>
                        </LayoutProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
        await settle(() => !!document.querySelector('[data-language="en"]'));
    }
    const text = (id: string) => document.getElementById(id)?.textContent;
    try {
        localStorage.removeItem('sapargo.language');
        await mount();
        assert.equal(text('error'), ru.errors.invalid_credentials);
        assert.equal(document.querySelector('[data-language="en"]')?.textContent, 'ENG');

        await click('.sg-header__lang [data-language="en"]');
        await settle(() => text('error') === en.errors.invalid_credentials);
        assert.equal(document.documentElement.lang, 'en');
        assert.equal(localStorage.getItem('sapargo.language'), 'en', 'Guest choice is saved in the browser');
        assert.equal(text('validation'), en.fieldErrors.required);
        assert.equal(text('status'), en.status.ride.OPEN);
        assert.equal(text('notification'), en.notifications.types.OFFER_ACCEPTED);
        assert.equal(text('plural'), '2 passengers');
        assert.equal(text('date'), 'Sun 15 Mar, 10:30');
        assert.equal(text('numeric'), '15/03/2026');
        assert.equal(text('money'), '12,500.5 som');
        assert.equal(patches.length, 0, 'Guest choice is not sent to the server');

        await mount();
        assert.equal(text('error'), en.errors.invalid_credentials, 'Guest language survives reload');
        await click('.sg-header__lang [data-language="ru"]');
        await settle(() => text('error') === ru.errors.invalid_credentials);
        assert.match(text('money') || '', /^12\s500,5 сом$/u);

        account = {
            id: 'client-1',
            name: 'Client',
            email: 'client@example.com',
            language: 'en',
            roles: ['CLIENT'],
            vehicle: null,
        };
        await mount();
        await settle(() => text('error') === en.errors.invalid_credentials);
        assert.equal(localStorage.getItem('sapargo.language'), 'en', 'Account language wins after sign-in');

        await click('.sg-header__lang [data-language="ky"]');
        await settle(() => patches.length === 1);
        assert.deepEqual(patches, ['ky'], 'Account language is saved on the server');
        await click('.sg-header__lang [data-language="en"]');
        await settle(() => patches.length === 2);
        assert.deepEqual(patches, ['ky', 'en']);
        assert.equal(text('error'), en.errors.invalid_credentials);

        localStorage.setItem('sapargo.language', 'ru');
        await mount();
        await settle(() => text('error') === en.errors.invalid_credentials);
    } finally {
        if (root) await act(async () => root!.unmount());
        localStorage.removeItem('sapargo.language');
    }
}
