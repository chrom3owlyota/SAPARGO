import { services } from './services.js';
import { getLanguage, setText, translate } from './i18n.js';
import { h } from './ui.js';

const SEARCH_DELAY = 300;
const bindings = new WeakMap();
let nextId = 0;

export function bindPlaceInput(input, { onChange } = {}) {
    if (bindings.has(input)) return;
    input.maxLength = 200;
    const resultsId = `place-results-${++nextId}`;
    const button = h('button', { type: 'button', class: 'sg-link-btn', i18n: 'places.search', hidden: true });
    const results = h('ul', { id: resultsId, class: 'sg-place-results', role: 'listbox', 'data-i18n-aria': 'places.suggestions' });
    const status = h('div', { class: 'sg-place-status', role: 'status', 'aria-live': 'polite', hidden: true });
    const credit = h('a', { class: 'sg-place-credit', href: 'https://www.openstreetmap.org/copyright', target: '_blank', rel: 'noopener', text: '© OpenStreetMap' });
    const controls = h('div', { class: 'sg-place-search', hidden: true }, status, results, button, credit);
    const wrapper = h('div', { class: 'sg-place-input' });
    const inputWrapper = input.closest('.sg-input-icon') || input;
    inputWrapper.before(wrapper);
    wrapper.append(inputWrapper, controls);
    for (const [name, value] of Object.entries({ autocomplete: 'off', role: 'combobox',
        'aria-autocomplete': 'list', 'aria-expanded': 'false', 'aria-controls': resultsId })) input.setAttribute(name, value);
    translate(controls);

    let timer;
    let controller;
    let requestNumber = 0;
    let items = [];
    let activeIndex = -1;

    function cancel() {
        clearTimeout(timer);
        controller?.abort();
        controller = null;
        ++requestNumber;
    }

    function close() {
        cancel();
        items = [];
        activeIndex = -1;
        results.replaceChildren();
        controls.hidden = true;
        status.hidden = true;
        button.hidden = true;
        input.setAttribute('aria-expanded', 'false');
        input.removeAttribute('aria-activedescendant');
    }
    bindings.set(input, close);

    function open() {
        const rect = wrapper.getBoundingClientRect();
        const viewport = window.visualViewport;
        const top = viewport?.offsetTop || 0;
        const bottom = top + (viewport?.height || innerHeight);
        const below = bottom - rect.bottom;
        const above = rect.top - top;
        const upwards = below < 180 && above > below;
        controls.classList.toggle('sg-place-search--above', upwards);
        controls.style.maxHeight = `${Math.max(96, Math.min(300, (upwards ? above : below) - 12))}px`;
        controls.hidden = false;
        input.setAttribute('aria-expanded', 'true');
    }

    function choose(place) {
        setPlace(input, place);
        input.focus({ preventScroll: true });
        onChange?.(place);
        input.dispatchEvent(new Event('change', { bubbles: true }));
    }

    function highlight(index) {
        activeIndex = index;
        const choices = results.querySelectorAll('[role="option"]');
        choices.forEach((choice, position) => choice.setAttribute('aria-selected', String(position === index)));
        if (choices[index]) {
            input.setAttribute('aria-activedescendant', choices[index].id);
            choices[index].scrollIntoView({ block: 'nearest' });
        }
    }

    async function search(suggest = true) {
        close();
        const query = input.value.trim();
        if (!input.isConnected || !input.getClientRects().length || query.length < 2 || getPlace(input)) return;
        const number = requestNumber;
        controller = new AbortController();
        status.hidden = false;
        setText(status, 'places.loading');
        open();
        try {
            const data = await services.searchPlaces(query, getLanguage(), { signal: controller.signal, suggest });
            if (number !== requestNumber || input.value.trim() !== query || !wrapper.contains(document.activeElement)) return;
            if (!Array.isArray(data?.items)) throw new Error('Invalid places response');
            items = data.items;
            results.replaceChildren(...items.map((place, index) => {
                const choice = h('button', { id: `${resultsId}-${index}`, type: 'button', tabindex: '-1',
                    class: 'sg-place-choice', role: 'option', 'aria-selected': 'false', text: place.label });
                choice.addEventListener('mousedown', event => event.preventDefault());
                choice.addEventListener('click', () => choose(place));
                return h('li', { role: 'presentation' }, choice);
            }));
            status.hidden = items.length > 0;
            button.hidden = items.length > 0;
            if (!items.length) setText(status, 'places.notFound', { query });
            open();
        } catch (error) {
            if (number !== requestNumber || error.name === 'AbortError') return;
            setText(status, error.code === 'map_rate_limited' ? 'places.rateLimited' : 'places.error');
            status.hidden = false;
            button.hidden = false;
        }
    }

    function schedule() {
        close();
        if (input.value.trim().length >= 2 && !getPlace(input)) timer = setTimeout(search, SEARCH_DELAY);
    }
    input.addEventListener('input', event => {
        input.place = null;
        close();
        onChange?.(null);
        if (!event.isComposing) schedule();
    });
    input.addEventListener('compositionend', schedule);
    input.addEventListener('focus', schedule);
    input.addEventListener('keydown', event => {
        if (event.isComposing) return;
        if (event.key === 'Escape') {
            if (!controls.hidden) { event.preventDefault(); event.stopPropagation(); }
            close();
        } else if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
            event.preventDefault();
            if (items.length) highlight(activeIndex < 0 ? (event.key === 'ArrowDown' ? 0 : items.length - 1)
                : (activeIndex + (event.key === 'ArrowDown' ? 1 : -1) + items.length) % items.length);
            else search();
        } else if (event.key === 'Enter' && !getPlace(input)) {
            event.preventDefault();
            if (activeIndex >= 0) choose(items[activeIndex]);
            else search();
        }
    });
    wrapper.addEventListener('focusout', event => {
        if (!wrapper.contains(event.relatedTarget)) close();
    });
    button.addEventListener('click', () => { input.focus({ preventScroll: true }); search(false); });
    input.form?.addEventListener('reset', () => { close(); input.place = null; });
    document.addEventListener('sapargo:language', () => {
        close();
        if (document.activeElement === input) schedule();
    });
}

export function setPlace(input, place) {
    bindings.get(input)?.();
    input.value = place?.label || '';
    input.place = place || null;
}

export function getPlace(input) {
    return input.place && input.place.label === input.value ? input.place : null;
}
