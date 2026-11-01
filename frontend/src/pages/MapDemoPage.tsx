import { useState } from 'react';
import { useLanguage } from '../i18n';
import { PlaceInput, emptyPlace } from '../components/PlaceInput';
import { RouteMap } from '../components/RouteMap';
import { Field } from '../components/ui';

export default function MapDemoPage() {
    const { t } = useLanguage();
    const [from, setFrom] = useState(emptyPlace);
    const [to, setTo] = useState(emptyPlace);
    return (
        <div className="sg-page sg-container">
            <h1>{t('mapWidget.routeTitle')}</h1>
            <div className="sg-card account-form__card">
                <div className="account-form__group">
                    <Field id="map-from" label="search.from">
                        <PlaceInput id="map-from" value={from} onChange={setFrom} />
                    </Field>
                    <Field id="map-to" label="search.to">
                        <PlaceInput id="map-to" value={to} onChange={setTo} />
                    </Field>
                </div>
                <RouteMap from={from.place} to={to.place} />
            </div>
        </div>
    );
}
