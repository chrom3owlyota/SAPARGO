import { Field } from './ui';
import { useLanguage } from '../i18n';
import { dimensionFields, type DimensionValues } from '../publications/itemSize';
import '../styles/item-size.css';

export function ItemSizeFields({
    id,
    value,
    onChange,
    errors = {},
    legacy,
    cargo = false,
}: {
    id: string;
    value: DimensionValues;
    onChange: (name: keyof DimensionValues, value: string) => void;
    errors?: Record<string, string>;
    legacy?: string;
    cargo?: boolean;
}) {
    const { t } = useLanguage();
    return (
        <fieldset className="item-size-fields">
            <legend className="sg-label">{t(cargo ? 'itemSize.title' : 'itemSize.optional')}</legend>
            <div className="item-size-fields__grid">
                {dimensionFields.map((name) => (
                    <Field
                        key={name}
                        id={`${id}-${name}`}
                        name={`size.${name}`}
                        label={`itemSize.${name}`}
                        error={errors[`size.${name}`]}
                    >
                        <input
                            id={`${id}-${name}`}
                            name={`size.${name}`}
                            className="sg-input"
                            type="text"
                            inputMode="decimal"
                            autoComplete="off"
                            maxLength={9}
                            value={value[name]}
                            placeholder="0"
                            aria-invalid={!!errors[`size.${name}`]}
                            aria-describedby={`${id}-hint${errors[`size.${name}`] ? ` ${id}-${name}-error` : ''}`}
                            onChange={(event) => onChange(name, event.target.value)}
                        />
                    </Field>
                ))}
            </div>
            <p className="sg-hint" id={`${id}-hint`}>
                {t(cargo ? 'itemSize.cargoHint' : 'itemSize.hint')}
            </p>
            {legacy && (
                <p className="sg-hint item-size-fields__legacy">
                    {t('itemSize.legacy')} {legacy}
                </p>
            )}
        </fieldset>
    );
}
