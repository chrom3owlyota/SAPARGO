import { t } from './i18n.js';
import { h } from './ui.js';
import { appIcon } from './icons.js';

const ALLOWED_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp']);
const MAX_SIZE = 5 * 1024 * 1024;
let pickerNumber = 0;

export function createPhotoPicker({ maxFiles = 6, onChange = () => {} } = {}) {
    const limit = Math.max(1, Math.min(6, Number.isFinite(maxFiles) ? Math.floor(maxFiles) : 6));
    const id = `photo-picker-${++pickerNumber}`;
    const input = h('input', { id, type: 'file', class: 'photo-picker__input', accept: 'image/jpeg,image/png,image/webp', multiple: limit > 1 });
    const list = h('div', { class: 'photo-picker__list' });
    const errors = h('p', { class: 'photo-picker__error', role: 'alert', id: `${id}-error`, hidden: true });
    const hint = h('p', { class: 'account-form__help', id: `${id}-hint`, i18n: 'future.photos.hint', i18nParams: { count: limit } });
    input.setAttribute('aria-describedby', `${hint.id} ${errors.id}`);
    const element = h('div', { class: 'photo-picker' },
        h('label', { class: 'sg-label', for: id, i18n: 'future.photos.label' }), input, hint, errors, list);
    let files = [];
    let errorKeys = [];

    function render() {
        list.replaceChildren(...files.map(entry => {
            const remove = h('button', { type: 'button', class: 'photo-picker__remove', 'aria-label': t('future.photos.remove', { name: entry.file.name }) }, appIcon('close', 18));
            remove.addEventListener('click', () => {
                URL.revokeObjectURL(entry.url);
                files = files.filter(item => item !== entry);
                errorKeys = [];
                render();
                onChange(files.map(item => item.file));
                input.focus();
            });
            return h('figure', { class: 'photo-picker__item' },
                h('img', { class: 'photo-picker__image', src: entry.url, alt: entry.file.name }), remove);
        }));
        errors.hidden = !errorKeys.length;
        errors.textContent = [...new Set(errorKeys)].map(key => t(`future.photos.${key}`, { count: limit })).join(' ');
        input.setAttribute('aria-invalid', String(errorKeys.length > 0));
    }

    input.addEventListener('change', () => {
        errorKeys = [];
        for (const file of input.files || []) {
            if (!ALLOWED_TYPES.has(file.type)) { errorKeys.push('typeError'); continue; }
            if (!file.size || file.size > MAX_SIZE) { errorKeys.push('sizeError'); continue; }
            if (files.some(entry => entry.file.name === file.name && entry.file.size === file.size && entry.file.lastModified === file.lastModified)) continue;
            if (files.length >= limit) { errorKeys.push('countError'); continue; }
            files.push({ file, url: URL.createObjectURL(file) });
        }
        input.value = '';
        render();
        onChange(files.map(entry => entry.file));
    });
    document.addEventListener('sapargo:language', render);

    function clear() {
        for (const entry of files) URL.revokeObjectURL(entry.url);
        files = [];
        errorKeys = [];
        input.value = '';
        render();
        onChange([]);
    }

    return {
        element,
        getFiles: () => files.map(entry => entry.file),
        clear,
        destroy() {
            clear();
            document.removeEventListener('sapargo:language', render);
        }
    };
}
