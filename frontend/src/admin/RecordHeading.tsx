import type { ReactNode } from 'react';
import { Icon } from '../components/ui';
import { useLanguage } from '../i18n';

export function RecordHeading({
    kind,
    icon,
    reference,
    title,
    status,
}: {
    kind: string;
    icon: string;
    reference?: ReactNode;
    title: ReactNode;
    status?: ReactNode;
}) {
    const { t } = useLanguage();
    return (
        <header className="aw-heading">
            <div className="aw-record-meta">
                <span>{t('adminWorkspace.records.' + kind)}</span>
                {reference && <span>{reference}</span>}
            </div>
            <div className="aw-heading-main">
                <span className="aw-avatar" aria-hidden="true">
                    <Icon name={icon} size={20} />
                </span>
                <div>
                    <h2>{title}</h2>
                    {status && <div className="aw-heading-status">{status}</div>}
                </div>
            </div>
        </header>
    );
}
