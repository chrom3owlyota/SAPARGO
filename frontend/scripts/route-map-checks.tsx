import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { LanguageProvider } from '../src/i18n';
import { RouteMap } from '../src/components/RouteMap';
import ru from '../src/i18n/ru.json';
import kg from '../src/i18n/kg.json';

async function settle(condition: () => boolean) {
    for (let n = 0; n < 100 && !condition(); n++)
        await act(async () => {
            await new Promise((resolve) => setTimeout(resolve, 10));
        });
    assert.ok(condition(), `Expected UI state did not appear: ${document.body.textContent}`);
}

const from = {
    label: 'Бишкек',
    localityKey: 'bishkek',
    localityName: 'Бишкек',
    latitude: 42.87,
    longitude: 74.59,
};
const to = { label: 'Ош', localityKey: 'osh', localityName: 'Ош', latitude: 40.51, longitude: 72.8 };
const route = {
    geometry: {
        type: 'LineString',
        coordinates: [
            [74.59, 42.87],
            [72.8, 40.51],
        ],
    },
    distanceMeters: 600000,
    durationSeconds: 36000,
};

export async function run() {
    assert.ok(ru.mapWidget.routeFailed);
    assert.ok(kg.mapWidget.routeFailed);
    let status = 503;
    let code = 'map_unavailable';
    let routeCalls = 0;
    globalThis.fetch = async (input) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/maps/route') {
            routeCalls++;
            if (status !== 200) return Response.json({ code }, { status });
            return Response.json(route);
        }
        throw new Error(`Unexpected request ${url}`);
    };

    const root = createRoot(document.getElementById('root')!);
    const text = () => document.body.textContent || '';
    const markers = () => document.querySelectorAll('path.leaflet-interactive').length;
    try {
        await act(async () =>
            root.render(
                <LanguageProvider>
                    <RouteMap from={from} to={to} />
                </LanguageProvider>,
            ),
        );
        await settle(() => text().includes(ru.mapWidget.routeFailed));
        assert.ok(!text().includes(ru.mapWidget.map_unavailable), 'Route error must not blame the whole map');
        assert.ok(!text().includes(ru.mapWidget.map_load_failed));
        assert.ok(document.querySelector('.map-canvas.leaflet-container'), 'Map stays on screen');
        assert.equal(markers(), 2, 'Both points stay on the map');
        const mapElement = document.querySelector('.map-canvas');

        status = 200;
        const retry = document.querySelector<HTMLButtonElement>('.map-message--route button');
        assert.ok(retry, 'Route retry button');
        await act(async () => retry.click());
        await settle(
            () => !!document.querySelector('.map-info') && !text().includes(ru.mapWidget.routeFailed),
        );
        assert.equal(routeCalls, 2);
        assert.equal(document.querySelector('.map-canvas'), mapElement, 'Retry reuses the loaded map');
        assert.equal(markers(), 3, 'Route line is added next to both points');
        assert.ok(text().includes('600'), 'Distance is shown after retry');
        assert.equal(document.querySelector('.map-message'), null);

        status = 422;
        code = 'route_not_found';
        await act(async () =>
            root.render(
                <LanguageProvider>
                    <RouteMap from={from} to={{ ...to, latitude: 40.52 }} />
                </LanguageProvider>,
            ),
        );
        await settle(() => text().includes(ru.mapWidget.route_not_found));
        assert.ok(!text().includes(ru.mapWidget.routeFailed));
    } finally {
        await act(async () => root.unmount());
    }
}