import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { MemoryRouter, useLocation } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import BalancePage from '../src/pages/BalancePage';

const uuid = '3f2a9c1e-7b4d-4e8a-9c21-5d6f0a8b1e47';
const listing = '9b1d6c55-2f3e-4a7b-8c9d-0e1f2a3b4c5d';
const base = {
    orderType: null,
    orderId: null,
    orderLink: null,
    orderAmount: null,
    commissionPercent: null,
    commissionEnabled: null,
    promotionId: null,
    serviceKind: null,
    listingType: null,
    listingId: null,
};
const operations = [
    {
        ...base,
        id: uuid,
        type: 'SERVICE_PAYMENT',
        amount: '-50.00',
        balanceAfter: '5800.00',
        reason: 'PROMOTION_PAYMENT',
        createdAt: '2026-11-26T21:22:00+06:00',
        promotionId: 'p1',
        serviceKind: 'HIGHLIGHT',
        listingType: 'TRIP',
        listingId: listing,
    },
    {
        ...base,
        id: '42',
        type: 'ADJUSTMENT',
        amount: '-1000000.00',
        balanceAfter: '-999999.00',
        reason: 'Оплата продвижения по акции «Неделя объявлений».',
        createdAt: '2026-11-25T11:12:00+06:00',
    },
    {
        ...base,
        id: '43',
        type: 'ADJUSTMENT',
        amount: '1500000.00',
        balanceAfter: '1000001.00',
        reason: '   ',
        createdAt: '2026-11-25T10:00:00+06:00',
    },
    {
        ...base,
        id: '44',
        type: 'TOP_UP',
        amount: '500.00',
        balanceAfter: '1000000.00',
        reason: 'DEMO_CARD_TOP_UP',
        createdAt: '2026-11-25T09:05:00+06:00',
    },
];

let location = '';
function Where() {
    location = useLocation().search;
    return null;
}
async function settle(check: () => boolean, message = 'The expected balance history state did not appear') {
    for (let attempt = 0; attempt < 80; attempt++) {
        if (check()) return;
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    }
    assert.ok(check(), message);
}
async function click(node: Element | null | undefined) {
    assert.ok(node);
    await act(async () => (node as HTMLElement).click());
}
function text(node: Element | null | undefined) {
    return (node?.textContent ?? '').replace(/\s+/g, ' ').trim();
}
function button(label: string) {
    return [...document.querySelectorAll('button')].find((node) => text(node) === label);
}

export async function run() {
    let root: ReturnType<typeof createRoot> | undefined;
    let client: QueryClient | undefined;
    let copied = '';
    const directions: string[] = [];
    Object.defineProperty(window, 'isSecureContext', { configurable: true, value: true });
    Object.defineProperty(navigator, 'clipboard', {
        configurable: true,
        value: {
            writeText: async (value: string) => {
                copied = value;
            },
        },
    });
    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/balance')
            return Response.json({ amount: '1000000.00', currency: 'KGS', restricted: false });
        if (url.pathname === '/api/balance/operations') {
            const direction = url.searchParams.get('direction') ?? '';
            directions.push(direction);
            const items = operations.filter((item) =>
                direction === 'IN'
                    ? Number(item.amount) > 0
                    : direction === 'OUT'
                      ? Number(item.amount) < 0
                      : true,
            );
            return Response.json({ items, page: 0, size: 10, totalElements: items.length });
        }
        const id = decodeURIComponent(url.pathname.replace('/api/balance/operations/', ''));
        const found = operations.find((item) => item.id === id);
        return found ? Response.json(found) : Response.json({ code: 'not_found' }, { status: 404 });
    };

    async function mount(language: 'ru' | 'ky' | 'en', entry = '/balance.html') {
        if (root) await act(async () => root!.unmount());
        client?.clear();
        localStorage.setItem('sapargo.language', language);
        client = new QueryClient({
            defaultOptions: {
                queries: { retry: false, staleTime: Infinity, gcTime: 0 },
                mutations: { gcTime: 0 },
            },
        });
        client.setQueryData(['account'], {
            id: 'driver',
            name: 'Driver',
            language,
            roles: ['CLIENT', 'DRIVER'],
            vehicle: null,
        });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client!}>
                    <MemoryRouter initialEntries={[entry]}>
                        <LanguageProvider>
                            <SessionProvider>
                                <BalancePage />
                                <Where />
                            </SessionProvider>
                        </LanguageProvider>
                    </MemoryRouter>
                </QueryClientProvider>,
            ),
        );
        await settle(() => document.querySelectorAll('.balance-row').length > 0);
    }

    try {
        await mount('ru');
        assert.equal(text(document.querySelector('.balance-summary__value')), '1 млн сом');
        assert.equal(directions.at(-1), 'ALL');
        const sums = [...document.querySelectorAll('.balance-row__sum strong')].map(text);
        assert.deepEqual(sums, ['-50 сом', '-1 млн сом', '+1,5 млн сом', '+500 сом']);
        const rows = [...document.querySelectorAll('.balance-row')];
        assert.equal(text(rows[0].querySelector('.balance-row__status')), 'Списано');
        assert.equal(text(rows[0].querySelector('.balance-label')), 'Выделить');
        assert.equal(text(rows[1].querySelector('.balance-row__status')), 'Скорректировано');
        assert.equal(text(rows[3].querySelector('.balance-row__status')), 'Зачислено');
        assert.equal(text(rows[3].querySelector('.balance-label')), 'Картой');

        await click(button('Пополнения'));
        await settle(() => document.querySelectorAll('.balance-row').length === 2);
        assert.equal(directions.at(-1), 'IN');
        assert.equal(location, '?filter=in');
        assert.equal(button('Пополнения')!.getAttribute('aria-pressed'), 'true');
        await click(button('Списания'));
        await settle(
            () => directions.at(-1) === 'OUT' && document.querySelectorAll('.balance-row').length === 2,
        );
        assert.ok(
            [...document.querySelectorAll('.balance-row__sum strong')].every((node) =>
                text(node).startsWith('-'),
            ),
        );

        await click(document.querySelector('.balance-row__more'));
        await settle(() => !!document.querySelector('dialog[open] .balance-facts'));
        assert.equal(location, `?filter=out&id=${uuid}`);
        const dialog = document.querySelector('dialog[open]')!;
        assert.equal(text(dialog.querySelector('.balance-sheet__title p')), 'Оплата услуги: Выделить');
        assert.equal(text(dialog.querySelector('.balance-sheet__title h2')), '-50 сом');
        assert.equal(text(dialog.querySelector('.balance-status')), 'Списано');
        assert.equal(dialog.querySelector('.balance-comment'), null, 'A system reason is not a comment');
        const codes = [...dialog.querySelectorAll('.balance-facts__code')];
        assert.equal(codes.length, 2);
        assert.equal(text(codes[0].querySelector('dt')), 'ID объявления');
        assert.equal(text(codes[1].querySelector('dt')), 'Номер операции');
        assert.equal(text(codes[1].querySelector('.public-id__value')), uuid);
        await click(codes[1].querySelector('.public-id__copy'));
        await settle(() => copied === uuid, 'The copy button must copy the full UUID');
        assert.ok(text(dialog).includes('5 800 сом'));
        const go = [...dialog.querySelectorAll('a')].find((node) => text(node) === 'Перейти к объявлению');
        assert.equal(go?.getAttribute('href'), `/details.html?type=trip&id=${listing}`);
        await click(button('Закрыть'));
        await settle(() => !document.querySelector('dialog'));
        assert.equal(location, '?filter=out');

        await mount('ru', '/balance.html?id=42');
        await settle(() => !!document.querySelector('dialog[open] .balance-facts'));
        let open = document.querySelector('dialog[open]')!;
        assert.equal(
            text(open.querySelector('.balance-comment p')),
            'Оплата продвижения по акции «Неделя объявлений».',
        );
        assert.equal(text(open.querySelector('.balance-comment h3')), 'Комментарий');
        assert.equal(open.querySelectorAll('.balance-facts__code').length, 0);
        assert.ok(text(open).includes('№ 42'));
        assert.ok(text(open).includes('-999 999 сом'));
        assert.equal(text(open.querySelector('.balance-sheet__title h2')), '-1 млн сом');

        await mount('ru', '/balance.html?id=43');
        await settle(() => !!document.querySelector('dialog[open] .balance-facts'));
        open = document.querySelector('dialog[open]')!;
        assert.equal(open.querySelector('.balance-comment'), null, 'A blank comment must be hidden entirely');
        assert.equal(text(open).includes('Комментарий'), false);

        await mount('en');
        assert.equal(text(document.querySelector('.balance-summary__value')), '1 mln som');
        assert.ok(button('Top-ups') && button('Charges') && button('All'));
        assert.equal(text(document.querySelectorAll('.balance-row__sum strong')[2]), '+1.5 mln som');
        assert.equal(text(document.querySelector('.balance-row__status')), 'Debited');

        await mount('ky');
        assert.equal(text(document.querySelector('.balance-summary__value')), '1 млн сом');
        assert.ok(button('Толуктоолор') && button('Чегерүүлөр'));
        assert.equal(/balanceUi\./.test(document.body.textContent!), false);
    } finally {
        if (root) await act(async () => root!.unmount());
        client?.clear();
    }
}
