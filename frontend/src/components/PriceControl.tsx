import { locales, useLanguage } from '../i18n';
import { Field } from './ui';

const STEP = 50;

export function PriceControl({
    id,
    name = id,
    label,
    value,
    error,
    limit,
    negotiable = false,
    onNegotiableChange,
    onChange,
}: {
    id: string;
    name?: string;
    label: string;
    value: string;
    error?: string;
    limit: number;
    negotiable?: boolean;
    onNegotiableChange?: (checked: boolean) => void;
    onChange: (value: string) => void;
}) {
    const { language, t } = useLanguage();
    const raw = negotiable ? '' : String(value ?? '');
    const valid = /^\d*$/.test(raw);
    const amount = Number(raw);
    const change = (direction: number) =>
        onChange(String(Math.min(limit, Math.max(1, amount + direction * STEP))));
    return (
        <Field
            id={id}
            name={name}
            label={label}
            error={
                error && ['invalid_precision', 'out_of_range', 'invalid'].includes(error)
                    ? 'invalid_price'
                    : error
            }
            params={{ max: limit.toLocaleString(locales[language]) }}
        >
            <div className="publication-creation__price-control">
                <button
                    type="button"
                    className="publication-creation__round"
                    aria-label={`${t('creationUi.lowerPrice')} · ${t(label)}`}
                    disabled={negotiable || !valid || amount <= 1}
                    onClick={() => change(-1)}
                >
                    −
                </button>
                <div className="publication-creation__price-input">
                    <input
                        id={id}
                        name={name}
                        inputMode="numeric"
                        disabled={negotiable}
                        required={!negotiable}
                        autoComplete="off"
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
                    disabled={negotiable || !valid || amount >= limit}
                    onClick={() => change(1)}
                >
                    +
                </button>
            </div>
            {onNegotiableChange && (
                <label className="publication-creation__negotiable">
                    <input
                        id={id + '-negotiable'}
                        type="checkbox"
                        aria-label={t('fields.priceNegotiable') + ' · ' + t(label)}
                        checked={negotiable}
                        onChange={(event) => onNegotiableChange(event.target.checked)}
                    />
                    {t('fields.priceNegotiable')}
                </label>
            )}
        </Field>
    );
}
