import { apiRequest } from './api.js';
import { t, has, getLanguage } from './i18n.js';

const KYRGYZSTAN_CENTER = [41.6, 74.7];
const ROUTE_COLOR = '#197b69';

function text(key) {
    return t(`mapWidget.${key}`);
}

function errorText(error) {
    const code = typeof error === 'string' ? error : error?.code;
    return text(code && has(`mapWidget.${code}`) ? code : 'unknown_error');
}

function element(tag, className, content) {
    const el = document.createElement(tag);
    if (className) el.className = className;
    if (content !== undefined) el.textContent = content;
    return el;
}

function showMessage(messageEl, message) {
    messageEl.textContent = message;
    messageEl.hidden = !message;
}

function formatDistance(meters) {
    const km = meters / 1000;
    const value = km >= 10 ? Math.round(km) : km.toFixed(1);
    return `${value} ${text('km')}`;
}

function formatDuration(seconds) {
    const totalMinutes = Math.max(1, Math.round(seconds / 60));
    const hours = Math.floor(totalMinutes / 60);
    const minutes = totalMinutes % 60;
    if (hours === 0) return `${minutes} ${text('minutes')}`;
    if (minutes === 0) return `${hours} ${text('hours')}`;
    return `${hours} ${text('hours')} ${minutes} ${text('minutes')}`;
}

function toLocation(place) {
    return {
        label: place.label,
        latitude: place.latitude,
        longitude: place.longitude,
        localityKey: place.localityKey,
        localityName: place.localityName
    };
}

function createMap(mapEl, messageEl) {
    if (!window.L) {
        mapEl.hidden = true;
        showMessage(messageEl, text('map_load_failed'));
        return null;
    }
    const map = L.map(mapEl, { zoomAnimation: false }).setView(KYRGYZSTAN_CENTER, 6);
    const tiles = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
            + ' · <a href="https://project-osrm.org/">OSRM</a>'
    }).addTo(map);

    let tilesWarningShown = false;
    tiles.on('tileerror', () => {
        if (!tilesWarningShown) {
            tilesWarningShown = true;
            showMessage(messageEl, text('tiles_failed'));
        }
    });
    return map;
}

function pointMarker(point, letter, color) {
    const tooltip = element('span', '', `${letter}: ${point.label}`);
    return L.circleMarker([point.latitude, point.longitude], {
        radius: 9, color: '#ffffff', weight: 2, fillColor: color, fillOpacity: 1
    }).bindTooltip(tooltip, { permanent: false });
}

async function drawRoute(view, from, to) {
    if (!view.map) return;

    view.layers.clearLayers();
    showMessage(view.messageEl, '');

    const markerA = pointMarker(from, 'А', '#2e7d32').addTo(view.layers);
    const markerB = pointMarker(to, 'Б', '#c62828').addTo(view.layers);
    const pointsBounds = L.latLngBounds([markerA.getLatLng(), markerB.getLatLng()]);
    view.map.fitBounds(pointsBounds, { padding: [30, 30], maxZoom: 15, animate: false });

    view.infoEl.textContent = text('routeLoading');

    view.requestNumber += 1;
    const myNumber = view.requestNumber;

    try {
        const params = new URLSearchParams({
            fromLatitude: from.latitude,
            fromLongitude: from.longitude,
            toLatitude: to.latitude,
            toLongitude: to.longitude
        });
        const route = await apiRequest(`/api/maps/route?${params}`);
        if (myNumber !== view.requestNumber) return;

        const line = L.geoJSON(route.geometry, {
            style: { color: ROUTE_COLOR, weight: 5, opacity: 0.85 }
        }).addTo(view.layers);
        view.map.fitBounds(line.getBounds(), { padding: [30, 30], animate: false });

        view.infoEl.textContent = `${text('distance')}: ${formatDistance(route.distanceMeters)} · `
            + `${text('duration')}: ${formatDuration(route.durationSeconds)}`;
    } catch (error) {
        if (myNumber !== view.requestNumber) return;
        view.infoEl.textContent = text('routeUnavailable');
        showMessage(view.messageEl, errorText(error));
    }
}

function clearRoute(view) {
    view.requestNumber += 1;
    if (view.layers) view.layers.clearLayers();
    view.infoEl.textContent = '';
}

function createPointField(titleKey, onSelect, onClear) {
    const field = element('div', 'map-field');
    const inputId = `map-input-${titleKey}-${Math.random().toString(36).slice(2, 8)}`;

    const label = element('label', 'map-field__label', text(titleKey));
    label.htmlFor = inputId;

    const row = element('div', 'map-field__row');
    const input = element('input');
    input.id = inputId;
    input.type = 'search';
    input.autocomplete = 'off';
    input.maxLength = 200;
    input.placeholder = text('placeholder');

    const button = element('button', 'map-button', text('search'));
    button.type = 'button';
    row.append(input, button);

    const hint = element('p', 'map-hint');
    hint.hidden = true;
    const results = element('ul', 'map-results');
    const selected = element('p', 'map-selected');
    selected.hidden = true;

    field.append(label, row, hint, results, selected);

    function showSelected(place) {
        selected.textContent = `${text('selected')}: ${place.label} · ${text('locality')}: ${place.localityName}`;
        selected.hidden = false;
    }

    function choose(place) {
        results.replaceChildren();
        showMessage(hint, '');
        input.value = place.label;
        showSelected(place);
        onSelect(toLocation(place));
    }

    async function search() {
        const query = input.value.trim();
        results.replaceChildren();
        if (query.length < 2) {
            showMessage(hint, text('query_too_short'));
            return;
        }

        button.disabled = true;
        button.textContent = text('searching');
        showMessage(hint, '');
        try {
            const params = new URLSearchParams({ q: query, language: getLanguage() });
            const data = await apiRequest(`/api/maps/places?${params}`);
            const items = Array.isArray(data?.items) ? data.items : [];
            if (items.length === 0) {
                showMessage(hint, text('nothing_found'));
                return;
            }
            showMessage(hint, text('chooseResult'));
            for (const place of items) {
                const item = element('li');
                const choice = element('button', 'map-result');
                choice.type = 'button';
                choice.append(element('span', '', place.label),
                    element('small', '', `${text('locality')}: ${place.localityName}`));
                choice.addEventListener('click', () => choose(place));
                item.append(choice);
                results.append(item);
            }
        } catch (error) {
            showMessage(hint, errorText(error));
        } finally {
            button.disabled = false;
            button.textContent = text('search');
        }
    }

    button.addEventListener('click', search);
    input.addEventListener('keydown', event => {
        if (event.key === 'Enter') {
            event.preventDefault();
            search();
        }
    });
    input.addEventListener('input', () => {
        if (!selected.hidden) {
            selected.hidden = true;
            onClear();
        }
    });

    return {
        element: field,
        setValue(place) {
            input.value = place.label;
            showSelected(place);
        }
    };
}

export function initRoutePicker(container, options = {}) {
    const points = { from: null, to: null };

    const fromField = createPointField('from', place => update('from', place), () => update('from', null));
    const toField = createPointField('to', place => update('to', place), () => update('to', null));

    const mapEl = element('div', 'map-canvas');
    const infoEl = element('p', 'map-info');
    const messageEl = element('p', 'map-message');
    messageEl.hidden = true;
    messageEl.setAttribute('role', 'alert');

    const wrapper = element('div', 'map-picker');
    wrapper.append(fromField.element, toField.element, mapEl, infoEl, messageEl);
    container.replaceChildren(wrapper);

    const map = createMap(mapEl, messageEl);
    const view = { map, layers: map ? L.layerGroup().addTo(map) : null, infoEl, messageEl, requestNumber: 0 };

    function update(which, place) {
        points[which] = place;
        if (points.from && points.to) {
            drawRoute(view, points.from, points.to);
        } else {
            clearRoute(view);
            if (view.map && points.from) {
                pointMarker(points.from, 'А', '#2e7d32').addTo(view.layers);
                view.map.setView([points.from.latitude, points.from.longitude], 13);
            }
            if (view.map && points.to) {
                pointMarker(points.to, 'Б', '#c62828').addTo(view.layers);
                view.map.setView([points.to.latitude, points.to.longitude], 13);
            }
        }
        if (typeof options.onChange === 'function') {
            options.onChange(getPoints());
        }
    }

    function getPoints() {
        if (!points.from || !points.to) return null;
        return { from: { ...points.from }, to: { ...points.to } };
    }

    function setPoints(from, to) {
        if (from) { points.from = toLocation(from); fromField.setValue(from); }
        if (to) { points.to = toLocation(to); toField.setValue(to); }
        if (points.from && points.to) drawRoute(view, points.from, points.to);
    }

    return { getPoints, setPoints };
}

const savedViews = new WeakMap();

export function showSavedPlace(container, place) {
    savedViews.get(container)?.();
    const wrapper = element('div', 'map-details');
    const mapEl = element('div', 'map-canvas');
    const messageEl = element('p', 'map-message');
    messageEl.hidden = true;
    messageEl.setAttribute('role', 'alert');
    wrapper.append(element('h3', 'map-details__title', t('freeTransport.area')),
        element('p', 'map-points', place.label), mapEl, messageEl);
    container.replaceChildren(wrapper);
    const map = createMap(mapEl, messageEl);
    if (!map) return;
    pointMarker(place, t('freeTransport.area'), ROUTE_COLOR).addTo(map);
    map.setView([place.latitude, place.longitude], 12);
    let disposed = false;
    const destroy = () => {
        if (disposed) return;
        disposed = true;
        map.remove();
        savedViews.delete(container);
    };
    savedViews.set(container, destroy);
    return destroy;
}

export function showSavedRoute(container, from, to) {
    savedViews.get(container)?.();
    const wrapper = element('div', 'map-details');
    wrapper.append(element('h3', 'map-details__title', text('routeTitle')));

    const list = element('ul', 'map-points');
    for (const [letter, point] of [['А', from], ['Б', to]]) {
        const item = element('li');
        item.append(
            element('strong', '', `${letter}: ${point.label}`),
            element('small', '', `${text('locality')}: ${point.localityName} · `
                + `${Number(point.latitude).toFixed(5)}, ${Number(point.longitude).toFixed(5)}`)
        );
        list.append(item);
    }

    const mapEl = element('div', 'map-canvas');
    const infoEl = element('p', 'map-info');
    const messageEl = element('p', 'map-message');
    messageEl.hidden = true;
    messageEl.setAttribute('role', 'alert');

    wrapper.append(list, mapEl, infoEl, messageEl);
    container.replaceChildren(wrapper);

    const map = createMap(mapEl, messageEl);
    if (!map) {
        infoEl.textContent = text('routeUnavailable');
        return;
    }
    const view = { map, layers: L.layerGroup().addTo(map), infoEl, messageEl, requestNumber: 0 };
    drawRoute(view, from, to);
    const destroy = () => {
        if (!view.map) return;
        view.requestNumber += 1;
        view.map = null;
        map.remove();
        savedViews.delete(container);
    };
    savedViews.set(container, destroy);
    return destroy;
}

