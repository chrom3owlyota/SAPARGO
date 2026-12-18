import { useLanguage } from '../i18n';
import { Field } from './ui';

const STEP_CENTS = 5000;
const MAX_CENTS = 999999999999;

export function PriceControl({
    id,
    name = id,
    label,
    value,
    error,
    onChange,
}: {
    id: string;
    name?: string;
    label: string;
    value: string;
    error?: string;
    onChange: (value: string) => void;
}) {
    const { t } = useLanguage();
    const raw = String(value ?? '');
    const valid = /^(?:\d{1,10}(?:\.\d{1,2})?)?$/.test(raw);
    const cents = Math.round(Number(raw || 0) * 100);
    const change = (direction: number) =>
        onChange(String(Math.min(MAX_CENTS, Math.max(0, cents + direction * STEP_CENTS)) / 100));
    return (
        <Field id={id} name={name} label={label} error={error}>
            <div className="publication-creation__price-control">
                <button
                    type="button"
                    className="publication-creation__round"
                    aria-label={`${t('creationUi.lowerPrice')} · ${t(label)}`}
                    disabled={!valid || cents <= 0}
                    onClick={() => change(-1)}
                >
                    −
                </button>
                <div className="publication-creation__price-input">
                    <input
                        id={id}
                        name={name}
                        inputMode="decimal"
                        autoComplete="off"
                        maxLength={13}
                        value={raw.replace('.', ',')}
                        aria-invalid={!!error}
                        aria-describedby={error ? `${id}-error` : undefined}
                        onChange={(event) => onChange(event.target.value.replace(',', '.'))}
                    />
                    <span>{t('creationUi.currency')}</span>
                </div>
                <button
                    type="button"
                    className="publication-creation__round"
                    aria-label={`${t('creationUi.higherPrice')} · ${t(label)}`}
                    disabled={!valid || cents >= MAX_CENTS}
                    onClick={() => change(1)}
                >
                    +
                </button>
            </div>
        </Field>
    );
}
