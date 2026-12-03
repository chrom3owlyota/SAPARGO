import assert from 'node:assert/strict';
import { act, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LanguageProvider, useLanguage, translate } from '../src/i18n';
import { SessionProvider } from '../src/session';
import {
    AnimalRecipientFields,
    AnimalRecipientPanel,
    useAnimalRecipient,
} from '../src/components/AnimalRecipient';
import { Contacts } from '../src/components/Contacts';
import type { AnimalRecipient, Account } from '../src/types';
import type { PhoneCountry } from '../src/phone';

function Harness() {
    const recipient = useAnimalRecipient();
    const { setLanguage } = useLanguage();
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [body, setBody] = useState('');
    return (
        <form
            noValidate
            onSubmit={(event) => {
                event.preventDefault();
                const result = recipient.collect();
                setErrors(result.errors);
                if (!Object.keys(result.errors).length) setBody(JSON.stringify(result.body));
            }}
        >
            <AnimalRecipientFields recipient={recipient} errors={errors} setErrors={setErrors} />
            <button type="submit">Collect</button>
            <button type="button" onClick={() => setLanguage('ky')}>
                KY
            </button>
            <output>{body}</output>
        </form>
    );
}
async function settle(condition: () => boolean) {
    for (let n = 0; n < 50 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), 'Expected recipient UI state');
}
async function change(selector: string, value: string) {
    await act(async () => {
        const input = document.querySelector<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>(
            selector,
        )!;
        assert.ok(input, selector);
        const proto =
            input instanceof HTMLSelectElement
                ? HTMLSelectElement.prototype
                : input instanceof HTMLTextAreaElement
                  ? HTMLTextAreaElement.prototype
                  : HTMLInputElement.prototype;
        Object.getOwnPropertyDescriptor(proto, 'value')!.set!.call(input, value);
        input.dispatchEvent(
            new Event(input instanceof HTMLSelectElement ? 'change' : 'input', { bubbles: true }),
        );
    });
}
async function click(label: string) {
    const button = [...document.querySelectorAll<HTMLButtonElement>('button')].find(
        (value) => value.textContent?.trim() === label,
    );
    assert.ok(button, label);
    await act(async () => {
        button.click();
    });
}
export async function run(countries: PhoneCountry[]) {
    const record: AnimalRecipient = {
        type: 'OTHER',
        name: 'Recipient',
        phone: '+996755123456',
        handoverComment: 'Door 2',
        editable: true,
    };
    let stored: AnimalRecipient = { ...record };
    let fail = false;
    let submitted: any;
    let language: 'ru' | 'ky' = 'ru';
    let panelReads = 0;
    globalThis.fetch = async (input, options) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/phone-countries') return Response.json(countries);
        if (url.pathname === '/api/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' });
        if (url.pathname.endsWith('/recipient')) {
            if (options?.method === 'PATCH') {
                submitted = JSON.parse(String(options.body));
                if (fail)
                    return new Response(
                        JSON.stringify({
                            code: 'validation_failed',
                            fieldErrors: { 'recipient.phone': 'invalid_phone' },
                        }),
                        { status: 400 },
                    );
                stored = { ...submitted.recipient, phone: submitted.recipient.phone, editable: true };
            } else panelReads++;
            return Response.json(stored);
        }
        if (url.pathname.endsWith('/contacts'))
            return Response.json({
                client: { id: 'sender', name: 'Sender', phone: '+996700000001' },
                driver: { id: 'driver', name: 'Driver', phone: '+996700000002' },
                licensePlate: 'TEST',
                recipient: stored,
            });
        throw Error(`Unexpected request: ${url}`);
    };
    const root = createRoot(document.querySelector('#root')!);
    const clients: QueryClient[] = [];
    let renderKey = 0;
    async function mount(content: 'form' | 'panel' | 'contacts', viewer = 'sender') {
        const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
        clients.push(client);
        client.setQueryData<Account>(['account'], {
            id: viewer,
            name: 'Account',
            email: 'test@example.com',
            phone: '+996700000001',
            roles: ['CLIENT'],
            language,
            vehicle: null,
        });
        localStorage.setItem('sapargo.language', language);
        await act(async () => {
            root.render(
                <QueryClientProvider key={++renderKey} client={client}>
                    <LanguageProvider>
                        <SessionProvider>
                            {content === 'form' ? (
                                <Harness />
                            ) : content === 'panel' ? (
                                <AnimalRecipientPanel id="test" />
                            ) : (
                                <Contacts path="/api/cargo-offers/test/contacts" />
                            )}
                        </SessionProvider>
                    </LanguageProvider>
                </QueryClientProvider>,
            );
        });
        return client;
    }
    await mount('form');
    assert.equal(document.querySelector('[name="recipient.name"]'), null);
    await click('Collect');
    assert.equal(JSON.parse(document.querySelector('output')!.textContent!).type, 'SENDER');
    await click(document.querySelector('[role="combobox"]')!.textContent!);
    await click('Другой человек');
    await settle(() => !document.querySelector<HTMLSelectElement>('.phone-input__country')!.disabled);
    await click('Collect');
    assert.ok(document.querySelectorAll('.sg-field-error').length >= 2);
    await change('[name="recipient.name"]', ' New recipient ');
    assert.ok(
        document.querySelector('.sg-field-error'),
        'The phone error must remain until the phone is edited',
    );
    await change('[name="recipient.phone"]', '755123456');
    assert.ok(
        !document.querySelector('.sg-field-error'),
        'Corrected fields should clear their errors immediately',
    );
    await change('[name="recipient.handoverComment"]', ' Gate 3 ');
    await click('Collect');
    assert.deepEqual(JSON.parse(document.querySelector('output')!.textContent!), {
        type: 'OTHER',
        name: 'New recipient',
        phone: '+996755123456',
        phoneCountry: 'KG',
        handoverComment: 'Gate 3',
    });
    for (const name of ['Айгүл', 'Анна-Мария', 'Анна‑Мария', 'O’Connor', "O'Connor", 'А'.repeat(100)]) {
        await change('[name="recipient.name"]', ' ' + name + ' ');
        await click('Collect');
        assert.equal(JSON.parse(document.querySelector('output')!.textContent!).name, name);
        assert.equal(document.querySelector('.sg-field-error'), null);
    }
    const lastValidBody = document.querySelector('output')!.textContent;
    for (const name of ['', '   ', 'Айгүл2', 'Анна@Мария', 'O’']) {
        await change('[name="recipient.name"]', name);
        await click('Collect');
        assert.equal(document.querySelector('output')!.textContent, lastValidBody);
        const field = document.querySelector('[name="recipient.name"]')!;
        assert.equal(field.getAttribute('aria-invalid'), 'true');
        assert.match(
            field.parentElement?.querySelector('.sg-field-error')?.textContent ?? '',
            name.trim() ? /Введите имя буквами/ : /Укажите имя получателя/,
        );
    }
    await click('KY');
    assert.match(document.querySelector('.has-error .sg-field-error')!.textContent!, /Атын тамгалар менен/);
    await click(document.querySelector('[role="combobox"]')!.textContent!);
    await click(translate('ky', 'animalRecipient.senderOption'));
    await click('Collect');
    assert.equal(JSON.parse(document.querySelector('output')!.textContent!).name, null);
    assert.equal(JSON.parse(document.querySelector('output')!.textContent!).phone, null);
    assert.ok(document.body.textContent!.includes('Жаныбарды алуучу'));
    language = 'ru';
    await mount('panel');
    await settle(() => document.body.textContent!.includes('Recipient'));
    assert.ok(panelReads > 0);
    await click('Изменить получателя');
    await settle(() => !!document.querySelector('[name="recipient.name"]'));
    await change('[name="recipient.name"]', 'Changed recipient');
    await change('[name="recipient.phone"]', '755999888');
    fail = true;
    await click('Сохранить получателя');
    await settle(() => !!document.querySelector('.sg-field-error'));
    assert.equal(
        document.querySelector<HTMLInputElement>('[name="recipient.name"]')!.value,
        'Changed recipient',
    );
    assert.equal(document.querySelector<HTMLInputElement>('[name="recipient.phone"]')!.value, '755 999 888');
    assert.equal(document.querySelector<HTMLSelectElement>('.phone-input__country')!.value, 'KG');
    assert.equal(submitted.recipient.phone, '+996755999888');
    fail = false;
    await change('[name="recipient.phone"]', '+37477123456');
    assert.ok(!document.querySelector('.sg-field-error'), 'Editing the phone clears its server-side error');
    assert.ok(
        !document.querySelector('.sg-form-alert'),
        'Resolved field errors should also clear the form alert',
    );
    await click('Сохранить получателя');
    await settle(() => document.body.textContent!.includes('Данные получателя сохранены.'));
    assert.ok(document.body.textContent!.includes('Changed recipient'));
    stored = { ...record, editable: false };
    await mount('panel');
    await settle(() => document.body.textContent!.includes('Данные получателя зафиксированы.'));
    assert.equal(
        [...document.querySelectorAll('button')].some((b) => b.textContent === 'Изменить получателя'),
        false,
    );
    stored = { type: null, name: null, phone: null, handoverComment: null, editable: true };
    await mount('panel');
    await settle(() => document.body.textContent!.includes('Получатель не указан'));
    await click('Изменить получателя');
    assert.ok(document.querySelector('form'));
    stored = { ...record, type: 'SENDER', editable: false };
    await mount('contacts', 'driver');
    await click('Показать контакты');
    await settle(() => document.body.textContent!.includes('Recipient'));
    assert.ok(document.body.textContent!.includes('Отправитель'));
    assert.equal(document.body.textContent!.includes('Я — отправитель'), false);
    assert.ok(document.querySelector('a[href="tel:+996755123456"]'));
    for (const lang of ['ru', 'ky'] as const)
        for (const key of [
            'title',
            'who',
            'sender',
            'senderOption',
            'other',
            'name',
            'phone',
            'comment',
            'editHint',
            'unspecified',
            'locked',
            'edit',
            'save',
            'saved',
            'senderContact',
        ])
            assert.notEqual(translate(lang, `animalRecipient.${key}`), `animalRecipient.${key}`);
    await act(async () => {
        root.unmount();
    });
    clients.forEach((client) => client.clear());
}
