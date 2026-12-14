import { useRef, useState, type MouseEvent } from 'react';
import { calendarMonth, calendarWeekday, useLanguage } from '../i18n';
import { FieldFeedback, Icon, Modal, today } from './ui';

const QUICK_TIMES = ['06:00', '08:00', '10:00', '12:00', '14:00', '16:00', '18:00', '20:00'];
const QUICK_DAYS = 5;

export function validDate(value: string) {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
    const date = new Date(`${value}T12:00:00Z`);
    return Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === value;
}

export function displayDate(value: string) {
    return validDate(value) ? value.split('-').reverse().join('.') : value;
}

export function bishkekNow() {
    return new Date(Date.now() + 6 * 60 * 60 * 1000).toISOString().slice(11, 16);
}

export function addDays(value: string, offset: number) {
    const day = new Date(`${value}T12:00:00Z`);
    day.setUTCDate(day.getUTCDate() + offset);
    return day.toISOString().slice(0, 10);
}

export function lastDate() {
    const [year, month, day] = today().split('-').map(Number);
    const target = new Date(Date.UTC(year, month - 1 + 6, 1, 12));
    const days = new Date(Date.UTC(target.getUTCFullYear(), target.getUTCMonth() + 1, 0, 12)).getUTCDate();
    target.setUTCDate(Math.min(day, days));
    return target.toISOString().slice(0, 10);
}

export function readDate(value: string) {
    const text = value.trim();
    const digits = /^[\d.]+$/.test(text) ? text.replace(/\./g, '') : text;
    const trimmed = /^\d{1,8}$/.test(digits)
        ? [digits.slice(0, 2), digits.slice(2, 4), digits.slice(4)].filter(Boolean).join('.')
        : digits;
    const iso = /^\d{2}\.\d{2}\.\d{4}$/.test(trimmed) ? trimmed.split('.').reverse().join('-') : trimmed;
    return validDate(iso) ? iso : trimmed;
}

// Keep incomplete text intact so editing a separator or a digit does not move the caret.
export function manualDate(text: string) {
    const value = text.trim();
    return /^(?:\d{8}|\d{2}\.\d{2}\.\d{4})$/.test(value) ? readDate(value) : value;
}

export function dateError(date: string, required: boolean, min?: string, max?: string) {
    if (!date) return required ? 'required' : '';
    if (!validDate(date)) return 'invalid_date';
    if (min && date < min) return min === today() ? 'date_not_past' : 'date_out_of_range';
    if (date > lastDate()) return 'date_too_far';
    return max && date > max ? 'date_out_of_range' : '';
}

export function TimeInput({
    id,
    value,
    onChange,
    date,
    notPast = false,
    label,
    error,
    compact = false,
    optional = false,
}: {
    id: string;
    value: string;
    onChange: (value: string) => void;
    date: string;
    label?: string;
    notPast?: boolean;
    error?: string;
    compact?: boolean;
    optional?: boolean;
}) {
    const { t } = useLanguage();
    const [customTime, setCustomTime] = useState(false);
    const ready = validDate(date);
    const allowed = (next: string) =>
        !notPast || (ready && (date > today() || (date === today() && next > bishkekNow())));
    const past = !!value && ready && !allowed(value);
    return (
        <div className={`sg-time${compact ? ' sg-time--compact' : ''}`}>
            <div className="sg-date__clock" hidden={compact && !customTime}>
                <input
                    id={compact ? `${id}-manual` : id}
                    className="sg-input sg-date__time"
                    type="time"
                    step={300}
                    disabled={notPast && !ready}
                    aria-label={label}
                    aria-invalid={!!error || past}
                    aria-describedby={past ? `${id}-past` : error ? `${id}-error` : undefined}
                    value={value}
                    onChange={(event) => onChange(event.target.value)}
                />
            </div>
            <div
                className="sg-date__shortcuts sg-date__times"
                role="group"
                aria-label={t('calendar.quickTimes')}
            >
                {optional && (
                    <button type="button" aria-pressed={!value} onClick={() => onChange('')}>
                        {t('creationUi.anyTime')}
                    </button>
                )}
                {QUICK_TIMES.map((time) => (
                    <button
                        key={time}
                        type="button"
                        disabled={(notPast && !ready) || !allowed(time)}
                        aria-pressed={value === time}
                        onClick={() => onChange(time)}
                    >
                        {time}
                    </button>
                ))}
                {compact && (
                    <button
                        type="button"
                        id={id}
                        aria-label={t('creationUi.otherTime')}
                        aria-expanded={customTime}
                        disabled={notPast && !ready}
                        aria-pressed={!!value && !QUICK_TIMES.includes(value)}
                        onClick={() => setCustomTime((previous) => !previous)}
                    >
                        {value && !QUICK_TIMES.includes(value) ? value : t('creationUi.otherTime')}
                    </button>
                )}
            </div>
            {notPast && (
                <FieldFeedback messages={[t('calendar.pastTime'), t('calendar.dateFirst')]}>
                    {past && (
                        <p id={`${id}-past`} className="sg-field-error" role="alert">
                            {t('calendar.pastTime')}
                        </p>
                    )}
                    {!ready && <p className="sg-hint">{t('calendar.dateFirst')}</p>}
                </FieldFeedback>
            )}
        </div>
    );
}

export function DateInput({
    id,
    value,
    onChange,
    required = false,
    onError,
    withTime = false,
    shortcuts = true,
    notPast = false,
    min,
    max,
    error,
    compactOnMobile = false,
    compact = false,
}: {
    id: string;
    value: string;
    onChange: (value: string) => void;
    required?: boolean;
    onError: (error: string) => void;
    withTime?: boolean;
    shortcuts?: boolean;
    notPast?: boolean;
    min?: string;
    max?: string;
    error?: string;
    compactOnMobile?: boolean;
    compact?: boolean;
}) {
    const { t, language } = useLanguage();
    const [open, setOpen] = useState(false);
    const [month, setMonth] = useState(() => `${today().slice(0, 7)}-01`);
    const button = useRef<HTMLButtonElement>(null);
    const returnFocus = useRef<HTMLButtonElement | null>(null);
    const separator = withTime ? value.lastIndexOf('T') : -1;
    const date = separator < 0 ? value : value.slice(0, separator);
    const time = separator < 0 ? '' : value.slice(separator + 1);
    const lowest = notPast ? [min || '', today()].sort((a, b) => a.localeCompare(b)).at(-1)! : min;
    const highest = [max || lastDate(), lastDate()].sort((a, b) => a.localeCompare(b))[0];
    const allowed = (day: string) => (!lowest || day >= lowest) && day <= highest;
    function changeValue(day: string, clock: string) {
        if (error) onError('');
        onChange(withTime && (day || clock) ? `${day}T${clock}` : day);
    }
    const selectDate = (next: string) => changeValue(next, time);
    const selectTime = (next: string) => changeValue(date, next);
    function close() {
        setOpen(false);
        (returnFocus.current || button.current)?.focus();
    }
    function openCalendar(event: MouseEvent<HTMLButtonElement>) {
        returnFocus.current = event.currentTarget;
        setMonth(`${(validDate(date) ? date : lowest || today()).slice(0, 7)}-01`);
        setOpen(true);
    }
    function dayLabel(day: string, offset: number) {
        if (offset === 0) return t('date.today');
        if (offset === 1) return t('date.tomorrow');
        const parsed = new Date(`${day}T12:00:00Z`);
        return `${calendarWeekday((parsed.getUTCDay() + 6) % 7, language)}, ${parsed.getUTCDate()}`;
    }
    return (
        <div className={`sg-date${compact ? ' sg-date--compact' : ''}`}>
            <div className="sg-date__fields" hidden={compact}>
                <div className="sg-date__input">
                    <input
                        id={compact ? `${id}-manual` : id}
                        className="sg-input"
                        type="text"
                        inputMode="numeric"
                        placeholder={t('calendar.format')}
                        autoComplete="off"
                        value={displayDate(date)}
                        aria-required={required}
                        aria-invalid={!!error}
                        aria-describedby={error ? `${id}-error` : undefined}
                        onChange={(event) => selectDate(manualDate(event.target.value))}
                        onBlur={() => {
                            const problem = dateError(date, required, lowest, max);
                            if (problem) onError(problem);
                        }}
                    />
                    {!date && (
                        <span className="sg-date__placeholder" aria-hidden="true">
                            {t('calendar.format')}
                        </span>
                    )}
                    <button
                        ref={button}
                        type="button"
                        className="sg-icon-btn"
                        aria-label={t('calendar.choose')}
                        aria-haspopup="dialog"
                        aria-expanded={open}
                        onClick={openCalendar}
                    >
                        <Icon name="calendar" size={20} />
                    </button>
                </div>
            </div>
            {shortcuts && (
                <div className="sg-date__shortcuts" role="group" aria-label={t('calendar.quickDays')}>
                    {Array.from({ length: QUICK_DAYS }, (_, offset) => {
                        const next = addDays(today(), offset);
                        return (
                            <button
                                key={next}
                                type="button"
                                disabled={!allowed(next)}
                                aria-pressed={date === next}
                                onClick={() => selectDate(next)}
                            >
                                {dayLabel(next, offset)}
                            </button>
                        );
                    })}
                    {(compactOnMobile || compact) && (
                        <button
                            type="button"
                            id={compact ? id : `${id}-picker`}
                            className={compact ? 'creation-date-more' : 'search-date-more'}
                            aria-label={t(compact ? 'creationUi.otherDate' : 'calendar.choose')}
                            aria-haspopup="dialog"
                            aria-expanded={open}
                            aria-invalid={!!error}
                            aria-describedby={error ? `${id}-error` : undefined}
                            onClick={openCalendar}
                        >
                            <Icon name="calendar" size={18} />
                            {validDate(date) && (date < today() || date > addDays(today(), QUICK_DAYS - 1))
                                ? displayDate(date)
                                : t(compact ? 'creationUi.otherDate' : 'search.design.anotherDate')}
                        </button>
                    )}
                </div>
            )}
            {withTime && (
                <TimeInput
                    id={`${id}-time`}
                    value={time}
                    date={date}
                    notPast={notPast}
                    label={t('fields.time')}
                    onChange={selectTime}
                />
            )}
            {open && (
                <Modal title="calendar.choose" onClose={close}>
                    <CalendarGrid
                        date={date}
                        initialMonth={month}
                        allowed={allowed}
                        onSelect={(day) => {
                            selectDate(day);
                            close();
                        }}
                    />
                </Modal>
            )}
        </div>
    );
}

export function CalendarGrid({
    date,
    initialMonth,
    allowed,
    onSelect,
}: {
    date: string;
    initialMonth: string;
    allowed: (day: string) => boolean;
    onSelect: (day: string) => void;
}) {
    const { t, language } = useLanguage();
    const [month, setMonth] = useState(initialMonth);
    function moveMonth(offset: number) {
        const current = new Date(`${month}T12:00:00Z`);
        current.setUTCMonth(current.getUTCMonth() + offset);
        setMonth(current.toISOString().slice(0, 10));
    }
    const first = new Date(`${month}T12:00:00Z`);
    const padding = (first.getUTCDay() + 6) % 7;
    const count = new Date(Date.UTC(first.getUTCFullYear(), first.getUTCMonth() + 1, 0)).getUTCDate();
    return (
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
                <strong aria-live="polite">{calendarMonth(first, language)}</strong>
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
                        {calendarWeekday(index, language)}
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
                                onSelect(day);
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
                    onSelect('');
                }}
            >
                {t('calendar.clear')}
            </button>
        </div>
    );
}