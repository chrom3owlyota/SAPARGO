import assert from 'node:assert/strict';
import { act, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { DateInput, dateError, lastDate } from '../src/components/DateInput';
import { Field } from '../src/components/ui';
import { LanguageProvider, translate, useLanguage } from '../src/i18n';
import { collectPublication, newDraft } from '../src/publications/draft';
import type { Account } from '../src/types';

function setNow(value: string) {
    Date.now = () => Date.parse(value);
}

function Form() {
    const { setLanguage } = useLanguage();
    const [value, setValue] = useState('');
    const [error, setError] = useState('');
    return (
        <>
            <button id="ru" onClick={() => setLanguage('ru')}>
                RU
            </button>
            <button id="ky" onClick={() => setLanguage('ky')}>
                KY
            </button>
            <Field id="trip-date" label="fields.date" error={error}>
                <DateInput
                    id="trip-date"
                    value={value}
                    error={error}
                    required
                    notPast
                    onError={setError}
                    onChange={setValue}
                />
            </Field>
        </>
    );
}

function input() {
    const element = document.getElementById('trip-date');
    assert.ok(element instanceof HTMLInputElement);
    return element;
}
async function click(element: Element | null) {
    assert.ok(element instanceof HTMLElement);
    await act(async () => element.click());
}
async function type(text: string) {
    await act(async () => {
        Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(input(), text);
        input().dispatchEvent(new Event('input', { bubbles: true }));
    });
    await act(async () => {
        input().focus();
        input().blur();
    });
}
const day = (label: string) =>
    document.querySelector<HTMLButtonElement>(`.sg-calendar button[aria-label="${label}"]`);

export async function run() {
    setNow('2026-12-04T07:00:00Z');
    assert.equal(lastDate(), '2027-06-04');
    setNow('2026-08-31T07:00:00Z');
    assert.equal(lastDate(), '2027-02-28');
    setNow('2026-10-31T19:00:00Z');
    assert.equal(lastDate(), '2027-05-01', 'Today is taken in Kyrgyzstan time');

    setNow('2026-10-31T07:00:00Z');
    assert.equal(lastDate(), '2027-04-30', '31 October allows up to 30 April');
    assert.equal(dateError('2027-04-30', true), '');
    assert.equal(dateError('2027-05-01', true), 'date_too_far');
    assert.equal(dateError('2027-02-01', true, undefined, '2027-01-01'), 'date_out_of_range');
    assert.equal(dateError('2026-10-30', true, '2026-10-31'), 'date_not_past');

    const account = {
        id: 'me',
        name: 'Я',
        email: 'a@a.kg',
        phone: null,
        language: 'ru',
        roles: ['CLIENT'],
        vehicle: null,
    } as Account;
    const tooFar = collectPublication('ride', { ...newDraft(), date: '2027-05-01', time: '10:00' }, account);
    assert.equal(tooFar.errors.date, 'date_too_far', 'Creation form blocks a date later than the limit');
    const allowed = collectPublication('ride', { ...newDraft(), date: '2027-04-30', time: '10:00' }, account);
    assert.equal(allowed.errors.date, undefined, 'The last day is allowed');

    localStorage.setItem('sapargo.language', 'ru');
    const root = createRoot(document.getElementById('root')!);
    await act(async () =>
        root.render(
            <LanguageProvider>
                <Form />
            </LanguageProvider>,
        ),
    );
    try {
        await click(document.querySelector('.sg-date__input button'));
        for (let month = 0; month < 6; month++)
            await click(document.querySelector('.sg-calendar__month button:last-child'));
        assert.equal(day('30.04.2027')!.disabled, false, 'The last day can be chosen in the calendar');
        await click(document.querySelector('.sg-calendar__month button:last-child'));
        assert.equal(day('01.05.2027')!.disabled, true, 'Later days are disabled');
        assert.equal(day('31.05.2027')!.disabled, true);
        await click(document.querySelector('.sg-calendar__month button:first-child'));
        await click(day('30.04.2027'));
        assert.equal(input().value, '30.04.2027');
        assert.equal(input().getAttribute('aria-invalid'), 'false');

        await type('01052027');
        assert.equal(input().getAttribute('aria-invalid'), 'true');
        assert.equal(
            document.getElementById('trip-date-error')?.textContent,
            translate('ru', 'fieldErrors.date_too_far'),
        );
        await click(document.getElementById('ky'));
        assert.equal(
            document.getElementById('trip-date-error')?.textContent,
            translate('ky', 'fieldErrors.date_too_far'),
        );
        assert.notEqual(translate('ky', 'fieldErrors.date_too_far'), translate('ru', 'fieldErrors.date_too_far'));

        await type('30042027');
        assert.equal(input().getAttribute('aria-invalid'), 'false', 'The last day typed by hand is accepted');
    } finally {
        await act(async () => root.unmount());
    }
}