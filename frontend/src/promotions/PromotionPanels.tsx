import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { Action, DateTime, FormError, Money, State } from '../components/ui';
import { ListEmpty, Pager, Results, useAdmin, useAdminNotice, useListParams } from '../admin/common';
import type { Page } from '../types';
import {
    listingTypes,
    nextExpiry,
    usePromotionAction,
    useTariffs,
    type OwnerView,
    type Promotion,
    type Tariff,
} from './api';

function PromotionRow({
    item,
    admin = false,
    available = true,
}: {
    item: Promotion;
    admin?: boolean;
    available?: boolean;
}) {
    const { t } = useLanguage();
    const change = usePromotionAction();
    const notice = useAdminNotice();
    const type = Object.keys(listingTypes).find((key) => listingTypes[key] === item.listingType);
    const canDisable = ['AWAITING_PAYMENT', 'AWAITING_ACTIVATION', 'ACTIVE'].includes(item.status);
    return (
        <article className="promo-row">
            <div className="promo-summary">
                <strong>
                    {t('promotion.kinds.' + item.kind)} · <Money value={item.price} />
                </strong>
                <span className="sg-chip">{t('promotion.status.' + item.status)}</span>
            </div>
            {admin && (
                <p>
                    {item.ownerName} ·{' '}
                    <Link to={'/details.html?type=' + type + '&id=' + item.listingId}>
                        {t('promotion.openListing')}
                    </Link>
                </p>
            )}
            <p className="sg-muted">
                {t('promotion.created')} <DateTime value={item.createdAt} />
            </p>
            {item.demoPaidAt && (
                <p>
                    {t('promotion.paid')} <DateTime value={item.demoPaidAt} />
                </p>
            )}
            {item.startsAt && item.endsAt && (
                <p>
                    {t('promotion.period')} <DateTime value={item.startsAt} /> -{' '}
                    <DateTime value={item.endsAt} /> · {item.activatedBy}
                </p>
            )}
            {item.disabledAt && (
                <p>
                    {t('promotion.stopped')} <DateTime value={item.disabledAt} /> · {item.disabledBy}
                </p>
            )}
            <div className="promo-actions">
                {!admin && available && item.status === 'AWAITING_PAYMENT' && (
                    <Action
                        label="promotion.pay"
                        action={() => change('/api/promotions/' + item.id + '/demo-payment')}
                    />
                )}
                {admin && item.status === 'AWAITING_ACTIVATION' && (
                    <Action
                        label="promotion.activate"
                        variant="primary"
                        action={async () => {
                            await change('/api/admin/promotions/' + item.id + '/activate');
                            notice();
                        }}
                    />
                )}
                {admin && canDisable && (
                    <Action
                        label="promotion.disable"
                        confirm="promotion.confirmDisable"
                        action={async () => {
                            await change('/api/admin/promotions/' + item.id + '/disable');
                            notice();
                        }}
                    />
                )}
            </div>
        </article>
    );
}

function nextActiveExpiry(requests: Promotion[] = []) {
    return nextExpiry(
        requests.flatMap((item) => (item.status === 'ACTIVE' && item.endsAt ? [item.endsAt] : [])),
    );
}

export function OwnerPromotions({ type, id }: { type: string; id: string }) {
    const { t } = useLanguage();
    const { account } = useSession();
    const tariffs = useTariffs();
    const change = usePromotionAction();
    const path = '/api/promotions/listings/' + listingTypes[type] + '/' + id;
    const mine = useQuery({
        queryKey: ['promotions', 'owner', account?.id, type, id],
        queryFn: ({ signal }) => request<OwnerView>(path, { signal }),
        refetchInterval: ({ state }) => nextActiveExpiry(state.data?.requests),
    });
    if (mine.isError || tariffs.isError)
        return (
            <State
                state="error"
                retry={() => {
                    void mine.refetch();
                    void tariffs.refetch();
                }}
            />
        );
    if (!mine.data || !tariffs.data) return <State />;
    const { available, requests } = mine.data;
    if (!available && !requests.length) return null;
    return (
        <section className="sg-card promo-panel">
            <h2>{t('promotion.title')}</h2>
            {available ? (
                <>
                    <p className="sg-muted">{t('promotion.how')}</p>
                    {tariffs.data.map((tariff) => (
                        <div className="promo-option" key={tariff.kind}>
                            <div>
                                <strong>
                                    {t('promotion.kinds.' + tariff.kind)} · <Money value={tariff.price} />
                                </strong>
                                <p className="sg-muted">{t('promotion.hints.' + tariff.kind)}</p>
                            </div>
                            {!requests.some(
                                (item) =>
                                    item.kind === tariff.kind &&
                                    item.status !== 'EXPIRED' &&
                                    item.status !== 'DISABLED',
                            ) && (
                                <Action
                                    label="promotion.choose"
                                    action={() =>
                                        change(path, { kind: tariff.kind, expectedPrice: tariff.price })
                                    }
                                />
                            )}
                        </div>
                    ))}
                </>
            ) : (
                <p>{t('promotion.unavailable')}</p>
            )}
            {requests.length > 0 && (
                <>
                    <h3>{t('promotion.history')}</h3>
                    {requests.map((item) => (
                        <PromotionRow key={item.id} item={item} available={available} />
                    ))}
                </>
            )}
        </section>
    );
}

function TariffField({ tariff }: { tariff: Tariff }) {
    const { t } = useLanguage();
    const [draft, setDraft] = useState(String(tariff.price));
    const [error, setError] = useState<unknown>();
    const [saving, setSaving] = useState(false);
    const change = usePromotionAction();
    const notice = useAdminNotice();
    async function save(event: FormEvent) {
        event.preventDefault();
        setSaving(true);
        setError(undefined);
        try {
            await change('/api/admin/promotions/tariffs/' + tariff.kind, { price: Number(draft) }, 'PUT');
            notice();
        } catch (caught) {
            setError(caught);
        } finally {
            setSaving(false);
        }
    }
    return (
        <form className="promo-option" onSubmit={save}>
            <label htmlFor={'price-' + tariff.kind}>{t('promotion.kinds.' + tariff.kind)}</label>
            <div className="promo-actions">
                <input
                    className="sg-input"
                    id={'price-' + tariff.kind}
                    type="number"
                    min="0.01"
                    max="99999999.99"
                    step="0.01"
                    required
                    value={draft}
                    onChange={(event) => setDraft(event.target.value)}
                />
                <button
                    className="sg-btn sg-btn--outline"
                    disabled={saving || Number(draft) === tariff.price}
                >
                    {t('promotion.save')}
                </button>
            </div>
            <FormError error={error} />
        </form>
    );
}

export function AdminPromotions() {
    const { t } = useLanguage();
    const { page, size, setPage, setSize } = useListParams();
    const tariffs = useTariffs();
    const list = useAdmin<Page<Promotion>>('promotions', { page, size }, (data) =>
        nextActiveExpiry(data.items),
    );
    return (
        <div className="promo-panel">
            <section className="sg-card promo-panel">
                <h2>{t('promotion.tariffs')}</h2>
                {tariffs.isError ? (
                    <State state="error" retry={() => void tariffs.refetch()} />
                ) : (
                    tariffs.data?.map((tariff) => (
                        <TariffField key={tariff.kind + ':' + tariff.price} tariff={tariff} />
                    ))
                )}
            </section>
            <section className="sg-card promo-panel">
                <h2>{t('promotion.requests')}</h2>
                <Results result={list}>
                    {(data) =>
                        data.items.length ? (
                            data.items.map((item) => <PromotionRow item={item} admin key={item.id} />)
                        ) : (
                            <ListEmpty data={data} filtered={false} onFirstPage={() => setPage(0)} />
                        )
                    }
                </Results>
                <Pager page={page} data={list.data} setPage={setPage} setSize={setSize} />
            </section>
        </div>
    );
}
