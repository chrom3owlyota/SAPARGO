import { useLanguage, hasTranslation } from '../i18n';
import { DateTime } from '../components/ui';

import type { AdminAction } from './types';

export function ActionRows({ items }: { items: AdminAction[] }) {
    const { t } = useLanguage();
    return (
        <>
            {items.map((item) => (
                <article className="admin-history" key={item.id}>
                    <h3>{t(`admin.actions.${item.action}`)}</h3>
                    <p>
                        {item.admin.name} · <DateTime value={item.createdAt} />
                    </p>
                    <p>
                        {item.action === 'COMPLAINT_REVIEWED'
                            ? t('complaints.status.IN_REVIEW')
                            : item.reason}
                    </p>
                    <p>{t(`admin.kinds.${item.targetKind || item.targetType}`)}</p>
                    <details>
                        <summary>{t('admin.changes')}</summary>
                        <dl>
                            {Object.entries(item.changes).map(([key, value]) => (
                                <div key={key}>
                                    <dt>{t(`admin.changeFields.${key}`)}</dt>
                                    <dd>
                                        {value && typeof value === 'object'
                                            ? Object.entries(value).map(([name, entry]) => (
                                                  <span key={name}>
                                                      {t(`admin.changeFields.${name}`)}:{' '}
                                                      {typeof entry === 'string' &&
                                                      hasTranslation(`moderation.statuses.${entry}`)
                                                          ? t(`moderation.statuses.${entry}`)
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
            ))}
        </>
    );
}
