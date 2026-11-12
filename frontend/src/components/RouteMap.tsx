import 'leaflet/dist/leaflet.css';
import { useEffect, useRef, useState } from 'react';
import L from 'leaflet';
import { ApiError, query, request } from '../api';
import { hasTranslation, useLanguage } from '../i18n';
import type { Place } from '../types';
import { Icon } from './ui';

const located = (point?: Place | null): point is Place =>
    !!point && point.latitude != null && point.longitude != null;

export function RouteMap({
    from,
    to,
    area,
}: {
    from?: Place | null;
    to?: Place | null;
    area?: Place | null;
}) {
    const ref = useRef<HTMLDivElement>(null);
    const { language, t } = useLanguage();
    const [message, setMessage] = useState('');
    const [routing, setRouting] = useState(false);
    const [attempt, setAttempt] = useState(0);
    const [info, setInfo] = useState<{ distance: number; duration: number } | null>(null);
    const points = area ? [area].filter(located) : [from, to].filter(located);
    const routable = !area && located(from) && located(to);
    const signature = JSON.stringify([from, to, area]);
    useEffect(() => {
        setInfo(null);
        setMessage('');
        setRouting(false);
        if (!ref.current || !points.length) return;
        let map: L.Map;
        try {
            map = L.map(ref.current, { zoomAnimation: false }).setView([41.6, 74.7], 6);
        } catch {
            setMessage('mapWidget.map_load_failed');
            return;
        }
        const controller = new AbortController();
        L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
            maxZoom: 19,
            attribution:
                '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> · <a href="https://project-osrm.org/">OSRM</a>',
        })
            .on('tileerror', () => setMessage('mapWidget.tiles_failed'))
            .addTo(map);
        const markers = points.map((point, index) => {
            const label = document.createElement('span');
            label.textContent = point.label;
            return L.circleMarker([point.latitude!, point.longitude!], {
                radius: 9,
                color: '#fff',
                weight: 2,
                fillColor: index ? '#c62828' : '#2e7d32',
                fillOpacity: 1,
            })
                .bindTooltip(label)
                .addTo(map);
        });
        map.fitBounds(L.latLngBounds(markers.map((marker) => marker.getLatLng())), {
            padding: [30, 30],
            maxZoom: area ? 12 : points.length === 1 ? 11 : 15,
        });
        if (routable) {
            setRouting(true);
            void request<{ geometry: GeoJSON.Geometry; distanceMeters: number; durationSeconds: number }>(
                query('/api/maps/route', {
                    fromLatitude: from!.latitude,
                    fromLongitude: from!.longitude,
                    toLatitude: to!.latitude,
                    toLongitude: to!.longitude,
                }),
                { signal: controller.signal },
            )
                .then((route) => {
                    if (controller.signal.aborted) return;
                    const line = L.geoJSON(route.geometry, {
                        style: { color: '#197b69', weight: 5, opacity: 0.85 },
                    }).addTo(map);
                    map.fitBounds(line.getBounds(), { padding: [30, 30] });
                    setInfo({
                        distance: Math.round(route.distanceMeters / 1000),
                        duration: Math.max(1, Math.round(route.durationSeconds / 60)),
                    });
                })
                .catch((error) => {
                    if (controller.signal.aborted) return;
                    const code = error instanceof ApiError ? `mapWidget.${error.code}` : '';
                    setMessage(code && hasTranslation(code) ? code : 'mapWidget.routeUnavailable');
                })
                .finally(() => {
                    if (!controller.signal.aborted) setRouting(false);
                });
        }
        const observer = new ResizeObserver(() => map.invalidateSize({ animate: false }));
        observer.observe(ref.current);
        const frame = requestAnimationFrame(() => map.invalidateSize({ animate: false }));
        return () => {
            controller.abort();
            cancelAnimationFrame(frame);
            observer.disconnect();
            map.remove();
        };
    }, [signature, language, attempt, points.length]);
    const title = area?.label || [from?.label, to?.label].filter(Boolean).join(' → ');
    return (
        <div className="map-details">
            <h3 className="map-details__title">{t(area ? 'freeTransport.area' : 'mapWidget.routeTitle')}</h3>
            {title && <p className="map-points">{title}</p>}
            {points.length ? (
                <div className="map-canvas" ref={ref} />
            ) : (
                <div className="map-empty" role="status">
                    <Icon name="map" size={22} />
                    <p>{t(area ? 'mapWidget.chooseArea' : 'mapWidget.choosePoints')}</p>
                </div>
            )}
            {routing && (
                <p className="map-info" role="status">
                    {t('mapWidget.routeLoading')}
                </p>
            )}
            {!area && points.length === 1 && (
                <p className="map-info sg-muted">{t('mapWidget.chooseSecond')}</p>
            )}
            {info && (
                <p className="map-info">
                    {t('mapWidget.distance')}: {info.distance} {t('mapWidget.km')} · {t('mapWidget.duration')}
                    :{' '}
                    {info.duration >= 60
                        ? t('date.durationHours', { count: Math.floor(info.duration / 60) })
                        : ''}{' '}
                    {info.duration % 60 || info.duration < 60
                        ? t('date.durationMinutes', { count: info.duration % 60 })
                        : ''}
                </p>
            )}
            {message && (
                <div className="map-message" role="status">
                    <span>{t(message)}</span>
                    {message !== 'mapWidget.tiles_failed' && (
                        <button
                            type="button"
                            className="sg-link-btn"
                            onClick={() => setAttempt((value) => value + 1)}
                        >
                            {t('states.retry')}
                        </button>
                    )}
                </div>
            )}
        </div>
    );
}