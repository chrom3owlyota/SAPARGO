import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import { PromotionPayment } from '../src/promotions/PromotionPayment';
import { OwnerPromotions } from '../src/promotions/PromotionPanels';
import type { Payment, PaymentIntent, BatchPaymentIntent, Promotion } from '../src/promotions/api';

const listingPublicId = 'SGOTEST0001';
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
async function input(selector: string, value: string) {
    const node = document.querySelector<HTMLInputElement>(selector)!;
    await act(async () => {
        Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(node, value);
        node.dispatchEvent(new Event('input', { bubbles: true }));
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
    let paymentFailure = false;
    let ownerRequests: Promotion[] | undefined;
    const creations: unknown[] = [];
    let copied = '';
    Object.defineProperty(window, 'isSecureContext', { configurable: true, value: true });
    Object.defineProperty(navigator, 'clipboard', {
        configurable: true,
        value: {
            writeText: async (value: string) => {
                copied = value;
            },
        },
    });
    const posts: PaymentIntent[] = [];
    const replies = new Map<string, Payment>();
    const batchCalls: BatchPaymentIntent[] = [];
    const unknown: string[] = [];
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        let data: unknown;
        if (url.pathname === '/api/csrf') data = { headerName: 'X-CSRF-TOKEN', token: 'test' };
        else if (url.pathname === '/api/balance') {
            balanceCalls++;
            data = { amount: String(amount) + '.00', currency: 'KGS', restricted: amount < 0 };
        } else if (url.pathname === '/api/promotions/tariffs')
            data = [
                { kind: 'BOOST', price: 100 },
                { kind: 'HIGHLIGHT', price: 200 },
                { kind: 'URGENT', price: 50 },
            ];
        else if (
            url.pathname === '/api/promotions/listings/RIDE_REQUEST/listing-1' &&
            options?.method === 'POST'
        ) {
            const body = JSON.parse(String(options.body));
            creations.push(body);
            assert.deepEqual(Object.keys(body).sort(), ['expectedPrice', 'kind']);
            const created = {
                ...item,
                id: 'created-' + body.kind,
                kind: body.kind,
                price: body.expectedPrice,
            };
            ownerRequests = [...(ownerRequests || []), created];
            data = created;
        } else if (
            url.pathname === '/api/promotions/listings/ride/listing-1' ||
            url.pathname === '/api/promotions/listings/RIDE_REQUEST/listing-1'
        )
            data = {
                available: true,
                requests: ownerRequests ?? [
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
        else if (url.pathname === '/api/promotions/payments' && options?.method === 'POST') {
            const intent = JSON.parse(String(options.body)) as BatchPaymentIntent;
            batchCalls.push(intent);
            assert.deepEqual(Object.keys(intent).sort(), ['items', 'method', 'outcome']);
            assert.equal(intent.outcome, 'SUCCESS', 'The checkout does not select a payment result');
            intent.items.forEach((value) =>
                assert.deepEqual(Object.keys(value).sort(), ['promotionId', 'requestId']),
            );
            const response: Payment[] = [];
            for (const entry of [...intent.items].sort((a, b) =>
                a.promotionId.localeCompare(b.promotionId),
            )) {
                let reply = replies.get(entry.requestId);
                if (!reply) {
                    const promotion = ownerRequests!.find((value) => value.id === entry.promotionId)!;
                    const success = !paymentFailure;
                    if (success && intent.method === 'BALANCE') amount -= promotion.price;
                    reply = {
                        requestId: entry.requestId,
                        method: intent.method,
                        outcome: success ? 'SUCCESS' : 'FAILED',
                        id: 'batch-pay-' + replies.size,
                        promotionId: promotion.id,
                        ownerId: 'owner',
                        amount: promotion.price,
                        createdAt: '2026-11-20T12:00:00+06:00',
                        paidAt: success ? '2026-11-20T12:00:00+06:00' : null,
                        startsAt: success ? '2026-11-20T12:00:00+06:00' : null,
                        endsAt: success ? new Date(Date.now() + 86400000).toISOString() : null,
                        balanceOperationId: intent.method === 'BALANCE' ? 'batch-op-' + replies.size : null,
                        balanceAfter: intent.method === 'BALANCE' ? String(amount) : null,
                        legacy: false,
                    };
                    replies.set(entry.requestId, reply);
                    if (success)
                        ownerRequests = ownerRequests!.map((value): Promotion =>
                            value.id === promotion.id
                                ? {
                                      ...value,
                                      status: 'ACTIVE',
                                      demoPaidAt: reply!.paidAt,
                                      startsAt: reply!.startsAt,
                                      endsAt: reply!.endsAt,
                                  }
                                : value,
                        );
                }
                response.push(reply);
            }
            if (lost) {
                lost = false;
                throw new TypeError('Batch response lost after commit');
            }
            data = response;
        } else if (/^\/api\/promotions\/[^/]+\/payments$/.test(url.pathname) && options?.method !== 'POST') {
            const id = url.pathname.split('/')[3];
            const items = [...replies.values()].filter((value) => value.promotionId === id);
            data = { items, page: 0, size: 10, totalElements: items.length };
        } else if (url.pathname === '/api/promotions/promotion-1/payments' && options?.method === 'POST') {
            const intent = JSON.parse(String(options.body)) as PaymentIntent;
            posts.push(intent);
            assert.deepEqual(Object.keys(intent).sort(), ['method', 'outcome', 'requestId']);
            assert.equal(intent.outcome, 'SUCCESS', 'The checkout does not select a payment result');
            let reply = replies.get(intent.requestId);
            if (!reply) {
                paid = !paymentFailure;
                if (paid && intent.method === 'BALANCE') amount -= 100;
                reply = {
                    ...intent,
                    outcome: paid ? 'SUCCESS' : 'FAILED',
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
                                    <OwnerPromotions
                                        type="ride"
                                        id={item.listingId}
                                        listingPublicId={listingPublicId}
                                    />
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
        await input('#demo-card', '5555555555554444');
        await input('#demo-name', 'ALMA USER');
        await input('#demo-expiry', '11/' + String((new Date().getFullYear() + 4) % 100).padStart(2, '0'));
        await input('#demo-code', '321');
    };
    try {
        for (const language of ['ru', 'ky'] as const) {
            sessionStorage.clear();
            paid = false;
            await mount(false, language, true);
            await settle(() => !!document.querySelector('.promo-paybar button'));
            const calls = balanceCalls;
            await click('.promo-paybar button');
            await settle(() => !!document.querySelector('dialog[open]'));
            assert.equal(document.querySelector<HTMLInputElement>(balance)!.disabled, true);
            assert.equal(balanceCalls, calls, 'Clients must not call the driver balance API');
            assert.ok(document.querySelector('.promotion-early-warning')!.textContent!.length > 60);
            assert.equal(document.querySelector('.promotion-demo-notice'), null);
            assert.equal(document.querySelector('.promotion-test-card button'), null);
            assert.equal(document.querySelector('#demo-outcome'), null);
            assert.equal(
                /Реальные деньги|Чыныгы акча|Заполнить данные|Маалыматтарды толтуруу|Результат оплаты|Төлөмдүн жыйынтыгы|не отправляются|жөнөтүлбөйт/i.test(
                    document.querySelector('.promotion-checkout')!.textContent!,
                ),
                false,
            );
            assert.equal(
                /promotion\.(checkout|kinds)|errors\.promotion/.test(document.body.textContent!),
                false,
            );
            assert.equal(/демо|демонстр|тестов|тесттик/i.test(document.body.textContent!), false);
            const listingLink = document.querySelector<HTMLAnchorElement>(
                '.promotion-checkout .public-id__value',
            )!;
            assert.equal(listingLink.textContent, `#${listingPublicId}`);
            assert.equal(listingLink.getAttribute('href'), `/details.html?type=ride&id=${item.listingId}`);
            await click('.promotion-checkout .public-id__copy');
            assert.equal(copied, item.listingId, 'Copy must use the entire raw listing ID');
            const before = posts.length;
            await submit();
            await settle(() => !!document.querySelector('.sg-form-alert'));
            assert.equal(posts.length, before, 'Empty card fields must not submit a payment');
            await fill();
            for (const expiry of ['00/30', '13/30', '01/00']) {
                await input('#demo-expiry', expiry);
                await submit();
                assert.equal(posts.length, before, 'An invalid or expired month must not submit a payment');
            }
            await fill();
            paymentFailure = true;
            await submit();
            await settle(() => !!document.querySelector('.sg-form-alert'));
            assert.equal(paid, false);
            assert.equal(posts.length, before + 1);
            paymentFailure = false;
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
        assert.equal(document.querySelector('.promotion-balance-preview button'), null);
        assert.equal(document.querySelector('.promotion-balance-preview a'), null);
        assert.ok(
            document
                .querySelector('.promotion-balance-preview')!
                .textContent!.includes('Недостаточно средств — пополните расчётный баланс'),
        );
        await click(direct);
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
        sessionStorage.clear();
        paid = false;
        ownerRequests = [];
        await mount(false, 'ru', true);
        await settle(() => !!document.querySelector('.promo-paybar button'));
        assert.equal(document.querySelector<HTMLButtonElement>('.promo-paybar button')!.disabled, true);
        const beforeCreation = creations.length;
        await click('[data-kind="HIGHLIGHT"] button');
        assert.equal(creations.length, beforeCreation, 'Selection alone must not create or pay a request');
        await act(async () => {
            const button = document.querySelector<HTMLButtonElement>('.promo-paybar button')!;
            button.click();
            button.click();
        });
        await settle(() => !!document.querySelector('dialog[open]'));
        assert.equal(
            creations.length,
            beforeCreation + 1,
            'Opening checkout twice must create only one request',
        );
        assert.deepEqual(creations.at(-1), { kind: 'HIGHLIGHT', expectedPrice: 200 });
        assert.ok(document.querySelector('dialog .balance-details')!.textContent!.includes('200'));
        ownerRequests = [
            { ...item, status: 'ACTIVE', endsAt: new Date(Date.now() + 86400000).toISOString() },
            {
                ...item,
                id: 'urgent-active',
                kind: 'URGENT',
                status: 'ACTIVE',
                endsAt: new Date(Date.now() + 86400000).toISOString(),
            },
            { ...item, id: 'unpaid-highlight', kind: 'HIGHLIGHT', price: 50 },
        ];
        await mount(false, 'ky', true);
        await settle(() => document.querySelectorAll('.promo-service-active').length === 2);
        assert.equal(document.querySelectorAll('.promo-service-card').length, 3);
        assert.ok(document.querySelector('.promo-paybar')!.textContent!.includes('50'));
        assert.equal(document.querySelector('[data-kind="BOOST"] button'), null);
        assert.equal(document.querySelector('[data-kind="URGENT"] button'), null);
        const priorCreations = creations.length;
        await click('.promo-paybar button');
        await settle(() => !!document.querySelector('dialog[open]'));
        assert.equal(creations.length, priorCreations, 'An existing unpaid request must be reused');
        assert.ok(
            document.querySelector('dialog .balance-details')!.textContent!.includes('50'),
            'An unpaid request keeps its saved price after a tariff change',
        );
        assert.equal(/демо|демонстр|тестов|тесттик/i.test(document.body.textContent!), false);
        await click('dialog button[type="button"].sg-btn--outline');
        await click('.promo-history-toggle');
        await click('.promo-history-record:last-child .promo-history-details-button');
        await click('.promo-history-pay');
        assert.equal(
            document.querySelector('.promotion-checkout .public-id__value')!.textContent,
            `#${listingPublicId}`,
        );
        sessionStorage.clear();
        ownerRequests = [];
        amount = 300;
        await mount(true, 'ru', true);
        await settle(() => document.querySelectorAll('.promo-service-card').length === 3);
        await click('[data-kind="BOOST"] button');
        await click('[data-kind="HIGHLIGHT"] button');
        assert.equal(document.querySelectorAll('.promo-service-select[aria-pressed="true"]').length, 2);
        assert.ok(document.querySelector('.promo-paybar')!.textContent!.includes('300'));
        await click('[data-kind="BOOST"] button');
        assert.ok(document.querySelector('.promo-paybar')!.textContent!.includes('200'));
        await click('[data-kind="BOOST"] button');
        await click('.promo-paybar button');
        await settle(() => !!document.querySelector('dialog[open]'));
        assert.equal(document.querySelectorAll('.promotion-checkout-services li').length, 2);
        assert.equal(
            document.querySelector('.promotion-checkout .public-id__value')!.textContent,
            `#${listingPublicId}`,
        );
        await click(balance);
        const beforeBatch = batchCalls.length;
        lost = true;
        await submit();
        await settle(() => !!document.querySelector('.sg-form-alert'));
        assert.equal(amount, 0);
        assert.equal(
            document.querySelector<HTMLButtonElement>(confirm)!.disabled,
            false,
            'A committed batch remains replayable after its entire balance was spent',
        );
        const batchIntent = batchCalls.at(-1)!;
        await submit();
        await settle(() => !!document.querySelector('.promotion-payment-success'));
        assert.equal(batchCalls.length, beforeBatch + 2);
        assert.deepEqual(batchCalls.at(-1), batchIntent);
        assert.equal(amount, 0, 'A batch replay cannot charge any service again');
        assert.equal(document.querySelectorAll('.promotion-activated-list li').length, 2);
        await click('.promotion-payment-success button');
        await click('.promo-history-toggle');
        await settle(() => document.querySelectorAll('.promo-history-record').length === 2);
        assert.equal(document.querySelector('.promo-history-list')!.textContent!.includes('created-'), false);
        await click('.promo-history-details-button');
        await settle(() => document.querySelectorAll('.promo-attempt').length === 1);
        sessionStorage.clear();
        ownerRequests = [];
        amount = 1000;
        await mount(false, 'ky', true);
        await settle(() => document.querySelectorAll('.promo-service-card').length === 3);
        await click('[data-kind="BOOST"] button');
        await click('[data-kind="URGENT"] button');
        await click('.promo-paybar button');
        await settle(() => !!document.querySelector('dialog[open]'));
        await fill();
        paymentFailure = true;
        await submit();
        await settle(() => !!document.querySelector('.sg-form-alert'));
        assert.equal(ownerRequests.filter((value) => value.status === 'ACTIVE').length, 0);
        paymentFailure = false;
        await submit();
        await settle(() => !!document.querySelector('.promotion-payment-success'));
        assert.equal(ownerRequests.filter((value) => value.status === 'ACTIVE').length, 2);
        assert.equal(amount, 1000, 'A direct batch does not touch the balance');
        assert.deepEqual(unknown, []);
        console.log(
            'Verified manual card entry and validation, no autofill/result controls or simulation notices in RU/KY, server success/failure, multi-select and deselect, one confirmation for several services, batch success/failure, replay after spending the entire balance, compact history and lazy payment details, service cards, active status, request creation without duplicates, saved price, full ID copying, concise insufficient-funds message, visible early-end warning, disabled balance for clients without API calls, driver selection, 1000→900 balance preview, insufficient funds, debt isolation, double submit, lost-response replay, and Escape cancellation. Native focus/layout require a browser.',
        );
    } finally {
        if (root) await act(async () => root!.unmount());
        client?.clear();
        sessionStorage.clear();
    }
}
