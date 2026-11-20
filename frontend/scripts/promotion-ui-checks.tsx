import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import { PromotionPayment } from '../src/promotions/PromotionPayment';
import { OwnerPromotions } from '../src/promotions/PromotionPanels';
import type { Payment, PaymentIntent, Promotion } from '../src/promotions/api';

const item: Promotion = {
    id: 'promotion-1',
    listingType: 'RIDE_REQUEST',
    listingId: 'listing-1',
    ownerId: 'owner',
    ownerName: 'Owner',
    kind: 'BOOST',
    price: 100,
    status: 'AWAITING_PAYMENT',
    createdAt: '2026-11-19T12:00:00+06:00',
    demoPaidAt: null,
    startsAt: null,
    endsAt: null,
    activatedBy: null,
    disabledAt: null,
    disabledBy: null,
    activationSource: null,
    terminatedAt: null,
    terminationReason: null,
    paymentId: null,
    paymentMethod: null,
    balanceOperationId: null,
};
async function settle(condition: () => boolean) {
    for (let i = 0; i < 100 && !condition(); i++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), 'Expected UI state did not appear: ' + document.body.textContent!.slice(-1600));
}
async function click(selector: string) {
    const node = document.querySelector<HTMLElement>(selector);
    assert.ok(node, selector);
    await act(async () => {
        node.click();
    });
}
async function select(selector: string, value: string) {
    const node = document.querySelector<HTMLSelectElement>(selector)!;
    await act(async () => {
        Object.getOwnPropertyDescriptor(HTMLSelectElement.prototype, 'value')!.set!.call(node, value);
        node.dispatchEvent(new Event('change', { bubbles: true }));
    });
}
async function submit() {
    await act(async () => {
        document
            .querySelector('dialog form')!
            .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    });
}
export async function run() {
    let root: ReturnType<typeof createRoot> | undefined, client: QueryClient | undefined;
    let amount = 1000,
        balanceCalls = 0,
        closed = 0,
        lost = false,
        delay = false,
        release: (() => void) | undefined;
    let paid = false;
    const posts: PaymentIntent[] = [];
    const replies = new Map<string, Payment>();
    const unknown: string[] = [];
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        let data: unknown;
        if (url.pathname === '/api/csrf') data = { headerName: 'X-CSRF-TOKEN', token: 'test' };
        else if (url.pathname === '/api/balance') {
            balanceCalls++;
            data = { amount: String(amount) + '.00', currency: 'KGS', restricted: amount < 0 };
        } else if (url.pathname === '/api/promotions/tariffs') data = [{ kind: 'BOOST', price: 100 }];
        else if (
            url.pathname === '/api/promotions/listings/ride/listing-1' ||
            url.pathname === '/api/promotions/listings/RIDE_REQUEST/listing-1'
        )
            data = {
                available: true,
                requests: [
                    paid
                        ? {
                              ...item,
                              status: 'ACTIVE',
                              startsAt: '2026-11-19T12:00:00+06:00',
                              endsAt: '2026-11-20T12:00:00+06:00',
                              activationSource: 'SYSTEM',
                          }
                        : item,
                ],
            };
        else if (url.pathname === '/api/promotions/promotion-1/payments' && options?.method === 'POST') {
            const intent = JSON.parse(String(options.body)) as PaymentIntent;
            posts.push(intent);
            assert.deepEqual(Object.keys(intent).sort(), ['method', 'outcome', 'requestId']);
            let reply = replies.get(intent.requestId);
            if (!reply) {
                if (intent.method === 'BALANCE') amount -= 100;
                paid = intent.outcome === 'SUCCESS';
                reply = {
                    ...intent,
                    id: 'pay-' + replies.size,
                    promotionId: item.id,
                    ownerId: 'owner',
                    amount: 100,
                    createdAt: '2026-11-19T12:00:00+06:00',
                    paidAt: paid ? '2026-11-19T12:00:00+06:00' : null,
                    startsAt: paid ? '2026-11-19T12:00:00+06:00' : null,
                    endsAt: paid ? '2026-11-20T12:00:00+06:00' : null,
                    balanceOperationId: intent.method === 'BALANCE' ? 'operation-1' : null,
                    balanceAfter: intent.method === 'BALANCE' ? String(amount) : null,
                    legacy: false,
                };
                replies.set(intent.requestId, reply);
            }
            if (delay)
                await new Promise<void>((resolve) => {
                    release = resolve;
                });
            if (lost) {
                lost = false;
                throw new TypeError('Response lost after commit');
            }
            data = reply;
        } else {
            unknown.push(url.pathname);
            throw new Error('Unexpected request ' + url);
        }
        return Response.json(data);
    };
    async function mount(driver: boolean, language: 'ru' | 'ky' = 'ru', panel = false) {
        if (root) await act(async () => root!.unmount());
        client?.clear();
        localStorage.setItem('sapargo.language', language);
        client = new QueryClient({
            defaultOptions: { queries: { retry: false, staleTime: Infinity, gcTime: 0 } },
        });
        client.setQueryData(['account'], {
            id: 'owner',
            name: 'Owner',
            language,
            roles: driver ? ['CLIENT', 'DRIVER'] : ['CLIENT'],
            vehicle: null,
        });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client!}>
                    <MemoryRouter>
                        <LanguageProvider>
                            <SessionProvider>
                                {panel ? (
                                    <OwnerPromotions type="ride" id="listing-1" />
                                ) : (
                                    <PromotionPayment
                                        item={item}
                                        onClose={() => {
                                            closed++;
                                        }}
                                    />
                                )}
                            </SessionProvider>
                        </LanguageProvider>
                    </MemoryRouter>
                </QueryClientProvider>,
            ),
        );
    }
    const confirm = 'dialog button[type="submit"]';
    const direct = 'input[value="DIRECT_DEMO"]';
    const balance = 'input[value="BALANCE"]';
    const fill = async () => {
        await click('.promotion-test-card button');
    };
    try {
        for (const language of ['ru', 'ky'] as const) {
            sessionStorage.clear();
            paid = false;
            await mount(false, language, true);
            await settle(() => !!document.querySelector('.promo-actions button'));
            const calls = balanceCalls;
            await click('.promo-actions button');
            await settle(() => !!document.querySelector('dialog[open]'));
            assert.equal(document.querySelector<HTMLInputElement>(balance)!.disabled, true);
            assert.equal(balanceCalls, calls, 'Clients must not call the driver balance API');
            assert.ok(document.querySelector('.promotion-early-warning')!.textContent!.length > 60);
            assert.ok(document.querySelector('.promotion-demo-notice')!.textContent!.length > 20);
            assert.equal(
                /promotion\.(checkout|kinds)|errors\.promotion/.test(document.body.textContent!),
                false,
            );
            const before = posts.length;
            await fill();
            await select('#demo-outcome', 'FAILED');
            await submit();
            await settle(() => !!document.querySelector('.sg-form-alert'));
            assert.equal(paid, false);
            assert.equal(posts.length, before + 1);
            await select('#demo-outcome', 'SUCCESS');
            await submit();
            await settle(() => !!document.querySelector('.promotion-payment-success'));
            assert.ok(document.querySelector('.promotion-payment-success')!.textContent!.includes('pay-'));
            assert.equal(posts.at(-1)!.method, 'DIRECT_DEMO');
            assert.notEqual(posts.at(-1)!.requestId, posts.at(-2)!.requestId);
            assert.equal(balanceCalls, calls);
        }
        sessionStorage.clear();
        paid = false;
        amount = 1000;
        await mount(true);
        await settle(() => balanceCalls > 0);
        await click(balance);
        await settle(() => !!document.querySelector('.promotion-balance-preview'));
        assert.ok(document.querySelector('.promotion-balance-preview')!.textContent!.includes('900'));
        const before = posts.length;
        delay = true;
        await submit();
        await settle(() => !!release);
        assert.equal(document.querySelector<HTMLButtonElement>(confirm)!.disabled, true);
        await submit();
        assert.equal(posts.length, before + 1, 'Repeated submit during an in-flight payment must be ignored');
        await act(async () => {
            delay = false;
            release!();
        });
        await settle(() => !!document.querySelector('.promotion-payment-success'));
        assert.equal(amount, 900);
        assert.equal(posts.at(-1)!.method, 'BALANCE');
        sessionStorage.clear();
        paid = false;
        amount = 25;
        await mount(true);
        await click(balance);
        await settle(() => !!document.querySelector('.promotion-balance-preview'));
        assert.equal(document.querySelector<HTMLButtonElement>(confirm)!.disabled, true);
        const noPost = posts.length;
        await submit();
        assert.equal(posts.length, noPost);
        await click('.promotion-balance-preview button');
        assert.equal(document.querySelector<HTMLInputElement>(direct)!.checked, true);
        sessionStorage.clear();
        paid = false;
        amount = -25;
        await mount(true);
        await fill();
        await submit();
        await settle(() => !!document.querySelector('.promotion-payment-success'));
        assert.equal(amount, -25, 'Direct payment does not repay debt');
        sessionStorage.clear();
        paid = false;
        amount = 1000;
        await mount(true);
        await click(balance);
        lost = true;
        await submit();
        await settle(() => !!document.querySelector('.sg-form-alert'));
        const retry = posts.at(-1)!;
        assert.equal(document.querySelector<HTMLInputElement>(direct)!.matches(':disabled'), true);
        await submit();
        await settle(() => !!document.querySelector('.promotion-payment-success'));
        assert.deepEqual(posts.at(-1), retry);
        assert.equal(amount, 900, 'Lost-response retry must not debit twice');
        sessionStorage.clear();
        paid = false;
        await mount(false);
        const cancellationCount = posts.length;
        await act(async () => {
            document.querySelector('dialog')!.dispatchEvent(new Event('cancel', { cancelable: true }));
        });
        assert.ok(closed > 0);
        assert.equal(posts.length, cancellationCount);
        assert.deepEqual(unknown, []);
        console.log(
            'Verified RU/KY modal launch, visible warning, disabled balance for clients without API calls, direct success/failure, driver selection, 1000→900 balance preview, insufficient funds, debt isolation, double submit, lost-response replay, and Escape cancellation. Native focus/layout require a browser.',
        );
    } finally {
        if (root) await act(async () => root!.unmount());
        client?.clear();
        sessionStorage.clear();
    }
}
