import { useId, useLayoutEffect, useRef, useState } from 'react';
import { CalendarGrid, displayDate, manualDate, validDate } from '../components/DateInput';
import { Icon, today } from '../components/ui';
import { useLanguage } from '../i18n';

export function AdminDate({
    id,
    label,
    value,
    min,
    max,
    disabled,
    hideLabel,
    onChange,
}: {
    id: string;
    label: string;
    value: string;
    min?: string;
    max?: string;
    disabled?: boolean;
    hideLabel?: boolean;
    onChange: (value: string) => void;
}) {
    const { t } = useLanguage();
    const calendarId = useId();
    const calendar = useRef<HTMLDivElement>(null);
    const trigger = useRef<HTMLButtonElement>(null);
    const [open, setOpen] = useState(false);
    const [touched, setTouched] = useState(false);
    const allowed = (day: string) => (!min || day >= min) && (!max || day <= max);
    const invalid = !!value && (!validDate(value) || !allowed(value));
    const showError = invalid && touched;

    useLayoutEffect(() => {
        if (!open) return;
        function place() {
            const panel = calendar.current;
            const anchor = trigger.current?.parentElement?.getBoundingClientRect();
            if (!panel || !anchor) return;
            const height = panel.offsetHeight;
            const top =
                anchor.bottom + height + 6 <= window.innerHeight
                    ? anchor.bottom + 4
                    : anchor.top - height - 4;
            panel.style.top = Math.max(4, top) + 'px';
            panel.style.left =
                Math.max(4, Math.min(anchor.left, window.innerWidth - panel.offsetWidth - 4)) + 'px';
        }
        place();
        const observer = new ResizeObserver(place);
        if (calendar.current) observer.observe(calendar.current);
        window.addEventListener('resize', place);
        window.addEventListener('scroll', place, true);
        return () => {
            observer.disconnect();
            window.removeEventListener('resize', place);
            window.removeEventListener('scroll', place, true);
        };
    }, [open]);

    return (
        <div className="aw-date-control">
            {!hideLabel && <label htmlFor={id}>{label}</label>}
            <div className="sg-date__input">
                <input
                    id={id}
                    className="sg-input"
                    type="text"
                    inputMode="numeric"
                    autoComplete="off"
                    aria-label={hideLabel ? label : undefined}
                    placeholder={t('calendar.format')}
                    maxLength={10}
                    value={displayDate(value)}
                    disabled={disabled}
                    aria-invalid={showError}
                    aria-describedby={showError ? id + '-error' : undefined}
                    onFocus={() => setTouched(false)}
                    onBlur={() => setTouched(true)}
                    onChange={(e) => {
                        setTouched(false);
                        onChange(manualDate(e.target.value));
                    }}
                />
                {!value && (
                    <span className="sg-date__placeholder" aria-hidden="true">
                        {t('calendar.format')}
                    </span>
                )}
                <button
                    ref={trigger}
                    className="sg-icon-btn"
                    type="button"
                    popoverTarget={calendarId}
                    disabled={disabled}
                    aria-haspopup="dialog"
                    aria-expanded={open}
                    aria-label={t('calendar.choose') + ' · ' + label}
                >
                    <Icon name="calendar" size={18} />
                </button>
            </div>
            {showError && (
                <p className="sg-field-error" id={id + '-error'}>
                    {t(validDate(value) ? 'calendar.outOfRange' : 'calendar.invalid')}
                </p>
            )}
            <div
                ref={calendar}
                id={calendarId}
                popover="auto"
                className="aw-calendar"
                role="dialog"
                aria-label={label}
                onToggle={(event) => setOpen(event.newState === 'open')}
            >
                {open && (
                    <CalendarGrid
                        date={value}
                        initialMonth={(validDate(value) ? value : min || today()).slice(0, 7) + '-01'}
                        allowed={allowed}
                        onSelect={(day) => {
                            onChange(day);
                            calendar.current?.hidePopover();
                            trigger.current?.focus();
                        }}
                    />
                )}
            </div>
        </div>
    );
}
