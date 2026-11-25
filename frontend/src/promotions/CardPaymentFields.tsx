import { useState } from 'react';
import { useLanguage } from '../i18n';
import { Field } from '../components/ui';
import { DemoCardPreview, formatDemoCard, formatDemoExpiry } from './DemoCardPreview';
import './payment.css';

export type CardFields = { name: string; card: string; expiry: string; code: string };

export function validCardFields(fields: CardFields) {
    const expiry = /^(0[1-9]|1[0-2])\/(\d{2})$/.exec(fields.expiry);
    const now = new Date();
    return (
        fields.name.trim().length > 0 &&
        /^\d{16}$/.test(fields.card.replace(/\s/g, '')) &&
        /^\d{3}$/.test(fields.code) &&
        !!expiry &&
        (2000 + Number(expiry[2])) * 12 + Number(expiry[1]) >= now.getFullYear() * 12 + now.getMonth() + 1
    );
}

export function CardPaymentFields({
    fields,
    onChange,
    disabled = false,
}: {
    fields: CardFields;
    onChange: (fields: CardFields) => void;
    disabled?: boolean;
}) {
    const { t } = useLanguage();
    const [flipped, setFlipped] = useState(false);
    return (
        <div className="promotion-test-card">
            <DemoCardPreview fields={fields} flipped={flipped} />
            <Field id="demo-card" label="promotion.checkout.card">
                <input
                    id="demo-card"
                    className="sg-input"
                    type="text"
                    inputMode="numeric"
                    autoComplete="off"
                    placeholder="0000 0000 0000 0000"
                    maxLength={19}
                    value={fields.card}
                    disabled={disabled}
                    onChange={(event) => onChange({ ...fields, card: formatDemoCard(event.target.value) })}
                />
            </Field>
            <Field id="demo-name" label="promotion.checkout.name">
                <input
                    id="demo-name"
                    className="sg-input promotion-cardholder-input"
                    type="text"
                    autoComplete="off"
                    placeholder={t('promotion.checkout.namePlaceholder')}
                    maxLength={40}
                    value={fields.name}
                    disabled={disabled}
                    onChange={(event) => onChange({ ...fields, name: event.target.value.toUpperCase() })}
                />
            </Field>
            <div className="promotion-card-fields">
                <Field id="demo-expiry" label="promotion.checkout.expiry">
                    <input
                        id="demo-expiry"
                        className="sg-input"
                        type="text"
                        inputMode="numeric"
                        autoComplete="off"
                        placeholder={t('promotion.checkout.expiryPlaceholder')}
                        maxLength={5}
                        value={fields.expiry}
                        disabled={disabled}
                        onChange={(event) =>
                            onChange({ ...fields, expiry: formatDemoExpiry(event.target.value) })
                        }
                    />
                </Field>
                <Field id="demo-code" label="promotion.checkout.code">
                    <input
                        id="demo-code"
                        className="sg-input"
                        type="password"
                        inputMode="numeric"
                        autoComplete="off"
                        placeholder="•••"
                        maxLength={3}
                        value={fields.code}
                        disabled={disabled}
                        onChange={(event) =>
                            onChange({ ...fields, code: event.target.value.replace(/\D/g, '').slice(0, 3) })
                        }
                        onFocus={() => setFlipped(true)}
                        onBlur={() => setFlipped(false)}
                    />
                </Field>
            </div>
        </div>
    );
}
