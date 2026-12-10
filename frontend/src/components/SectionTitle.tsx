import type { ReactNode } from 'react';
import { useLocation, useSearchParams } from 'react-router';
import { useLanguage } from '../i18n';
import { sectionBackPath } from '../navigation/sectionReturn';
import { BackLink } from './Back';

export function SectionTitle({
    fallback,
    className = '',
    children,
}: {
    fallback: string;
    className?: string;
    children: ReactNode;
}) {
    const { t } = useLanguage();
    const location = useLocation();
    const [params] = useSearchParams();
    return (
        <div className={['section-title', className].filter(Boolean).join(' ')}>
            <BackLink
                className="sg-inline-action section-title__back"
                aria-label={t('common.back')}
                desktopArrowSize={18}
                to={sectionBackPath(params, location.pathname + location.search, fallback)}
                replace
            />
            <h1>{children}</h1>
        </div>
    );
}
