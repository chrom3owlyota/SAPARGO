import 'leaflet/dist/leaflet.css';
import { useEffect, useRef, useState } from 'react';
import L from 'leaflet';
import { ApiError, query, request } from '../api';
import { useLanguage } from '../i18n';
import type { Place } from '../types';
import { Icon } from './ui';

const routeCodes = ['route_not_found', 'map_rate_limited', 'network_error'];

const located = (point?: Place | null): point is Place =>
    !!point && point.latitude != null && point.longitude != null;

export function RouteMap({
    from,
    to,
    area,
    variant = 'default',
}: {
    from?: Place | null;
    to?: Place | null;
    area?: Place | null;
    variant?: 'default' | 'search';
}) {
    const ref = useRef<HTMLDivElement>(null);
    const { language, t } = useLanguage();
    const [message, setMessage] = useState('');
    const [routeMessage, setRouteMessage] = useState('');
    const retryRoute = useRef<(() => void) | null>(null);
    const [routing, setRouting] = useState(false);
    const [attempt, setAttempt] = useState(0);
    const [info, setInfo] = useState<{ distance: number; duration: number } | null>(null);
    const points = area ? [area].filter(located) : [from, to].filter(located);
    const routable = !area && located(from) && located(to);
    const signature = JSON.stringify([from, to, area]);
    useEffect(() => {
        setInfo(null);
        setMessage('');
        setRouteMessage('');
        setRouting(false);
        if (!ref.current || (!points.length && variant !== 'search')) return;
        let map: L.Map;
        try {
            map = L.map(ref.current, {
                zoomAnimation: false,
                zoomControl: variant !== 'search',
                scrollWheelZoom: variant !== 'search',
            }).setView([41.6, 74.7], 6);
            if (variant === 'search') L.control.zoom({ position: 'topright' }).addTo(map);
        } catch {
            setMessage('mapWidget.map_load_failed');
            return;
        }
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
                color: variant === 'search' ? (index ? '#201d19' : '#bc4616') : '#fff',
                weight: variant === 'search' ? 4 : 2,
                fillColor:
                    variant === 'search' ? (index ? '#201d19' : '#fff') : index ? '#c62828' : '#2e7d32',
                fillOpacity: 1,
            })
                .bindTooltip(label)
                .addTo(map);
        });
        const fit = (bounds: L.LatLngBounds, maxZoom?: number) => {
            if (!bounds.isValid()) return;
            const expanded = !!ref.current?.closest('.search-page--map');
            map.fitBounds(bounds, {
                paddingTopLeft:
                    variant === 'search'
                        ? document.documentElement.dataset.layout === 'desktop'
                            ? [440, 40]
                            : [30, 65]
                        : [30, 30],
                paddingBottomRight: [30, variant === 'search' ? (expanded ? 120 : 35) : 30],
                maxZoom,
            });
        };
        let visibleBounds = L.latLngBounds(markers.map((marker) => marker.getLatLng()));
        let visibleZoom: number | undefined = area ? 12 : points.length === 1 ? 11 : 15;
        fit(visibleBounds, visibleZoom);
        let controller: AbortController | undefined;
        let line: L.GeoJSON | undefined;
        const loadRoute = () => {
            controller?.abort();
            const current = new AbortController();
            controller = current;
            setRouteMessage('');
            setRouting(true);
            void request<{ geometry: GeoJSON.Geometry; distanceMeters: number; durationSeconds: number }>(
                query('/api/maps/route', {
                    fromLatitude: from!.latitude,
                    fromLongitude: from!.longitude,
                    toLatitude: to!.latitude,
                    toLongitude: to!.longitude,
                }),
                { signal: current.signal },
            )
                .then((route) => {
                    if (current.signal.aborted) return;
                    line?.remove();
                    line = L.geoJSON(route.geometry, {
                        style: {
                            color: variant === 'search' ? '#bc4616' : '#197b69',
                            weight: 5,
                            opacity: variant === 'search' ? 0.95 : 0.85,
                        },
                    }).addTo(map);
                    visibleBounds = line.getBounds();
                    visibleZoom = undefined;
                    fit(visibleBounds, visibleZoom);
                    setInfo({
                        distance: Math.round(route.distanceMeters / 1000),
                        duration: Math.max(1, Math.round(route.durationSeconds / 60)),
                    });
                })
                .catch((error) => {
                    if (current.signal.aborted) return;
                    const code = error instanceof ApiError ? error.code : '';
                    setRouteMessage(
                        routeCodes.includes(code) ? `mapWidget.${code}` : 'mapWidget.routeFailed',
                    );
                })
                .finally(() => {
                    if (!current.signal.aborted) setRouting(false);
                });
        };
        retryRoute.current = routable ? loadRoute : null;
        if (routable) loadRoute();
        let fitTimer: ReturnType<typeof setTimeout> | undefined;
        const observer = new ResizeObserver(() => {
            map.invalidateSize({ animate: false });
            if (variant === 'search') {
                clearTimeout(fitTimer);
                // Keep tile sizing responsive, then refit once the sheet stops moving.
                fitTimer = setTimeout(() => fit(visibleBounds, visibleZoom), 90);
            }
        });
        observer.observe(ref.current);
        const frame = requestAnimationFrame(() => map.invalidateSize({ animate: false }));
        return () => {
            controller?.abort();
            retryRoute.current = null;
            cancelAnimationFrame(frame);
            clearTimeout(fitTimer);
            observer.disconnect();
            map.remove();
        };
    }, [signature, language, attempt, points.length, variant]);
    const title = area?.label || [from?.label, to?.label].filter(Boolean).join(' → ');
    return (
        <div className="map-details">
            <h3 className="map-details__title">{t(area ? 'freeTransport.area' : 'mapWidget.routeTitle')}</h3>
            {title && <p className="map-points">{title}</p>}
            {points.length || variant === 'search' ? (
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
            {routeMessage && (
                <div className="map-message map-message--route" role="status">
                    <span>{t(routeMessage)}</span>
                    <button type="button" className="sg-link-btn" onClick={() => retryRoute.current?.()}>
                        {t('states.retry')}
                    </button>
                </div>
            )}
            {message && (
                <div className="map-message" role="status">
                    <span>{t(message)}</span>
                    <button
                        type="button"
                        className="sg-link-btn"
                        onClick={() => setAttempt((value) => value + 1)}
                    >
                        {t('states.retry')}
                    </button>
                </div>
            )}
        </div>
    );
}
