import { useRef, useState } from 'react';
import { locales, useLanguage } from '../i18n';
import { Icon, Modal, today } from './ui';

export function validDate(value: string) {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
    const date = new Date(`${value}T12:00:00Z`);
    return Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === value;
}

export function displayDate(value: string) {
    return validDate(value) ? value.split('-').reverse().join('.') : value;
}

function readDate(value: string) {
    const text = value.trim();
    const digits = /^[\d.]+$/.test(text) ? text.replace(/\./g, '') : text;
    const trimmed = /^\d{1,8}$/.test(digits)
        ? [digits.slice(0, 2), digits.slice(2, 4), digits.slice(4)].filter(Boolean).join('.')
        : digits;
    const iso = /^\d{2}\.\d{2}\.\d{4}$/.test(trimmed) ? trimmed.split('.').reverse().join('-') : trimmed;
    return validDate(iso) ? iso : trimmed;
}

export function DateInput({
    id,
    value,
    onChange,
    withTime = false,
    shortcuts = true,
    min,
    max,
    error,
}: {
    id: string;
    value: string;
    onChange: (value: string) => void;
    withTime?: boolean;
    shortcuts?: boolean;
    min?: string;
    max?: string;
    error?: string;
}) {
    const { t, language } = useLanguage();
    const [open, setOpen] = useState(false);
    const [month, setMonth] = useState(() => `${today().slice(0, 7)}-01`);
    const button = useRef<HTMLButtonElement>(null);
    const [date, time = ''] = withTime ? value.split('T') : [value, ''];
    const invalid = !!date && !validDate(date);
    const selectDate = (next: string) => onChange(withTime ? `${next}T${time}` : next);
    const allowed = (day: string) => (!min || day >= min) && (!max || day <= max);
    function close() {
        setOpen(false);
        button.current?.focus();
    }
    function moveMonth(offset: number) {
        const current = new Date(`${month}T12:00:00Z`);
        current.setUTCMonth(current.getUTCMonth() + offset);
        setMonth(current.toISOString().slice(0, 10));
    }
    const first = new Date(`${month}T12:00:00Z`);
    const padding = (first.getUTCDay() + 6) % 7;
    const count = new Date(Date.UTC(first.getUTCFullYear(), first.getUTCMonth() + 1, 0)).getUTCDate();
    const dateLabel = t('calendar.choose');
    return (
        <div className="sg-date">
            <div className="sg-date__fields">
                <div className="sg-date__input">
                    <input
                        id={id}
                        className="sg-input"
                        type="text"
                        inputMode="numeric"
                        placeholder={t('calendar.format')}
                        autoComplete="off"
                        value={displayDate(date)}
                        aria-invalid={!!error || invalid}
                        aria-describedby={invalid ? `${id}-format-error` : error ? `${id}-error` : undefined}
                        onChange={(event) => selectDate(readDate(event.target.value))}
                    />
                    <button
                        ref={button}
                        type="button"
                        className="sg-icon-btn"
                        aria-label={dateLabel}
                        aria-haspopup="dialog"
                        aria-expanded={open}
                        onClick={() => {
                            setMonth(`${(validDate(date) ? date : min || today()).slice(0, 7)}-01`);
                            setOpen(true);
                        }}
                    >
                        <Icon name="calendar" size={20} />
                    </button>
                </div>
                {withTime && (
                    <input
                        id={`${id}-time`}
                        className="sg-input sg-date__time"
                        type="time"
                        aria-label={t('fields.time')}
                        value={time}
                        onChange={(event) => onChange(`${date}T${event.target.value}`)}
                    />
                )}
            </div>
            {invalid && (
                <p id={`${id}-format-error`} className="sg-field-error">
                    {t('calendar.invalid')}
                </p>
            )}
            {shortcuts && (
                <div className="sg-date__shortcuts">
                    {[0, 1].map((offset) => {
                        const day = new Date(`${today()}T12:00:00Z`);
                        day.setUTCDate(day.getUTCDate() + offset);
                        const next = day.toISOString().slice(0, 10);
                        return (
                            <button
                                key={offset}
                                type="button"
                                disabled={!allowed(next)}
                                aria-pressed={date === next}
                                onClick={() => selectDate(next)}
                            >
                                {t(offset ? 'date.tomorrow' : 'date.today')}
                            </button>
                        );
                    })}
                </div>
            )}
            {open && (
                <Modal title="calendar.choose" onClose={close}>
                    <div className="sg-calendar">
                        <div className="sg-calendar__month">
                            <button
                                type="button"
                                className="sg-icon-btn"
                                aria-label={t('calendar.previous')}
                                onClick={() => moveMonth(-1)}
                            >
                                <Icon name="chevron-left" />
                            </button>
                            <strong aria-live="polite">
                                {new Intl.DateTimeFormat(locales[language], {
                                    month: 'long',
                                    year: 'numeric',
                                    timeZone: 'UTC',
                                }).format(first)}
                            </strong>
                            <button
                                type="button"
                                className="sg-icon-btn"
                                aria-label={t('calendar.next')}
                                onClick={() => moveMonth(1)}
                            >
                                <Icon name="chevron-right" />
                            </button>
                        </div>
                        <div className="sg-calendar__grid">
                            {Array.from({ length: 7 }, (_, index) => (
                                <span className="sg-calendar__weekday" key={`weekday-${index}`}>
                                    {new Intl.DateTimeFormat(locales[language], {
                                        weekday: 'short',
                                        timeZone: 'UTC',
                                    }).format(new Date(Date.UTC(2026, 0, 5 + index)))}
                                </span>
                            ))}
                            {Array.from({ length: padding }, (_, index) => (
                                <span key={`empty-${index}`} />
                            ))}
                            {Array.from({ length: count }, (_, index) => {
                                const day = `${month.slice(0, 8)}${String(index + 1).padStart(2, '0')}`;
                                return (
                                    <button
                                        type="button"
                                        key={day}
                                        disabled={!allowed(day)}
                                        className={day === date ? 'is-selected' : ''}
                                        aria-label={displayDate(day)}
                                        aria-pressed={day === date}
                                        aria-current={day === today() ? 'date' : undefined}
                                        onClick={() => {
                                            selectDate(day);
                                            close();
                                        }}
                                    >
                                        {index + 1}
                                    </button>
                                );
                            })}
                        </div>
                        <button
                            className="sg-btn sg-btn--ghost"
                            type="button"
                            onClick={() => {
                                selectDate('');
                                close();
                            }}
                        >
                            {t('calendar.clear')}
                        </button>
                    </div>
                </Modal>
            )}
        </div>
    );
}
