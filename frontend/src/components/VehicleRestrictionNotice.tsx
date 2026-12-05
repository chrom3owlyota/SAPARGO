import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { DateTime, Icon } from './ui';

export function VehicleRestrictionNotice({ action }: { action?: 'publish' | 'offer' }) {
    const { account } = useSession();
    const { t } = useLanguage();
    const restriction = account?.vehicleRestriction;
    if (!account?.vehicle || !restriction) return null;
    return (
        <div className="sg-alert sg-alert--warning vehicle-restriction" role="status">
            <Icon name="warning" size={20} />
            <div>
                <strong>{t('vehicleRestriction.title')}</strong>
                <span>{t(action ? `vehicleRestriction.${action}` : 'vehicleRestriction.text')}</span>
                {restriction.reason && (
                    <span>
                        {t('vehicleRestriction.reason')}: {restriction.reason}
                    </span>
                )}
                {restriction.restrictedAt && (
                    <span className="vehicle-restriction__since">
                        {t('vehicleRestriction.since')} <DateTime value={restriction.restrictedAt} />
                    </span>
                )}
            </div>
        </div>
    );
}
