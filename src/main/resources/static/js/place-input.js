import { services } from './services.js';
import { getLanguage, setText, translate } from './i18n.js';
import { h } from './ui.js';

export function bindPlaceInput(input, { onChange } = {}) {
    input.setAttribute('autocomplete', 'off');
    let requestNumber = 0;
    const button = h('button', { type: 'button', class: 'sg-btn sg-btn--outline sg-btn--sm', i18n: 'places.search' });
    const results = h('ul', { class: 'sg-place-results' });
    const status = h('div', { class: 'sg-place-status', role: 'status', 'aria-live': 'polite', hidden: true });
    const controls = h('div', { class: 'sg-place-search' }, button, status, results);
    const inputWrapper = input.closest('.sg-input-icon');
    if (inputWrapper) inputWrapper.after(controls);
    else input.after(controls);
    translate(controls);

    async function search() {
        const query = input.value.trim();
        const number = ++requestNumber;
        results.replaceChildren();
        status.hidden = false;
        if (query.length < 2) { setText(status, 'places.minLength'); return; }
        button.disabled = true;
        setText(status, 'places.loading');
        try {
            const { items } = await services.searchPlaces(query, getLanguage());
            if (number !== requestNumber) return;
            status.hidden = items.length > 0;
            if (!items.length) setText(status, 'places.notFound', { query });
            results.replaceChildren(...items.map(place => {
                const choose = h('button', { type: 'button', class: 'sg-place-choice', text: place.label });
                choose.addEventListener('click', () => {
                    ++requestNumber;
                    setPlace(input, place);
                    results.replaceChildren();
                    status.hidden = true;
                    onChange?.(place);
                    input.dispatchEvent(new Event('change', { bubbles: true }));
                });
                return h('li', {}, choose);
            }));
        } catch {
            if (number === requestNumber) setText(status, 'places.error');
        } finally {
            if (number === requestNumber) button.disabled = false;
        }
    }
    input.addEventListener('input', () => {
        ++requestNumber;
        button.disabled = false;
        input.place = null;
        results.replaceChildren();
        status.hidden = true;
        onChange?.(null);
    });
    input.addEventListener('keydown', event => {
        if (event.key === 'Enter') { event.preventDefault(); search(); }
    });
    button.addEventListener('click', search);
    document.addEventListener('sapargo:language', () => {
        ++requestNumber;
        button.disabled = false;
        results.replaceChildren();
        status.hidden = true;
    });
}

export function setPlace(input, place) {
    input.value = place?.label || '';
    input.place = place || null;
}

export function getPlace(input) {
    return input.place && input.place.label === input.value ? input.place : null;
}