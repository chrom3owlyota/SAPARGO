import assert from 'node:assert/strict';
import { act, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { DateInput, dateError } from '../src/components/DateInput';
import { Field } from '../src/components/ui';
import { AdminDate } from '../src/admin/AdminDate';
import { DateFilter } from '../src/admin/DateFilter';
import { LanguageProvider, useLanguage, translate } from '../src/i18n';

const periods: string[][] = [];
function PublicDate({
    id,
    required = false,
    withTime = false,
}: {
    id: string;
    required?: boolean;
    withTime?: boolean;
}) {
    const [value, setValue] = useState(withTime ? '2096-02-29T12:00' : '');
    const [error, setError] = useState('');
    const [submitted, setSubmitted] = useState('');
    return (
        <form
            id={`${id}-form`}
            noValidate
            onSubmit={(event) => {
                event.preventDefault();
                const problem = dateError(withTime ? value.split('T')[0] : value, required);
                setError(problem);
                if (!problem) setSubmitted(value);
            }}
        >
            <Field id={id} label="fields.date" error={error}>
                <DateInput
                    id={id}
                    value={value}
                    error={error}
                    required={required}
                    withTime={withTime}
                    shortcuts={false}
                    onError={setError}
                    onChange={setValue}
                />
            </Field>
            <output id={`${id}-value`}>{value}</output>
            <output id={`${id}-submitted`}>{submitted}</output>
        </form>
    );
}
function Inputs() {
    const { t, setLanguage } = useLanguage();
    const [admin, setAdmin] = useState('');
    const [period, setPeriod] = useState(['2096-02-28', '2096-03-01']);
    return (
        <>
            <button id="ru" onClick={() => setLanguage('ru')}>
                RU
            </button>
            <button id="ky" onClick={() => setLanguage('ky')}>
                KY
            </button>
            <PublicDate id="public" />
            <PublicDate id="required" required />
            <PublicDate id="with-time" withTime />
            <AdminDate id="admin" label={t('fields.date')} value={admin} onChange={setAdmin} />
            <output id="admin-value">{admin}</output>
            <DateFilter
                label={t('statistics.period')}
                start={period[0]}
                end={period[1]}
                onChange={(start, end) => {
                    periods.push([start, end]);
                    setPeriod([start, end]);
                }}
            />
        </>
    );
}
function input(id: string) {
    const element = document.getElementById(id);
    assert.ok(element instanceof HTMLInputElement, id);
    return element;
}
async function click(selector: string) {
    const element = document.querySelector<HTMLElement>(selector);
    assert.ok(element, selector);
    await act(async () => element.click());
}
async function change(id: string, text: string) {
    await act(async () => {
        const element = input(id);
        Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(element, text);
        element.dispatchEvent(new Event('input', { bubbles: true }));
    });
}
async function blur(id: string) {
    await act(async () => {
        input(id).focus();
        input(id).blur();
    });
}
async function submit(id: string) {
    await act(async () => {
        document
            .getElementById(`${id}-form`)!
            .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    });
}

export async function run() {
    Date.now = () => Date.parse('2096-06-01T06:00:00Z');
    localStorage.setItem('sapargo.language', 'ru');
    const root = createRoot(document.getElementById('root')!);
    await act(async () =>
        root.render(
            <LanguageProvider>
                <Inputs />
            </LanguageProvider>,
        ),
    );
    try {
        for (const [language, hint] of [
            ['ru', 'День, месяц, год'],
            ['ky', 'Күн, ай, жыл'],
        ] as const) {
            await click(`#${language}`);
            for (const id of ['public', 'admin']) {
                await change(id, '');
                assert.equal(input(id).placeholder, hint);
                assert.equal(
                    input(id).parentElement!.querySelector('.sg-date__placeholder')?.textContent,
                    hint,
                );
                for (const partial of ['2', '25', '25.', '25.1', '25.11.']) {
                    await change(id, partial);
                    assert.equal(input(id).value, partial, 'Incomplete text and separators stay editable');
                    assert.equal(input(id).getAttribute('aria-invalid'), 'false');
                    assert.equal(input(id).parentElement!.querySelector('.sg-date__placeholder'), null);
                }
                await blur(id);
                assert.equal(input(id).getAttribute('aria-invalid'), 'true');
                const error = () => document.getElementById(`${id}-error`)?.textContent;
                assert.equal(
                    error(),
                    translate(language, id === 'admin' ? 'calendar.invalid' : 'fieldErrors.invalid_date'),
                );
                assert.match(error()!, /25\.11\.2026/);
                await click(language === 'ru' ? '#ky' : '#ru');
                const next = language === 'ru' ? 'ky' : 'ru';
                assert.equal(input(id).placeholder, translate(next, 'calendar.format'));
                assert.equal(
                    error(),
                    translate(next, id === 'admin' ? 'calendar.invalid' : 'fieldErrors.invalid_date'),
                );
                await click(`#${language}`);
                for (const bad of ['29.02.2099', '31.04.2096', '31.13.2096', '2..9022096', '2096/02/29']) {
                    await change(id, bad);
                    assert.equal(
                        input(id).getAttribute('aria-invalid'),
                        'false',
                        'Editing clears the stale error',
                    );
                    await blur(id);
                    assert.equal(input(id).getAttribute('aria-invalid'), 'true');
                }
                await change(id, '29022096');
                assert.equal(input(id).value, '29.02.2096');
                assert.equal(document.getElementById(`${id}-value`)?.textContent, '2096-02-29');
                await blur(id);
                assert.equal(input(id).getAttribute('aria-invalid'), 'false');
                await change(id, '29.02.2096');
                assert.equal(input(id).value, '29.02.2096', 'A pasted date keeps numeric formatting');
                await change(id, '');
                await blur(id);
                assert.equal(
                    input(id).getAttribute('aria-invalid'),
                    'false',
                    'An optional date can be cleared',
                );
            }
        }
        await submit('required');
        assert.equal(input('required').getAttribute('aria-invalid'), 'true');
        await change('required', '31.02.2096');
        await submit('required');
        assert.equal(document.getElementById('required-submitted')?.textContent, '');
        await change('required', '25.11.2096');
        await submit('required');
        assert.equal(document.getElementById('required-submitted')?.textContent, '2096-11-25');
        assert.equal(input('required').value, '25.11.2096');

        await change('with-time', '25112096');
        assert.equal(
            document.getElementById('with-time-value')?.textContent,
            '2096-11-25T12:00',
            'Date edits keep the selected time',
        );
        await click('#public + .sg-date__placeholder + button');
        const day = document.querySelector<HTMLButtonElement>('.sg-calendar__grid button:not(:disabled)')!;
        const label = day.getAttribute('aria-label');
        await act(async () => day.click());
        assert.equal(input('public').value, label);
        assert.equal(document.querySelector('.sg-calendar'), null);

        const panel = document.querySelector<HTMLElement>('.aw-date-control .aw-calendar')!;
        await act(async () => {
            const event = new Event('toggle');
            Object.defineProperty(event, 'newState', { value: 'open' });
            panel.dispatchEvent(event);
        });
        const adminDay = panel.querySelector<HTMLButtonElement>('.sg-calendar__grid button:not(:disabled)')!;
        const adminLabel = adminDay.getAttribute('aria-label');
        await act(async () => adminDay.click());
        assert.equal(input('admin').value, adminLabel);

        const [start, end] = [...document.querySelectorAll<HTMLInputElement>('.aw-dates input')];
        assert.ok(start && end);
        await change(start.id, '2');
        assert.equal(periods.length, 0, 'An incomplete date does not apply the period');
        await change(start.id, '31.02.2096');
        await blur(start.id);
        assert.equal(periods.length, 0, 'An impossible date does not apply the period');
        await change(start.id, '02.03.2096');
        await blur(start.id);
        assert.equal(start.getAttribute('aria-invalid'), 'true');
        assert.equal(periods.length, 0, 'A reversed period does not apply');
        await change(start.id, '29.02.2096');
        assert.deepEqual(periods.at(-1), ['2096-02-29', '2096-03-01']);
        await change(end.id, '');
        assert.deepEqual(periods.at(-1), ['2096-02-29', '']);
        await click('#ru');
        assert.equal(end.placeholder, 'День, месяц, год');
        await click('#ky');
        assert.equal(end.placeholder, 'Күн, ай, жыл');
    } finally {
        await act(async () => root.unmount());
    }
}
