import { createContext, useContext, useEffect, useRef, useState, type ReactNode } from 'react';
import { Link } from 'react-router';
import { iconPaths } from '../icon-paths';
import { ApiError } from '../api';
import { hasTranslation, locales, useLanguage } from '../i18n';
import type { Place } from '../types';
import { usePhotos } from './Photos';

export function Icon({ name, size = 24 }: { name: string; size?: number }) {
    return (
        <svg
            className="sg-icon sg-app-icon"
            viewBox="0 0 24 24"
            width={size}
            height={size}
            fill="none"
            stroke="currentColor"
            strokeWidth="1.65"
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
            focusable="false"
        >
            {(iconPaths[name] || iconPaths['chevron-right']).map((d, index) => (
                <path key={index} d={d} />
            ))}
        </svg>
    );
}
export function Avatar({ name, userId }: { name: string; userId?: string }) {
    const photos = usePhotos('PROFILE', userId);
    const [failed, setFailed] = useState('');
    const photo = photos.data?.[0];
    const source = photo ? `${photo.url}?v=${photos.dataUpdatedAt}` : '';
    return (
        <span className="sg-avatar" aria-hidden="true">
            {source && source !== failed ? (
                <img src={source} alt="" onError={() => setFailed(source)} />
            ) : (
                name.trim().charAt(0).toUpperCase() || '?'
            )}
        </span>
    );
}
export function State({
    state = 'loading',
    title,
    text,
    retry,
    children,
}: {
    state?: 'loading' | 'error' | 'empty';
    title?: string;
    text?: string;
    retry?: () => void;
    children?: ReactNode;
}) {
    const { t } = useLanguage();
    return (
        <div
            className={`sg-state sg-state--${state}`}
            role={state === 'error' ? 'alert' : 'status'}
            aria-busy={state === 'loading'}
        >
            {state === 'loading' ? (
                <span className="sg-spinner" aria-hidden="true" />
            ) : (
                <span className="sg-state__icon">
                    <Icon name={state === 'error' ? 'warning' : 'search'} size={32} />
                </span>
            )}
            <p className="sg-state__title">
                {t(
                    title ||
                        (state === 'loading'
                            ? 'states.loading'
                            : state === 'error'
                              ? 'states.errorTitle'
                              : 'states.emptyTitle'),
                )}
            </p>
            {text && <p className="sg-state__text">{t(text)}</p>}
            {retry && (
                <button type="button" className="sg-btn sg-btn--outline" onClick={retry}>
                    {t('states.retry')}
                </button>
            )}
            {children}
        </div>
    );
}
export function NotFound({
    title = 'states.notFoundTitle',
    text = 'states.notFoundText',
}: {
    title?: string;
    text?: string;
}) {
    const { t } = useLanguage();
    return (
        <State state="empty" title={title} text={text}>
            <Link className="sg-btn sg-btn--primary" to="/?view=search">
                {t('states.toSearch')}
            </Link>
        </State>
    );
}
export function isNotFound(error: unknown) {
    return error instanceof ApiError && error.status === 404;
}
export function FormError({ error, fieldErrors }: { error: unknown; fieldErrors?: Record<string, string> }) {
    const { t } = useLanguage();
    if (!error) return null;
    if (
        fieldErrors &&
        error instanceof ApiError &&
        error.code === 'validation_failed' &&
        Object.keys(error.fieldErrors).length > 0 &&
        Object.keys(fieldErrors).length === 0
    )
        return null;
    const code = error instanceof ApiError ? error.code : 'request_failed';
    return (
        <div className="sg-alert sg-alert--danger sg-form-alert" role="alert">
            {t(hasTranslation(`errors.${code}`) ? `errors.${code}` : 'errors.request_failed')}
            {error instanceof ApiError && error.restriction && (
                <p>
                    {error.restriction.reason} ·{' '}
                    {error.restriction.endsAt ? (
                        <DateTime value={error.restriction.endsAt} />
                    ) : (
                        t('moderation.permanent')
                    )}
                </p>
            )}
        </div>
    );
}
export const FieldErrorReserve = createContext<Readonly<Record<string, readonly string[]>>>({});

export function FieldFeedback({ messages, children }: { messages: readonly string[]; children?: ReactNode }) {
    // Use the wrapped, localized messages to size the slot before validation.
    return (
        <div className="sg-field__feedback">
            {[...new Set(messages)].map((message) => (
                <span
                    className="sg-field__feedback-placeholder"
                    key={message}
                    data-message={message}
                    aria-hidden="true"
                />
            ))}
            {children}
        </div>
    );
}

export function Field({
    id,
    name = id,
    label,
    error,
    hint,
    params,
    children,
    className = '',
    errorAbove = false,
    reserveErrors,
}: {
    id: string;
    name?: string;
    label: string;
    error?: string;
    hint?: string;
    params?: Record<string, string | number>;
    children: ReactNode;
    className?: string;
    errorAbove?: boolean;
    reserveErrors?: readonly string[];
}) {
    const { t } = useLanguage();
    const fieldErrors = useContext(FieldErrorReserve);
    const codes = reserveErrors ?? fieldErrors[name];
    function errorText(code: string) {
        const specific = `fieldErrors.${name}.${code}`;
        const key = hasTranslation(specific) ? specific : `fieldErrors.${code}`;
        return t(hasTranslation(key) ? key : 'fieldErrors.invalid', params);
    }
    const message = error && (
        <p className="sg-field-error" id={`${id}-error`} role="alert">
            {errorText(error)}
        </p>
    );
    const feedback = codes ? (
        <FieldFeedback messages={['invalid', ...codes].map(errorText)}>{message}</FieldFeedback>
    ) : (
        message
    );
    const caption = (
        <label htmlFor={id} className="sg-label">
            {t(label)}
        </label>
    );
    return (
        <div className={`sg-field ${className}${error ? ' has-error' : ''}`}>
            {errorAbove ? (
                <div className="sg-field__heading">
                    {caption}
                    {feedback}
                </div>
            ) : (
                caption
            )}
            {children}
            {hint && (
                <p className="sg-hint" id={`${id}-hint`}>
                    {t(hint, params)}
                </p>
            )}
            {!errorAbove && feedback}
        </div>
    );
}
export function useMoney() {
    const { t, language } = useLanguage();
    return (value: string | number | null | undefined) =>
        value == null
            ? ''
            : t('money.amount', {
                  amount: new Intl.NumberFormat(locales[language], { maximumFractionDigits: 2 }).format(
                      Number(value),
                  ),
              });
}
export function ListingPrice({ value }: { value: string | number | null | undefined }) {
    const { t } = useLanguage();
    return value == null ? <>{t('freeTransport.priceUnits.NEGOTIABLE')}</> : <Money value={value} />;
}

export function ListingAmounts({
    item,
}: {
    item: { price: string | number | null; hasSeparateParcelPrice?: boolean; parcelPrice?: string | null };
}) {
    const { t } = useLanguage();
    if (!item.hasSeparateParcelPrice) return <ListingPrice value={item.price} />;
    return (
        <>
            <small>{t('my.pricePerPassenger')}</small> <ListingPrice value={item.price} />
            <br />
            <small>{t('my.pricePerParcel')}</small> <ListingPrice value={item.parcelPrice} />
        </>
    );
}

export function Money({ value }: { value: string | number | null | undefined }) {
    const money = useMoney();
    return <>{money(value)}</>;
}
export const today = () => new Date(Date.now() + 6 * 60 * 60 * 1000).toISOString().slice(0, 10);
export const bishkekDateTime = (value: string) =>
    value ? `${value.length === 16 ? value + ':00' : value}+06:00` : '';
export function useDateTime() {
    const { language, t } = useLanguage();
    return (value: string, { dateOnly = false, numeric = false } = {}) => {
        const timestamp = new Date(value.length === 10 ? value + 'T12:00:00+06:00' : value);
        if (Number.isNaN(timestamp.getTime())) return null;
        if (numeric)
            return new Intl.DateTimeFormat(locales[language], {
                timeZone: 'Asia/Bishkek',
                day: '2-digit',
                month: '2-digit',
                year: 'numeric',
            }).format(timestamp);
        const local = new Date(timestamp.getTime() + 6 * 60 * 60 * 1000);
        const day = local.toISOString().slice(0, 10);
        const tomorrow = new Date(Date.now() + 30 * 60 * 60 * 1000).toISOString().slice(0, 10);
        const formatted =
            day === today()
                ? t('date.today')
                : day === tomorrow
                  ? t('date.tomorrow')
                  : language === 'ky'
                    ? t('calendar.dayLabel', {
                          weekday: t(`calendar.weekdays.${(local.getUTCDay() + 6) % 7}`),
                          day: local.getUTCDate(),
                          month: t(`calendar.monthsShort.${local.getUTCMonth()}`).toLowerCase(),
                      })
                    : new Intl.DateTimeFormat(locales[language], {
                          timeZone: 'Asia/Bishkek',
                          day: 'numeric',
                          month: 'short',
                          weekday: 'short',
                      }).format(timestamp);
        if (dateOnly) return formatted;
        const time = new Intl.DateTimeFormat(locales[language], {
            timeZone: 'Asia/Bishkek',
            hour: '2-digit',
            minute: '2-digit',
        }).format(timestamp);
        return t('date.dayAtTime', { day: formatted, time });
    };
}
export function DateTime({
    value,
    dateOnly = false,
    numeric = false,
}: {
    value: string;
    dateOnly?: boolean;
    numeric?: boolean;
}) {
    const text = useDateTime()(value, { dateOnly, numeric });
    return text == null ? null : <time dateTime={value}>{text}</time>;
}
const tones: Record<string, string> = {
    BOOKED: 'waiting',
    PUBLISHED: 'active',
    OPEN: 'active',
    PENDING: 'waiting',
    WAITING_PRICE: 'waiting',
    PRICE_OFFERED: 'waiting',
    CONFIRMED: 'success',
    ACCEPTED: 'success',
    DRIVER_SELECTED: 'success',
    COMPLETED: 'neutral',
    CANCELLED: 'muted',
    REJECTED: 'danger',
    NOT_SELECTED: 'muted',
    WITHDRAWN: 'muted',
    CLOSED: 'muted',
};
export function Status({ kind, status }: { kind: string; status: string }) {
    const { t } = useLanguage();
    return (
        <span className={`sg-status sg-status--${tones[status] || 'neutral'}`}>
            {t(`status.${kind}.${status}`)}
        </span>
    );
}
export function RouteTitle({ from, to }: { from: Place | null; to: Place | null }) {
    const same = from?.localityKey === to?.localityKey;
    const label = (place: Place | null) => (same ? place?.label : place?.localityName || place?.label);
    return (
        <>
            <span>{label(from)}</span>
            <Icon name="arrow-right" size={20} />
            <span>{label(to)}</span>
        </>
    );
}
export function Modal({
    title,
    children,
    onClose,
    dismissible = true,
}: {
    title: string;
    children: ReactNode;
    onClose: () => void;
    dismissible?: boolean;
}) {
    const ref = useRef<HTMLDialogElement>(null);
    const { t } = useLanguage();
    useEffect(() => {
        const dialog = ref.current;
        dialog?.showModal();
        return () => dialog?.close();
    }, []);
    function close() {
        if (!dismissible) return;
        ref.current?.close();
        onClose();
    }
    return (
        <dialog
            ref={ref}
            className="sg-sheet"
            aria-label={t(title)}
            onCancel={(event) => {
                event.preventDefault();
                close();
            }}
            onClick={(event) => {
                if (event.target === event.currentTarget) close();
            }}
        >
            <div className="sg-sheet__body">
                <span className="sg-sheet__grab" aria-hidden="true" />
                <div className="sg-sheet__head">
                    <h2 className="sg-sheet__title">{t(title)}</h2>
                    <button
                        className="sg-icon-btn"
                        type="button"
                        aria-label={t('common.close')}
                        disabled={!dismissible}
                        onClick={close}
                    >
                        <Icon name="close" />
                    </button>
                </div>
                {children}
            </div>
        </dialog>
    );
}
export function Action({
    label,
    confirm,
    confirmDetails,
    action,
    variant = 'outline',
    className = '',
}: {
    label: string;
    confirm?: string;
    confirmDetails?: ReactNode;
    action: () => Promise<unknown>;
    variant?: string;
    className?: string;
}) {
    const { t } = useLanguage();
    const lock = useRef(false);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const [asking, setAsking] = useState(false);
    async function run() {
        if (lock.current) return;
        lock.current = true;
        setBusy(true);
        setError(undefined);
        setAsking(false);
        try {
            await action();
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <>
            <button
                type="button"
                className={`sg-btn sg-btn--${variant} ${className}`}
                disabled={busy}
                aria-busy={busy}
                onClick={() => (confirm ? setAsking(true) : void run())}
            >
                {t(label)}
            </button>
            <FormError error={error} />
            {asking && (
                <Modal title={confirm!} onClose={() => setAsking(false)}>
                    {confirmDetails}
                    <button className="sg-btn sg-btn--primary" onClick={() => void run()}>
                        {t('common.yes')}
                    </button>
                    <button className="sg-btn sg-btn--ghost" onClick={() => setAsking(false)}>
                        {t('common.no')}
                    </button>
                </Modal>
            )}
        </>
    );
}
export function Guest({ next }: { next: string }) {
    const { t } = useLanguage();
    return (
        <State state="empty" title="my.guestTitle" text="my.guestText">
            <Link className="sg-btn sg-btn--primary" to={`/login.html?${new URLSearchParams({ next })}`}>
                {t('nav.login')}
            </Link>
        </State>
    );
}
