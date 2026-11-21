import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import BalancePage from '../src/pages/BalancePage';

async function settle(check: () => boolean) {
    for (let attempt = 0; attempt < 80; attempt++) {
        if (check()) return;
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    }
    assert.ok(check(), 'The expected balance UI state did not appear');
}
async function click(selector: string) {
    const node = document.querySelector<HTMLButtonElement>(selector);
    assert.ok(node, selector);
    await act(async () => node.click());
}
async function input(selector: string, value: string) {
    const node = document.querySelector<HTMLInputElement>(selector);
    assert.ok(node, selector);
    await act(async () => {
        Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(node, value);
        node.dispatchEvent(new Event('input', { bubbles: true }));
    });
}
async function submit(twice = false) {
    await act(async () => {
        const form = document.querySelector('dialog form')!;
        form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
        if (twice) form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    });
}

export async function run() {
    let root: ReturnType<typeof createRoot> | undefined;
    let client: QueryClient | undefined;
    let amount = 0;
    let balanceCalls = 0;
    let loseResponse = false;
    let rejectNext = false;
    let delay = false;
    let release: (() => void) | undefined;
    const posts: { amount: string; requestId: string }[] = [];
    const pages: number[] = [];
    const replies = new Map<string, { id: string; amount: string; balanceAfter: string }>();
    let operations: unknown[] = [];
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (url.pathname === '/api/balance') {
            balanceCalls++;
            return Response.json({ amount: amount.toFixed(2), currency: 'KGS', restricted: amount < 0 });
        }
        if (url.pathname === '/api/balance/operations') {
            const page = Number(url.searchParams.get('page'));
            pages.push(page);
            return Response.json({
                items: operations.slice(page * 10, page * 10 + 10),
                page,
                size: 10,
                totalElements: operations.length,
            });
        }
        assert.equal(url.pathname, '/api/balance/top-ups');
        assert.equal(options?.method, 'POST');
        assert.equal(new Headers(options?.headers).get('X-CSRF-TOKEN'), 'test');
        const body = JSON.parse(String(options?.body));
        assert.deepEqual(
            Object.keys(body).sort(),
            ['amount', 'requestId'],
            'Only the amount and retry key may leave the browser',
        );
        posts.push(body);
        if (rejectNext) {
            rejectNext = false;
            return Response.json(
                { code: 'validation_failed', fieldErrors: { amount: 'invalid' } },
                { status: 400 },
            );
        }
        let reply = replies.get(body.requestId);
        if (!reply) {
            amount = Math.round((amount + Number(body.amount)) * 100) / 100;
            reply = { id: crypto.randomUUID(), amount: body.amount, balanceAfter: amount.toFixed(2) };
            replies.set(body.requestId, reply);
            operations.unshift({
                ...reply,
                type: 'TOP_UP',
                reason: 'DEMO_CARD_TOP_UP',
                createdAt: new Date().toISOString(),
                orderType: null,
                orderId: null,
                orderLink: null,
                orderAmount: null,
                commissionPercent: null,
                commissionEnabled: null,
            });
        }
        if (delay)
            await new Promise<void>((resolve) => {
                release = resolve;
            });
        if (loseResponse) {
            loseResponse = false;
            throw new TypeError('Response lost after the top-up committed');
        }
        return Response.json(reply);
    };

    async function mount(driver = true, language: 'ru' | 'ky' = 'ru', page = 0) {
        if (root) await act(async () => root!.unmount());
        client?.clear();
        localStorage.setItem('sapargo.language', language);
        client = new QueryClient({
            defaultOptions: { queries: { retry: false, staleTime: Infinity, gcTime: 0 } },
        });
        client.setQueryData(['account'], {
            id: 'driver',
            name: 'Driver',
            language,
            roles: driver ? ['CLIENT', 'DRIVER'] : ['CLIENT'],
            vehicle: null,
        });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client!}>
                    <MemoryRouter initialEntries={['/balance.html?page=' + page]}>
                        <LanguageProvider>
                            <SessionProvider>
                                <BalancePage />
                            </SessionProvider>
                        </LanguageProvider>
                    </MemoryRouter>
                </QueryClientProvider>,
            ),
        );
        if (driver) await settle(() => !!document.querySelector('.balance-summary button'));
    }
    async function open() {
        await click('.balance-summary button');
        await settle(() => !!document.querySelector('dialog[open]'));
    }
    async function fill(value = '500') {
        await input('#balance-top-up-amount', value);
        await input('#demo-card', '5555555555554444');
        await input('#demo-name', 'ALMA USER');
        await input('#demo-expiry', '11/' + String((new Date().getFullYear() + 4) % 100).padStart(2, '0'));
        await input('#demo-code', '321');
    }
    function reset() {
        sessionStorage.clear();
        amount = 0;
        operations = [];
        posts.length = 0;
        pages.length = 0;
        replies.clear();
    }
    try {
        for (const language of ['ru', 'ky'] as const) {
            reset();
            amount = -100;
            await mount(true, language, 2);
            await open();
            assert.equal(
                document.querySelector('input[value="BALANCE"]'),
                null,
                'A balance cannot top itself up',
            );
            assert.ok(document.querySelector('.promotion-card-preview'));
            await submit();
            await settle(() => !!document.querySelector('.sg-form-alert'));
            assert.equal(posts.length, 0);
            await fill();
            for (const value of ['0', '-1', '0.001', '1000000000.01', '1e3']) {
                await input('#balance-top-up-amount', value);
                await submit();
                assert.equal(posts.length, 0, 'An invalid amount must not reach the server');
            }
            await input('#balance-top-up-amount', '500,25');
            await input('#demo-expiry', '08/10');
            await submit();
            assert.equal(posts.length, 0, 'Expired cards must be rejected');
            await fill('500,25');
            await submit();
            await settle(() => !!document.querySelector('.promotion-payment-success'));
            await settle(() => !!document.querySelector('.balance-operation'));
            assert.equal(posts.length, 1);
            assert.equal(posts[0].amount, '500.25');
            assert.equal(amount, 400.25);
            assert.equal(operations.length, 1);
            assert.ok(
                pages.includes(2) && pages.includes(0),
                'A top-up must return history to its first page',
            );
            assert.equal(
                document.querySelector('.balance-summary [role="status"]'),
                null,
                'Paying off debt must remove its notice',
            );
            assert.equal(
                /DEMO_CARD_TOP_UP|balance\.topUp|balance\.cardTopUp|promotion\.checkout/.test(
                    document.body.textContent!,
                ),
                false,
            );
            assert.equal(sessionStorage.length, 0);
            await click('.promotion-payment-success button');
            assert.equal(document.querySelector('dialog'), null);
            await open();
            assert.equal(
                document.querySelector<HTMLInputElement>('#demo-card')!.value,
                '',
                'Reopening must not retain card details',
            );
            await act(async () =>
                document.querySelector('dialog')!.dispatchEvent(new Event('cancel', { cancelable: true })),
            );
            assert.equal(document.querySelector('dialog'), null);
            assert.equal(posts.length, 1, 'Closing must not make a payment');
        }

        reset();
        await mount();
        await open();
        await fill();
        loseResponse = true;
        await submit();
        await settle(() => !!document.querySelector('.sg-form-alert'));
        assert.equal(amount, 500);
        assert.equal(posts.length, 1);
        const pending = JSON.parse(sessionStorage.getItem('sapargo.balance-top-up.driver')!);
        assert.deepEqual(Object.keys(pending).sort(), ['amount', 'requestId']);
        assert.equal(JSON.stringify(pending).includes('5555555555554444'), false);
        await click('dialog .sg-sheet__head button');
        await open();
        assert.equal(document.querySelector<HTMLInputElement>('#balance-top-up-amount')!.disabled, true);
        assert.equal(document.querySelector<HTMLInputElement>('#demo-card')!.value, '');
        await submit();
        await settle(() => !!document.querySelector('.promotion-payment-success'));
        assert.equal(posts.length, 2);
        assert.deepEqual(
            posts[1],
            posts[0],
            'Retry after closing must retain the original amount and request ID',
        );
        assert.equal(amount, 500);
        assert.equal(operations.length, 1);

        reset();
        await mount();
        await open();
        await fill();
        delay = true;
        await submit(true);
        await settle(() => !!release);
        assert.equal(posts.length, 1, 'Double submission must not send another request');
        assert.equal(
            document.querySelector<HTMLButtonElement>('dialog button[type="submit"]')!.disabled,
            true,
        );
        await act(async () =>
            document.querySelector('dialog')!.dispatchEvent(new Event('cancel', { cancelable: true })),
        );
        assert.ok(document.querySelector('dialog[open]'), 'Escape must not close a pending top-up');
        delay = false;
        await act(async () => release!());
        release = undefined;
        await settle(() => !!document.querySelector('.promotion-payment-success'));
        assert.equal(amount, 500);

        reset();
        await mount();
        await open();
        await fill();
        rejectNext = true;
        await submit();
        await settle(() => !!document.querySelector('.sg-form-alert'));
        assert.equal(amount, 0);
        assert.equal(sessionStorage.length, 0);
        assert.equal(document.querySelector<HTMLInputElement>('#balance-top-up-amount')!.disabled, false);
        await submit();
        await settle(() => !!document.querySelector('.promotion-payment-success'));
        assert.notEqual(
            posts[0].requestId,
            posts[1].requestId,
            'A definite rejection permits a corrected new attempt',
        );

        reset();
        const before = balanceCalls;
        await mount(false);
        assert.equal(document.querySelector('.balance-summary button'), null);
        assert.equal(balanceCalls, before, 'Clients must not call the driver balance API');
        assert.equal(posts.length, 0);
    } finally {
        if (root) await act(async () => root!.unmount());
        client?.clear();
    }
}
