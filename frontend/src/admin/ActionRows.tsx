import { useLanguage, hasTranslation } from '../i18n';
import { AdminLink } from './Workspace';
import { listingTypes } from '../promotions/api';
import { DateTime } from '../components/ui';

import type { AdminAction } from './types';

function orderedChanges(value: object): [string, unknown][] {
    if ('from' in value && 'to' in value && Object.keys(value).length === 2) {
        return [
            ['from', value.from],
            ['to', value.to],
        ];
    }
    return Object.entries(value);
}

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
        case 'LISTING': {
            const kind = Object.keys(listingTypes).find((key) => listingTypes[key] === item.targetKind);
            return kind ? '/details.html?type=' + kind + '&id=' + id : null;
        }
        default:
            return null;
    }
}
export function ActionRows({ items }: { items: AdminAction[] }) {
    const { t } = useLanguage();
    return (
        <>
            {items.map((item) => {
                const href = targetUrl(item);
                const statusKey =
                    item.targetType === 'REVIEW' ? 'adminReviews.status' : 'moderation.statuses';
                return (
                    <article className="admin-history" key={item.id}>
                        <h3>{t(`admin.actions.${item.action}`)}</h3>
                        <p>
                            {item.admin.name} · <DateTime value={item.createdAt} />
                        </p>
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
                        <details>
                            <summary>{t('admin.changes')}</summary>
                            <dl className="aw-fields">
                                {Object.entries(item.changes).map(([key, value]) => (
                                    <div key={key}>
                                        <dt>{t(`admin.changeFields.${key}`)}</dt>
                                        <dd>
                                            {value && typeof value === 'object'
                                                ? orderedChanges(value).map(([name, entry]) => (
                                                      <span className="aw-history-value" key={name}>
                                                          {t(`admin.changeFields.${name}`)}:{' '}
                                                          {typeof entry === 'string' &&
                                                          hasTranslation(`${statusKey}.${entry}`)
                                                              ? t(`${statusKey}.${entry}`)
                                                              : typeof entry === 'boolean'
                                                                ? t(entry ? 'common.yes' : 'common.no')
                                                                : String(entry)}{' '}
                                                      </span>
                                                  ))
                                                : key === 'result' && item.targetKind === 'COMPLAINT'
                                                  ? t('complaints.results.' + value)
                                                  : key === 'status' && item.targetKind === 'COMPLAINT'
                                                    ? t('complaints.status.' + value)
                                                    : String(value ?? '')}
                                        </dd>
                                    </div>
                                ))}
                            </dl>
                        </details>
                    </article>
                );
            })}
        </>
    );
}
