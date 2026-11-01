import 'leaflet/dist/leaflet.css';
import { useEffect, useRef, useState } from 'react';
import L from 'leaflet';
import { query, request } from '../api';
import { useLanguage } from '../i18n';
import type { Place } from '../types';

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
    const [info, setInfo] = useState<{ distance: number; duration: number } | null>(null);
    const signature = JSON.stringify([from, to, area]);
    useEffect(() => {
        setInfo(null);
        setMessage('');
        if (!ref.current) return;
        const points = area ? [area] : [from, to].filter((point): point is Place => !!point);
        if (!points.length || points.some((point) => point.latitude == null || point.longitude == null))
            return;
        const map = L.map(ref.current, { zoomAnimation: false }).setView([41.6, 74.7], 6);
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
            maxZoom: area ? 12 : 15,
        });
        if (!area && from && to) {
            void request<{ geometry: GeoJSON.Geometry; distanceMeters: number; durationSeconds: number }>(
                query('/api/maps/route', {
                    fromLatitude: from.latitude,
                    fromLongitude: from.longitude,
                    toLatitude: to.latitude,
                    toLongitude: to.longitude,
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
                .catch(() => {
                    if (!controller.signal.aborted) setMessage('mapWidget.routeUnavailable');
                });
        }
        const observer = new ResizeObserver(() => map.invalidateSize({ animate: false }));
        observer.observe(ref.current);
        return () => {
            controller.abort();
            observer.disconnect();
            map.remove();
        };
    }, [signature, language]);
    return (
        <div className="map-details">
            <h3 className="map-details__title">{t(area ? 'freeTransport.area' : 'mapWidget.routeTitle')}</h3>
            <p className="map-points">{area?.label || `${from?.label || ''} → ${to?.label || ''}`}</p>
            <div className="map-canvas" ref={ref} />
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
                <p className="map-message" role="status">
                    {t(message)}
                </p>
            )}
        </div>
    );
}
