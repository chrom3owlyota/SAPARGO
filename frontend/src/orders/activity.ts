import type { OrderRecord } from './OrderCard';

export interface MyActivity extends Omit<OrderRecord, 'statusKey' | 'priceKey' | 'href' | 'actionKey'> {
    status: string;
    statusType: string;
    priceKind: string;
    priceUnit: string | null;
    targetType: string;
    targetId: string;
    action: string;
}

const prices: Record<string, string> = {
    PER_PASSENGER: 'my.pricePerPassenger',
    AGREED: 'my.price',
    OFFERED: 'my.offeredPrice',
    DESIRED: 'orders.desiredPrice',
    BUDGET: 'my.budget',
    PARCEL: 'fields.parcelPrice',
};
const actions: Record<string, string> = {
    REVIEW_REQUESTS: 'orders.reviewRequests',
    REVIEW_PRICE: 'orders.reviewPrice',
    CHOOSE_CARRIER: 'orders.chooseCarrier',
    OPEN: 'my.open',
};

export function mapActivity(item: MyActivity): OrderRecord {
    return {
        ...item,
        statusKey:
            item.status === 'EXPIRED' && item.statusType !== 'freeTransport'
                ? 'orders.expired'
                : `status.${item.statusType}.${item.status}`,
        priceKey:
            item.priceKind === 'FREE_TRANSPORT'
                ? item.priceUnit === 'NEGOTIABLE'
                    ? 'my.price'
                    : `freeTransport.priceSuffix.${item.priceUnit}`
                : prices[item.priceKind],
        href: `/details.html?type=${item.targetType}&id=${encodeURIComponent(item.targetId)}&from=my`,
        actionKey: actions[item.action],
    };
}
