import { useLanguage } from '../i18n';

export function formatDemoCard(value: string) {
    return value
        .replace(/\D/g, '')
        .slice(0, 16)
        .replace(/(.{4})(?=.)/g, '$1 ');
}

export function formatDemoExpiry(value: string) {
    let digits = value.replace(/\D/g, '').slice(0, 4);
    if (digits.length === 1 && Number(digits) > 1) digits = '0' + digits;
    return digits.length > 2 ? digits.slice(0, 2) + '/' + digits.slice(2) : digits;
}

export function DemoCardPreview({
    fields,
    flipped,
}: {
    fields: { name: string; card: string; expiry: string; code: string };
    flipped: boolean;
}) {
    const { t } = useLanguage();
    const number = fields.card.replace(/\D/g, '').padEnd(16, '•').slice(0, 16);
    return (
        <div className="promotion-card-scene" aria-hidden="true">
            <div className={`promotion-card-preview${flipped ? ' is-flipped' : ''}`}>
                <div className="promotion-card-preview__face">
                    <div className="promotion-card-preview__row">
                        <strong className="promotion-card-preview__brand">SAPARGO</strong>
                        <span>{t('promotion.checkout.demoCard')}</span>
                    </div>
                    <div className="promotion-card-preview__number">{number.match(/.{4}/g)!.join(' ')}</div>
                    <div className="promotion-card-preview__row">
                        <span className="promotion-card-preview__name">
                            {fields.name.trim() || t('promotion.checkout.namePlaceholder')}
                        </span>
                        <span>{fields.expiry || t('promotion.checkout.expiryPlaceholder')}</span>
                    </div>
                </div>
                <div className="promotion-card-preview__face promotion-card-preview__back">
                    <div className="promotion-card-preview__stripe" />
                    <div className="promotion-card-preview__signature">
                        <span>{fields.code ? '•'.repeat(fields.code.length) : '•••'}</span>
                    </div>
                    <span className="promotion-card-preview__back-label">
                        {t('promotion.checkout.demoCard')}
                    </span>
                </div>
            </div>
        </div>
    );
}
