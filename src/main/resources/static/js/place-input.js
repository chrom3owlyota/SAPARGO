import { services } from './services.js';
import { getLanguage } from './i18n.js';

const known = new Map();

function remember(items) {
    items.forEach(item => known.set(item.label.toLowerCase(), item));
}

function match(value) {
    return known.get(String(value || '').trim().toLowerCase()) || null;
}

export function bindPlaceInput(input, { onChange } = {}) {
    const list = document.createElement('datalist');
    list.id = `${input.id}-options`;
    input.after(list);
    input.setAttribute('list', list.id);
    input.setAttribute('autocomplete', 'off');
    let timer;
    let requestNumber = 0;

    const update = () => {
        const place = match(input.value);
        const changed = (input.place?.label || null) !== (place?.label || null);
        input.place = place;
        if (changed) onChange?.(place);
    };

    const search = async () => {
        const text = input.value.trim();
        if (text.length < 2) return;
        const number = ++requestNumber;
        try {
            const { items } = await services.searchPlaces(text, getLanguage());
            if (number !== requestNumber) return;
            remember(items);
            list.replaceChildren(...items.map(item => {
                const option = document.createElement('option');
                option.value = item.label;
                return option;
            }));
            update();
        } catch {
            list.replaceChildren();
        }
    };

    input.addEventListener('input', () => {
        update();
        clearTimeout(timer);
        timer = setTimeout(search, 250);
    });
    input.addEventListener('change', update);
    input.addEventListener('blur', update);
    input.place = match(input.value);
    if (input.value.trim().length >= 2 && !input.place) search();
}

export function setPlace(input, place) {
    if (!place) return;
    remember([place]);
    input.value = place.label;
    input.place = place;
}

export function getPlace(input) {
    return input.place || match(input.value);
}
