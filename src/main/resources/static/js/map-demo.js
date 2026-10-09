import { initRoutePicker, showSavedRoute, getLanguage, setLanguage } from './map.js';

const pickerEl = document.getElementById('route-picker');
const jsonEl = document.getElementById('points-json');
const detailsLink = document.getElementById('details-link');
const detailsSection = document.getElementById('details-section');
const savedRouteEl = document.getElementById('saved-route');

const params = new URLSearchParams(window.location.search);
let currentPoints = readPoints(params.get('picked'));

document.documentElement.lang = getLanguage();
for (const button of document.querySelectorAll('[data-language]')) {
    button.classList.toggle('is-active', button.dataset.language === getLanguage());
    button.addEventListener('click', () => {
        setLanguage(button.dataset.language);
        const url = new URL(window.location.href);
        if (currentPoints) {
            url.searchParams.set('picked', JSON.stringify(currentPoints));
        } else {
            url.searchParams.delete('picked');
        }
        window.location.assign(url.toString());
    });
}

const picker = initRoutePicker(pickerEl, { onChange: showPoints });
if (currentPoints) {
    picker.setPoints(currentPoints.from, currentPoints.to);
    showPoints(currentPoints);
}

const saved = readPoints(params.get('saved'));
if (saved) {
    detailsSection.hidden = false;
    showSavedRoute(savedRouteEl, saved.from, saved.to);
    detailsSection.scrollIntoView();
}

function showPoints(points) {
    currentPoints = points;
    if (!points) {
        jsonEl.textContent = 'Выберите обе точки';
        detailsLink.hidden = true;
        return;
    }
    jsonEl.textContent = JSON.stringify(points, null, 2);

    const url = new URL(window.location.href);
    url.search = new URLSearchParams({ saved: JSON.stringify(points) }).toString();
    detailsLink.href = url.toString();
    detailsLink.hidden = false;
}

function readPoints(value) {
    if (!value) {
        return null;
    }
    try {
        const points = JSON.parse(value);
        return points?.from && points?.to ? points : null;
    } catch {
        return null;
    }
}