import { initRoutePicker, showSavedRoute, getLanguage, setLanguage } from './map.js';

const pickerEl = document.getElementById('route-picker');
const jsonEl = document.getElementById('points-json');
const detailsLink = document.getElementById('details-link');
const detailsSection = document.getElementById('details-section');
const savedRouteEl = document.getElementById('saved-route');

document.documentElement.lang = getLanguage();
for (const button of document.querySelectorAll('[data-language]')) {
    button.classList.toggle('is-active', button.dataset.language === getLanguage());
    button.addEventListener('click', () => {
        setLanguage(button.dataset.language);
        window.location.reload();
    });
}

initRoutePicker(pickerEl, {
    onChange(points) {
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
});

const saved = new URLSearchParams(window.location.search).get('saved');
if (saved) {
    try {
        const points = JSON.parse(saved);
        if (points?.from && points?.to) {
            detailsSection.hidden = false;
            showSavedRoute(savedRouteEl, points.from, points.to);
            detailsSection.scrollIntoView();
        }
    } catch {

    }
}