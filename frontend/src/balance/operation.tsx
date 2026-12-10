import { locales, useLanguage } from '../i18n';
import { listingTypes } from '../promotions/api';

export interface Operation {
    id: string;
    type: 'TOP_UP' | 'COMMISSION' | 'ADJUSTMENT' | 'REFUND' | 'SERVICE_PAYMENT';
    amount: string | number;
    balanceAfter: string | number;
    reason: string | null;
    orderType: string | null;
    orderId: string | null;
    orderLink: string | null;
    orderAmount: string | number | null;
    commissionPercent: string | number | null;
    commissionEnabled: boolean | null;
    createdAt: string;
    promotionId?: string | null;
    serviceKind?: string | null;
    listingType?: string | null;
    listingId?: string | null;
}

const systemReasons = ['ORDER_COMPLETED', 'PROMOTION_PAYMENT', 'DEMO_CARD_TOP_UP'];

export function operationTone(operation: Operation) {
    if (operation.type === 'SERVICE_PAYMENT') return 'orange';
    if (operation.type === 'COMMISSION') return 'violet';
    if (operation.type === 'ADJUSTMENT') return 'blue';
    return 'green';
}

export function operationIcon(operation: Operation) {
    if (operation.type === 'SERVICE_PAYMENT') {
        if (operation.serviceKind === 'URGENT') return 'bolt';
        if (operation.serviceKind === 'BOOST') return 'chevron-up';
        return 'star';
    }
    if (operation.type === 'COMMISSION') return 'percent';
    if (operation.type === 'ADJUSTMENT') return 'sliders';
    if (operation.type === 'REFUND') return 'refresh';
    return 'add';
}

export function operationName(operation: Operation) {
    if (operation.type === 'SERVICE_PAYMENT' && operation.serviceKind)
        return `balanceUi.names.${operation.serviceKind}`;
    if (operation.type === 'TOP_UP' && operation.reason === 'DEMO_CARD_TOP_UP') return 'balanceUi.names.CARD';
    return `balanceUi.types.${operation.type}`;
}

export function operationPurpose(operation: Operation) {
    return `balanceUi.purposes.${operation.type}`;
}

export function operationLabel(operation: Operation) {
    if (operation.type === 'SERVICE_PAYMENT' && operation.serviceKind)
        return `promotion.kinds.${operation.serviceKind}`;
    if (operation.type === 'COMMISSION') return 'balanceUi.labels.commission';
    if (operation.type === 'TOP_UP' && operation.reason === 'DEMO_CARD_TOP_UP')
        return 'balanceUi.labels.card';
    return 'balanceUi.labels.admin';
}

export function operationStatus(operation: Operation) {
    if (operation.type === 'ADJUSTMENT') return 'adjusted';
    return Number(operation.amount) < 0 ? 'debited' : 'credited';
}

export function operationComment(operation: Operation) {
    const reason = operation.reason ?? '';
    if (systemReasons.includes(reason)) return '';
    return reason.trim();
}

export function listingLink(operation: Operation) {
    if (!operation.listingId || !operation.listingType) return null;
    const type = Object.keys(listingTypes).find((key) => listingTypes[key] === operation.listingType);
    if (!type) return null;
    return `/details.html?type=${type}&id=${operation.listingId}`;
}

export function isUuid(value: string) {
    return /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value);
}

export function useBalanceAmount() {
    const { t, language } = useLanguage();
    return (value: string | number | null | undefined, signed = false) => {
        if (value == null) return { amount: '', unit: '' };
        const number = Number(value);
        const size = Math.abs(number);
        let shown = number;
        let unit = 'som';
        if (size >= 1_000_000_000) {
            shown = Math.trunc(number / 10_000_000) / 100;
            unit = 'billion';
        } else if (size >= 1_000_000) {
            shown = Math.trunc(number / 10_000) / 100;
            unit = 'million';
        }
        const amount = new Intl.NumberFormat(locales[language], {
            maximumFractionDigits: 2,
            signDisplay: signed ? 'exceptZero' : 'auto',
        }).format(shown);
        return { amount, unit: t(`balanceUi.units.${unit}`) };
    };
}

export function BalanceMoney({
    value,
    signed = false,
}: {
    value: string | number | null | undefined;
    signed?: boolean;
}) {
    const money = useBalanceAmount()(value, signed);
    return (
        <>
            {money.amount} {money.unit}
        </>
    );
}
