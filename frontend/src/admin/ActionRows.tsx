import { RecordHeading } from './RecordHeading';
import { useLanguage, hasTranslation, locales } from '../i18n';
import { AdminLink } from './Workspace';
import { listingTypes } from '../promotions/api';
import { DateTime, useDateTime } from '../components/ui';

import type { AdminAction } from './types';

function targetUrl(item: AdminAction) {
    const id = encodeURIComponent(item.targetId);
    switch (item.targetType) {
        case 'COMPLAINT':
            return '/admin.html?tab=complaints&id=' + id;
        case 'REVIEW':
            return '/admin.html?tab=reviews&id=' + id;
        case 'ORDER':
            return '/admin.html?tab=orders&detailType=' + encodeURIComponent(item.targetKind) + '&id=' + id;
        case 'RESTRICTION':
            return item.userId ? '/admin.html?tab=users&id=' + encodeURIComponent(item.userId) : null;
        case 'PROMOTION':
            return '/admin.html?tab=promotions&view=requests&id=' + id;
        case 'PROMOTION_TARIFF':
            return '/admin.html?tab=promotions&view=tariffs&id=' + encodeURIComponent(item.targetKind);
        case 'BALANCE_OPERATION':
            return item.userId
                ? '/admin.html?tab=balances&id=' + encodeURIComponent(item.userId) + '&operation=' + id
                : null;
        case 'CATALOG_ITEM':
            return item.action === 'CATALOG_ITEM_DELETED'
                ? null
                : '/admin.html?tab=catalog&kind=' + encodeURIComponent(item.targetKind) + '&id=' + id;
        case 'VEHICLE':
            return '/admin.html?tab=vehicles&id=' + id;
        case 'LISTING': {
            const kind = Object.keys(listingTypes).find((key) => listingTypes[key] === item.targetKind);
            return kind ? '/details.html?type=' + kind + '&id=' + id : null;
        }
        default:
            return null;
    }
}
export function balanceOwner(item: AdminAction): string | null {
    if (item.targetType !== 'BALANCE_OPERATION' || !item.userId) return null;
    return item.user?.name || 'ID ' + item.userId;
}
export function ActionRows({ items, record = false }: { items: AdminAction[]; record?: boolean }) {
    const { t, language } = useLanguage();
    const numbers = new Intl.NumberFormat(locales[language], { maximumFractionDigits: 2 });
    const dateTime = useDateTime();
    return (
        <>
            {items.map((item) => {
                const href = targetUrl(item);
                const owner = balanceOwner(item);
                const changes = Object.entries(item.changes ?? {}).filter(
                    ([, value]) => value != null && value !== '',
                );
                function display(key: string, value: unknown, units = true): string {
                    if (
                        (key === 'amount' || key === 'balance') &&
                        value != null &&
                        value !== '' &&
                        Number.isFinite(Number(value))
                    ) {
                        const amount = numbers.format(Number(value));
                        return units ? t('money.amount', { amount }) : amount;
                    }
                    if (typeof value === 'boolean') return t(value ? 'common.yes' : 'common.no');
                    if (typeof value !== 'string') return String(value ?? '');
                    if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(value)) return dateTime(value) ?? value;
                    const group =
                        key === 'result' && item.targetType === 'COMPLAINT'
                            ? 'complaints.results'
                            : key === 'status'
                              ? item.targetType === 'REVIEW'
                                  ? 'adminReviews.status'
                                  : item.targetType === 'COMPLAINT'
                                    ? 'complaints.status'
                                    : 'moderation.statuses'
                              : key === 'type' && item.targetType === 'RESTRICTION'
                                ? 'moderation.types'
                                : '';
                    return group && hasTranslation(group + '.' + value) ? t(group + '.' + value) : value;
                }
                return (
                    <article className="admin-history" key={item.id}>
                        {record ? (
                            <RecordHeading
                                kind="actions"
                                icon="history"
                                reference={'ID ' + item.id}
                                title={t('admin.actions.' + item.action)}
                            />
                        ) : (
                            <h3>{t('admin.actions.' + item.action)}</h3>
                        )}
                        <p className="aw-actor">
                            {owner && <span className="aw-role">{t('admin.actionAdmin')}:</span>}{' '}
                            {item.admin.name} · <DateTime value={item.createdAt} />
                        </p>
                        {owner && (
                            <p className="aw-owner">
                                <span className="aw-role">{t('admin.balanceOwner')}:</span>{' '}
                                <strong>{owner}</strong>
                            </p>
                        )}
                        <p>
                            {item.action === 'COMPLAINT_REVIEWED'
                                ? t('complaints.status.IN_REVIEW')
                                : item.reason === 'PROMOTION_TARIFF_CHANGED'
                                  ? t('admin.actions.PROMOTION_TARIFF_CHANGED')
                                  : item.reason}
                        </p>
                        <p>
                            {href ? (
                                <AdminLink to={href}>
                                    {t(`admin.kinds.${item.targetKind || item.targetType}`)}
                                </AdminLink>
                            ) : (
                                t(`admin.kinds.${item.targetKind || item.targetType}`)
                            )}
                        </p>
                        {changes.length > 0 && (
                            <section className="aw-changes">
                                <h3>{t('admin.changes')}</h3>
                                <dl className="aw-fields">
                                    {changes.map(([key, value]) => (
                                        <div key={key}>
                                            <dt>{t(`admin.changeFields.${key}`)}</dt>
                                            <dd>
                                                {value &&
                                                typeof value === 'object' &&
                                                'from' in value &&
                                                'to' in value ? (
                                                    <span
                                                        className="aw-transition"
                                                        role="img"
                                                        aria-label={
                                                            t('admin.changeFields.from') +
                                                            ': ' +
                                                            display(key, value.from) +
                                                            '. ' +
                                                            t('admin.changeFields.to') +
                                                            ': ' +
                                                            display(key, value.to)
                                                        }
                                                    >
                                                        <span>{display(key, value.from, false)}</span>
                                                        <span>→ {display(key, value.to)}</span>
                                                    </span>
                                                ) : value && typeof value === 'object' ? (
                                                    Object.entries(value).map(([name, entry]) => (
                                                        <span className="aw-history-value" key={name}>
                                                            {t('admin.changeFields.' + name)}:{' '}
                                                            {display(key, entry)}
                                                        </span>
                                                    ))
                                                ) : (
                                                    display(key, value)
                                                )}
                                            </dd>
                                        </div>
                                    ))}
                                </dl>
                            </section>
                        )}
                    </article>
                );
            })}
        </>
    );
}
