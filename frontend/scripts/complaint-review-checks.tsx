import assert from 'node:assert/strict';
import { act, type ReactNode } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import { ComplaintForm } from '../src/complaints/ComplaintForm';
import { ReviewEditor } from '../src/components/Reviews';
import ru from '../src/i18n/ru.json';

async function settle(condition: () => boolean, message = 'Expected UI state did not appear') {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `${message}: ${document.body.textContent}`);
}

async function change(selector: string, value: string) {
    const element = document.querySelector<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>(
        selector,
    );
    assert.ok(element, selector);
    const prototype = Object.getPrototypeOf(element);
    await act(async () => {
        Object.getOwnPropertyDescriptor(prototype, 'value')!.set!.call(element, value);
        element.dispatchEvent(
            new window.Event(element.tagName === 'SELECT' ? 'change' : 'input', { bubbles: true }),
        );
    });
}

async function click(element: Element | null | undefined) {
    assert.ok(element);
    await act(async () => {
        (element as HTMLElement).click();
    });
}

const submitButton = () => document.querySelector<HTMLButtonElement>('button[type=submit]');

type Write = { path: string; body: unknown };

export async function run() {
    const writes: Write[] = [];
    let reviewConflict = false;
    globalThis.fetch = async (input, options = {}) => {
        const url = new URL(String(input), 'http://localhost');
        const method = options.method || 'GET';
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (url.pathname === '/api/account')
            return Response.json({
                id: 'client',
                name: 'Айгүл',
                language: 'ru',
                roles: ['CLIENT'],
                vehicle: null,
            });
        if (url.pathname === '/api/complaints/orders')
            return Response.json({
                items: [
                    {
                        id: 'order-1',
                        publicId: 'SGO0000001',
                        type: 'PASSENGER',
                        status: 'COMPLETED',
                        customer: { id: 'client', name: 'Айгүл' },
                        driver: { id: 'driver', name: 'Бакыт' },
                        from: 'Бишкек',
                        to: 'Нарын',
                        price: '900',
                        departureAt: '2026-12-01T03:00:00Z',
                        date: null,
                        createdAt: '2026-11-30T10:00:00Z',
                    },
                ],
                page: 0,
                size: 50,
                totalElements: 1,
            });
        if (method === 'POST') {
            writes.push({ path: url.pathname, body: JSON.parse(String(options.body)) });
            if (url.pathname === '/api/complaints') return Response.json({ id: 'complaint-7' });
            if (url.pathname === '/api/passenger-requests/seat-1/reviews') {
                if (reviewConflict) return Response.json({ code: 'review_exists' }, { status: 409 });
                return Response.json({
                    id: 'review-1',
                    rating: 4,
                    text: 'Вовремя',
                    createdAt: '2026-12-02T10:00:00Z',
                });
            }
        }
        if (url.pathname === '/api/passenger-requests/seat-1/review')
            return Response.json({
                canReview: false,
                myReview: {
                    id: 'review-0',
                    rating: 5,
                    text: 'Уже оценил',
                    createdAt: '2026-12-02T09:00:00Z',
                },
            });
        throw new Error(`Unexpected request: ${method} ${url.pathname}`);
    };

    let location = '';
    function Where() {
        const current = useLocation();
        location = current.pathname + current.search;
        return null;
    }
    let root: ReturnType<typeof createRoot> | undefined;
    let client: QueryClient | undefined;
    async function mount(path: string, page: ReactNode) {
        if (root) await act(async () => root!.unmount());
        client?.clear();
        client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
        root = createRoot(document.getElementById('root')!);
        await act(async () =>
            root!.render(
                <QueryClientProvider client={client!}>
                    <LanguageProvider>
                        <SessionProvider>
                            <MemoryRouter initialEntries={[path]}>
                                <Routes>
                                    <Route
                                        path="*"
                                        element={
                                            <>
                                                {page}
                                                <Where />
                                            </>
                                        }
                                    />
                                </Routes>
                            </MemoryRouter>
                        </SessionProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            ),
        );
    }

    try {
        // A client files a complaint about a finished order and lands on its card.
        await mount('/complaints.html?new=1&returnTo=%2F%3Fview%3Dmy', <ComplaintForm />);
        await settle(() => !!document.querySelector('#complaint-order option[value="PASSENGER:order-1"]'));
        assert.ok(submitButton()?.disabled, 'Nothing to send before the order, reason and text are chosen');
        await change('#complaint-order', 'PASSENGER:order-1');
        await change('#complaint-reason', 'NO_SHOW');
        await change('#complaint-description', '   ');
        assert.ok(submitButton()?.disabled, 'Spaces alone are not a description');
        await change('#complaint-description', '  Водитель не приехал  ');
        assert.equal(submitButton()?.disabled, false);
        await click(submitButton());
        await settle(
            () => location.startsWith('/complaints.html?id=complaint-7'),
            'Expected the complaint card',
        );
        assert.deepEqual(writes, [
            {
                path: '/api/complaints',
                body: {
                    orderType: 'PASSENGER',
                    orderId: 'order-1',
                    reason: 'NO_SHOW',
                    description: 'Водитель не приехал',
                },
            },
        ]);
        assert.equal(
            new URLSearchParams(location.split('?')[1]).get('returnTo'),
            '/?view=my',
            'The complaint card keeps the way back to My',
        );

        // A passenger rates the driver after the trip; the rating is required.
        writes.length = 0;
        const recipient = { id: 'driver', name: 'Бакыт' };
        await mount(
            '/details.html',
            <ReviewEditor
                type="passenger"
                id="seat-1"
                state={{ canReview: true, myReview: null }}
                recipient={recipient}
            />,
        );
        await click(
            [...document.querySelectorAll('button')].find(
                (button) => button.textContent === ru.reviews.leave,
            ),
        );
        await click(submitButton());
        await settle(
            () => !!document.querySelector('#review-seat-1-rating-error'),
            'Expected the rating error',
        );
        assert.equal(writes.length, 0, 'No review without a rating');
        await change('#review-seat-1-rating', '4');
        await change('#review-seat-1-text', 'Вовремя');
        await click(submitButton());
        await settle(() => !!document.querySelector('.review-own'), 'Expected the saved review');
        assert.deepEqual(writes, [
            { path: '/api/passenger-requests/seat-1/reviews', body: { rating: 4, text: 'Вовремя' } },
        ]);
        assert.equal(document.querySelector('.review-text')?.textContent, 'Вовремя');

        // If the review was already left from another tab, the saved one is shown instead of an error.
        reviewConflict = true;
        await mount(
            '/details.html',
            <ReviewEditor
                type="passenger"
                id="seat-1"
                state={{ canReview: true, myReview: null }}
                recipient={recipient}
            />,
        );
        await click(
            [...document.querySelectorAll('button')].find(
                (button) => button.textContent === ru.reviews.leave,
            ),
        );
        await change('#review-seat-1-rating', '2');
        await click(submitButton());
        await settle(() => document.querySelector('.review-text')?.textContent === 'Уже оценил');
    } finally {
        if (root) await act(async () => root!.unmount());
        client?.clear();
    }
}
