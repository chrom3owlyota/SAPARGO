import assert from 'node:assert/strict';
import { act, type ReactNode } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { LayoutProvider } from '../src/layout';
import { SessionProvider } from '../src/session';
import { Conversation } from '../src/chat/Conversation';
import { AutoReply } from '../src/chat/AutoReply';
import type { ChatMessage } from '../src/chat/types';

const path = '/api/chats/PASSENGER/9a53207c-100e-5684-9643-d84ca34114fb';
const date = new Date().toISOString();
function message(
    id: number,
    text: string,
    mine: boolean,
    clientMessageId: string | null = null,
): ChatMessage {
    return {
        id,
        text,
        mine,
        clientMessageId,
        createdAt: date,
        automatic: false,
        senderId: mine ? 'client' : 'driver',
        senderRole: mine ? 'CUSTOMER' : 'DRIVER',
    };
}
async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `The expected UI state did not appear: ${document.body.textContent}`);
}
async function type(selector: string, value: string) {
    const input = document.querySelector<HTMLTextAreaElement>(selector)!;
    await act(async () => {
        Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!.call(input, value);
        input.dispatchEvent(new Event('input', { bubbles: true }));
    });
}
export async function run() {
    let messages = [message(9, 'Начало разговора', false)];
    const after: number[] = [];
    let settings = { enabled: false, text: '' };
    let settingsGate: Promise<void> | undefined;
    const settingsWrites: (typeof settings)[] = [];
    let failSend = false;
    let responseGate: Promise<void> | undefined;
    let readAttempts = 0;
    const sentIds: string[] = [];
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        const method = options?.method || 'GET';
        let data: unknown;
        if (url.pathname === '/api/csrf') data = { headerName: 'X-CSRF-TOKEN', token: 'test' };
        else if (url.pathname === '/api/photos') data = [];
        else if (url.pathname === '/api/chats/auto-reply') {
            if (method === 'PUT') {
                const next = JSON.parse(String(options?.body));
                settingsWrites.push(next);
                if (settingsGate) await settingsGate;
                settings = next;
            }
            data = settings;
        } else if (url.pathname === path)
            data = {
                orderType: 'PASSENGER',
                orderStatus: 'CONFIRMED',
                canSend: true,
                myRole: 'CUSTOMER',
                interlocutor: { id: 'driver', name: 'Водитель' },
                conditions: null,
                link: null,
            };
        else if (url.pathname === `${path}/read`) {
            readAttempts++;
            if (readAttempts === 1) throw new TypeError('Connection lost');
            data = {};
        } else if (url.pathname === `${path}/messages` && method === 'POST') {
            const body = JSON.parse(String(options?.body));
            sentIds.push(body.clientMessageId);
            data = messages.find((item) => item.clientMessageId === body.clientMessageId);
            if (!data) {
                const last = messages.at(-1)?.id || 0;
                const own = message(last + 2, body.text, true, body.clientMessageId);
                messages.push(message(last + 1, 'Ответ перед отправкой', false), own);
                data = own;
            }
            if (failSend) {
                failSend = false;
                throw new TypeError('Connection lost');
            }
            if (responseGate) await responseGate;
        } else if (url.pathname === `${path}/messages`) {
            const cursor = Number(url.searchParams.get('after') || 0);
            if (url.searchParams.has('after')) after.push(cursor);
            data = { items: messages.filter((item) => item.id > cursor), hasMore: false };
        } else throw new Error(`Unexpected request: ${method} ${url}`);
        return Response.json(data);
    };
    const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
    client.setQueryData(['account'], { id: 'client', name: 'Клиент', language: 'ru', roles: ['CLIENT'] });
    const root = createRoot(document.getElementById('root')!);
    async function render(content: ReactNode) {
        await act(async () =>
            root.render(
                <QueryClientProvider client={client}>
                    <MemoryRouter>
                        <LanguageProvider>
                            <SessionProvider>
                                <LayoutProvider>{content}</LayoutProvider>
                            </SessionProvider>
                        </LanguageProvider>
                    </MemoryRouter>
                </QueryClientProvider>,
            ),
        );
    }
    try {
        await render(<Conversation type="PASSENGER" id="9a53207c-100e-5684-9643-d84ca34114fb" />);
        await settle(
            () =>
                !!document.querySelector<HTMLTextAreaElement>('#chat-input') &&
                !document.querySelector<HTMLTextAreaElement>('#chat-input')!.disabled,
        );
        await settle(() => readAttempts === 1);
        await act(async () => window.dispatchEvent(new Event('online')));
        await settle(() => readAttempts === 2);
        await act(async () =>
            document.querySelector<HTMLButtonElement>('.chat-quick-replies button')!.click(),
        );
        assert.equal(document.querySelector<HTMLTextAreaElement>('#chat-input')!.value, 'Здравствуйте!');
        assert.equal(sentIds.length, 0, 'Quick replies prepare a draft without sending it');
        let releaseSend!: () => void;
        responseGate = new Promise<void>((resolve) => {
            releaseSend = resolve;
        });
        after.length = 0;
        await type('#chat-input', 'Мой ответ');
        await act(async () =>
            document
                .querySelector('.chat-composer')!
                .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })),
        );
        await settle(() => !!document.querySelector('.chat-message--pending time'));
        const pendingTime = document.querySelector('.chat-message--pending time')!.textContent;
        assert.match(
            pendingTime || '',
            /^\d{2}:\d{2}$/,
            'A pending bubble must reserve the same short time label as a sent bubble',
        );
        assert.ok(
            !document
                .querySelector('.chat-message--pending .chat-bubble')!
                .textContent!.includes('Отправляется'),
            'The status must not widen the bubble',
        );
        const daysBeforeAck = document.querySelectorAll('.chat-day').length;
        await act(async () => releaseSend());
        responseGate = undefined;
        await settle(() => after.length > 0);
        assert.equal(after[0], 9, 'Sending must not skip incoming messages before its acknowledgement');
        await settle(() => document.body.textContent!.includes('Ответ перед отправкой'));
        assert.equal(document.querySelectorAll('.chat-message').length, 3);
        assert.equal(document.querySelector('.chat-message--mine time')!.textContent, pendingTime);
        assert.equal(
            document.querySelectorAll('.chat-day').length,
            daysBeforeAck,
            'Acknowledging a message must not insert a date row',
        );

        failSend = true;
        await type('#chat-input', 'Повтор после сбоя');
        await act(async () =>
            document
                .querySelector('.chat-composer')!
                .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })),
        );
        await settle(() => !!document.querySelector('.chat-message.is-failed'));
        await act(async () =>
            document.querySelector<HTMLButtonElement>('.chat-bubble__actions button')!.click(),
        );
        await settle(() => !document.querySelector('.chat-message.is-failed'));
        assert.equal(sentIds[1], sentIds[2], 'Retry must reuse the message identifier');
        assert.equal(messages.filter((item) => item.text === 'Повтор после сбоя').length, 1);

        messages = [];
        await render(<Conversation key="empty" type="PASSENGER" id="9a53207c-100e-5684-9643-d84ca34114fb" />);
        await settle(
            () =>
                !!document.querySelector<HTMLTextAreaElement>('#chat-input') &&
                !document.querySelector<HTMLTextAreaElement>('#chat-input')!.disabled,
        );
        responseGate = new Promise<void>((resolve) => {
            releaseSend = resolve;
        });
        await type('#chat-input', 'Первое сообщение');
        await act(async () =>
            document
                .querySelector('.chat-composer')!
                .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })),
        );
        await settle(() => !!document.querySelector('.chat-message--pending'));
        assert.equal(
            document.querySelectorAll('.chat-day').length,
            1,
            'The first pending message must already have its date separator',
        );
        await act(async () => releaseSend());
        responseGate = undefined;
        await settle(() => !document.querySelector('.chat-message--pending'));
        assert.equal(
            document.querySelectorAll('.chat-day').length,
            1,
            'The first acknowledgement must not insert another date separator',
        );

        await render(<AutoReply />);
        const replySwitch = document.querySelector<HTMLButtonElement>('.chat-auto-reply__switch')!;
        const saveReply = () =>
            act(async () =>
                document
                    .querySelector('form')!
                    .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })),
            );
        await settle(() => !replySwitch.disabled);
        await act(async () => replySwitch.click());
        await settle(() => !!document.querySelector('#auto-reply-text'));
        assert.equal(replySwitch.getAttribute('aria-checked'), 'false');
        assert.equal(settingsWrites.length, 0);
        assert.equal(document.querySelectorAll('.chat-auto-reply [role="switch"]').length, 1);
        assert.equal(document.querySelector('.chat-auto-reply__form input[type="checkbox"]'), null);
        await type('#auto-reply-text', 'Скоро отвечу');
        await saveReply();
        await settle(() => !!document.querySelector('.chat-auto-reply__saved'));
        assert.deepEqual(settings, { enabled: false, text: 'Скоро отвечу' });
        await type('#auto-reply-text', 'Незаконченный текст');
        await act(async () => {
            await client.invalidateQueries({ queryKey: ['chat-auto-reply'] });
        });
        assert.equal(
            document.querySelector<HTMLTextAreaElement>('#auto-reply-text')!.value,
            'Незаконченный текст',
        );
        await act(async () => replySwitch.click());
        await settle(() => settings.enabled && replySwitch.getAttribute('aria-checked') === 'true');
        assert.equal(settings.text, 'Скоро отвечу', 'The switch must save the configured reply');
        assert.equal(
            document.querySelector<HTMLTextAreaElement>('#auto-reply-text')!.value,
            'Незаконченный текст',
        );
        await type('#auto-reply-text', '');
        await saveReply();
        assert.ok(document.querySelector('#auto-reply-text-error'));
        assert.equal(settingsWrites.length, 2);
        await type('#auto-reply-text', 'Готов ответить');
        let releaseSettings!: () => void;
        settingsGate = new Promise((resolve) => {
            releaseSettings = resolve;
        });
        await saveReply();
        await settle(() => settingsWrites.length === 3);
        assert.ok(replySwitch.disabled);
        await act(async () => replySwitch.click());
        assert.equal(settingsWrites.length, 3);
        await act(async () => releaseSettings());
        settingsGate = undefined;
        await settle(() => !replySwitch.disabled && !!document.querySelector('.chat-auto-reply__saved'));
        assert.deepEqual(settings, { enabled: true, text: 'Готов ответить' });
        await type('#auto-reply-text', 'Финальный');
        let releaseDraft!: () => void;
        settingsGate = new Promise((resolve) => {
            releaseDraft = resolve;
        });
        await saveReply();
        await settle(() => settingsWrites.length === 4);
        await type('#auto-reply-text', 'Финальный текст');
        await act(async () => releaseDraft());
        settingsGate = undefined;
        await settle(() => !replySwitch.disabled);
        assert.equal(
            document.querySelector<HTMLTextAreaElement>('#auto-reply-text')!.value,
            'Финальный текст',
            'Text typed while saving must stay in the field',
        );
        assert.equal(
            document.querySelector('.chat-auto-reply__saved'),
            null,
            'The acknowledgement applies to the submitted text, not the draft',
        );
        assert.equal(settings.text, 'Финальный');
        await act(async () => replySwitch.click());
        await settle(() => !settings.enabled && replySwitch.getAttribute('aria-checked') === 'false');
        assert.equal(settings.text, 'Финальный');
        await act(async () =>
            document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true })),
        );
        await settle(() => !document.querySelector('details')!.open);
        await act(async () => document.querySelector('summary')!.click());
        await settle(() => !!document.querySelector('.chat-auto-reply__panel'));
        await act(async () => document.body.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true })));
        await settle(() => !document.querySelector('details')!.open);
    } finally {
        await act(async () => root.unmount());
        client.clear();
    }
}
