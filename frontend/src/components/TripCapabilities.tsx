import { useLanguage } from '../i18n';
import type { Trip } from '../types';
import { Icon } from './ui';

const capabilities = [
    ['allowsParcels', 'package'],
    ['allowsBaggage', 'bag'],
    ['allowsSmallCargo', 'truck'],
    ['allowsPickupAtAddress', 'pin'],
] as const;

export function TripCapabilities({ trip }: { trip: Pick<Trip, (typeof capabilities)[number][0]> }) {
    const { t } = useLanguage();
    const enabled = capabilities.filter(([key]) => trip[key]);
    if (!enabled.length) return null;
    return (
        <ul className="trip-capabilities" aria-label={t('tripCapabilities.title')}>
            {enabled.map(([key, icon]) => (
                <li key={key}>
                    <Icon name={icon} size={20} />
                    <span>{t(`tripCapabilities.${key}`)}</span>
                </li>
            ))}
        </ul>
    );
}
