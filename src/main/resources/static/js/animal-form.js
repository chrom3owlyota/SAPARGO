import { initPage, setActiveNavigation } from './layout.js';
import { appIcon } from './icons.js';
import { getRole } from './role-mode.js';
import { t, setText } from './i18n.js';
import { h, todayKey, clearFieldErrors, showFieldErrors, handleFormError, runBusy, renderState, formatMoney } from './ui.js';
import { bindPlaceInput, getPlace, setPlace } from './place-input.js';
import { featureServices } from './features.js';
import { formField, signInCard, safeDestination } from './feature-ui.js';
import { createPhotoPicker } from './photo-picker.js';

const account = await initPage({ active: 'create' });
const content = document.getElementById('feature-content');
const adapter = featureServices.animals;
const searchMode = new URLSearchParams(window.location.search).get('view') === 'search' || getRole(account) === 'driver';
setActiveNavigation(searchMode ? 'search' : 'create');
const animalTypes = ['HORSE', 'COW', 'SHEEP', 'GOAT', 'OTHER'];
const vehicleTypes = ['CAR', 'MINIVAN', 'PORTER', 'GAZELLE', 'TRUCK'];
const back = document.getElementById('section-back');
back.href = searchMode ? '/?view=search' : '/create.html';
setText(back, searchMode ? 'future.animals.backSearch' : 'future.animals.backCreate');
setText(document.getElementById('section-title'), searchMode ? 'future.animals.searchTitle' : 'future.animals.title');
setText(document.getElementById('section-lead'), searchMode ? 'future.animals.searchLead' : 'future.animals.lead');

if (!account && !searchMode) content.replaceChildren(signInCard());
else buildForm();

function selectField(name, key, options, optional) {
    const id = `animal-${name}`;
    const select = h('select', { class: 'sg-select', id, name, required: !optional },
        h('option', { value: '', i18n: optional ? 'future.animals.any' : 'future.animals.choose' }),
        options.map(([value, label]) => h('option', { value, i18n: label })));
    return { field: h('div', { class: 'sg-field' }, h('label', { for: id, class: 'sg-label', i18n: key }), select), control: select };
}

function buildForm() {
    const form = h('form', { class: 'account-form', novalidate: true });
    const card = h('div', { class: 'sg-card account-form__card' });
    const fields = {};
    fields.animalType = selectField('animalType', 'future.animals.type', animalTypes.map(value => [value, `future.animals.types.${value}`]), searchMode);
    if (!searchMode) fields.animalCount = formField('animalCount', 'future.animals.count', { type: 'number', min: 1, step: 1, inputmode: 'numeric', required: true });
    fields.from = formField('from', 'search.from', { required: !searchMode, maxlength: 250 });
    fields.to = formField('to', 'search.to', { required: !searchMode, maxlength: 250 });
    fields.date = formField('date', 'search.date', { type: 'date', min: todayKey(), required: !searchMode });
    if (!searchMode) fields.time = formField('time', 'future.animals.time', { type: 'time', required: true, helpKey: 'future.animals.timeHint' });
    fields.vehicleType = selectField('vehicleType', 'future.animals.vehicleType', vehicleTypes.map(value => [value, `vehicleType.${value}`]), searchMode);
    if (!searchMode) fields.budget = formField('budget', 'future.animals.budget', { type: 'number', min: 0, max: '9999999999.99', step: '.01', inputmode: 'decimal', required: true });
    card.append(h('div', { class: 'account-form__group' }, fields.animalType.field, fields.animalCount?.field),
        h('div', { class: 'account-form__group' }, fields.from.field, fields.to.field),
        h('div', { class: 'account-form__group' }, fields.date.field, fields.time?.field),
        h('div', { class: 'account-form__group' }, fields.vehicleType.field, fields.budget?.field));
    let photos;
    let description;
    if (!searchMode) {
        description = h('textarea', { class: 'sg-textarea', id: 'animal-description', name: 'description', rows: 4, maxlength: 1000 });
        card.append(h('div', { class: 'sg-field' },
            h('label', { class: 'sg-label', for: description.id, i18n: 'future.animals.comment' }), description,
            h('p', { class: 'account-form__help', i18n: 'future.animals.commentHint' })));
        photos = createPhotoPicker();
        card.append(photos.element, h('p', { class: 'account-form__help', i18n: adapter ? 'future.photos.optional' : 'future.photos.previewOnly' }));
    }
    const submit = h('button', { type: 'submit', class: 'sg-btn sg-btn--primary', disabled: !adapter, i18n: searchMode ? 'search.submit' : 'future.animals.publish' });
    card.append(h('div', { class: 'account-form__actions' }, submit));
    if (!adapter) {
        const notice = h('div', { class: 'account-note', id: 'animal-unavailable', role: 'status' },
            h('p', { i18n: searchMode ? 'future.animals.searchUnavailable' : 'future.animals.unavailable' }));
        if (searchMode) notice.append(h('p', { i18n: 'future.animals.driverHint' }));
        submit.setAttribute('aria-describedby', notice.id);
        form.append(notice);
    }
    form.append(card);
    const results = h('div', { class: 'account-list', style: 'margin-top:24px' });
    content.replaceChildren(form, results);
    bindPlaceInput(fields.from.control);
    bindPlaceInput(fields.to.control);
    const draftKey = `sapargo.animalDraft.${account?.id || 'guest'}.${searchMode ? 'search' : 'create'}`;
    restoreDraft();
    form.addEventListener('input', saveDraft);
    form.addEventListener('change', saveDraft);
    document.addEventListener('sapargo:role', () => window.location.reload());
    form.addEventListener('submit', event => {
        event.preventDefault();
        if (!adapter) return;
        clearFieldErrors(form);
        const data = {};
        const errors = {};
        for (const [name, item] of Object.entries(fields)) data[name] = item.control.value.trim();
        data.from = getPlace(fields.from.control);
        data.to = getPlace(fields.to.control);
        for (const name of ['from', 'to']) {
            if ((!searchMode || fields[name].control.value.trim()) && !data[name]) errors[name] = 'choose_place';
        }
        if (data.date && data.date < todayKey()) errors.date = 'date_not_past';
        if (!searchMode) {
            if (!animalTypes.includes(data.animalType)) errors.animalType = 'required';
            if (!Number.isSafeInteger(Number(data.animalCount)) || Number(data.animalCount) < 1) errors.animalCount = 'out_of_range';
            if (!data.date) errors.date = 'required';
            if (!data.time) errors.time = 'required';
            if (!vehicleTypes.includes(data.vehicleType)) errors.vehicleType = 'required';
            if (!/^\d{1,10}(\.\d{1,2})?$/.test(data.budget)) errors.budget = 'invalid_money';
            data.departureAt = data.date && data.time ? `${data.date}T${data.time}:00+06:00` : '';
            if (data.departureAt && new Date(data.departureAt).getTime() <= Date.now()) errors.date = 'must_be_future';
            data.description = description.value.trim();
            if (data.description.length > 1000) errors.description = 'too_long';
        }
        if (Object.keys(errors).length) { showFieldErrors(form, errors); return; }
        runBusy(submit, async () => {
            try {
                if (searchMode) {
                    renderState(results, 'loading');
                    const result = await adapter.search(data);
                    if (!Array.isArray(result?.items)) throw new Error('Invalid results');
                    results.setAttribute('aria-busy', 'false');
                    if (!result.items.length) renderState(results, 'empty', { titleKey: 'future.animals.emptyTitle', textKey: 'future.animals.emptyText' });
                    else results.replaceChildren(...result.items.map(animalCard));
                } else {
                    const result = await adapter.create({
                        animalType: data.animalType, animalCount: Number(data.animalCount), from: data.from, to: data.to,
                        departureAt: data.departureAt, vehicleType: data.vehicleType, budget: Number(data.budget), description: data.description || null
                    }, photos.getFiles());
                    const href = safeDestination(result?.href);
                    if (!href) throw new Error('Missing publication destination');
                    clearDraft();
                    window.location.assign(href);
                }
            } catch (error) {
                if (searchMode) renderState(results, 'error');
                handleFormError(form, error);
            }
        });
    });

    function saveDraft() {
        const draft = Object.fromEntries(Object.entries(fields).map(([name, item]) => [name, item.control.value]));
        draft.fromPlace = getPlace(fields.from.control);
        draft.toPlace = getPlace(fields.to.control);
        if (description) draft.description = description.value;
        try { sessionStorage.setItem(draftKey, JSON.stringify(draft)); } catch { return; }
    }

    function clearDraft() {
        try { sessionStorage.removeItem(draftKey); } catch { return; }
    }

    function restoreDraft() {
        let draft;
        try { draft = JSON.parse(sessionStorage.getItem(draftKey)); } catch { return; }
        if (!draft || typeof draft !== 'object') return;
        for (const [name, item] of Object.entries(fields)) {
            if (typeof draft[name] === 'string') item.control.value = draft[name].slice(0, 250);
        }
        for (const name of ['from', 'to']) {
            const place = draft[`${name}Place`];
            if (place && typeof place.label === 'string' && place.label === fields[name].control.value) setPlace(fields[name].control, place);
        }
        if (description && typeof draft.description === 'string') description.value = draft.description.slice(0, 1000);
    }
}

function animalCard(item) {
    const href = safeDestination(item.href);
    return h('article', { class: 'sg-card account-row' },
        h('span', { class: 'account-row__icon', 'aria-hidden': 'true' }, appIcon('paw')),
        h('div', { class: 'account-row__body' },
            h('div', { class: 'account-row__head' }, h('h2', { class: 'account-row__title', text: item.route }),
                item.budget !== undefined ? h('strong', { text: formatMoney(item.budget) }) : null),
            h('p', { class: 'account-row__text', text: `${t(`future.animals.types.${item.animalType}`)} · ${item.animalCount}` }),
            href ? h('div', { class: 'account-row__action' }, h('a', { class: 'sg-btn sg-btn--outline', href, i18n: 'future.open' })) : null));
}
