import { apiRequest } from './api.js';
import { getReviewIntegration } from './review-integrations.js';
import { setText, translate, getLocale } from './i18n.js';
import { h, dateTimeEl, runBusy, clearFieldErrors, showFieldError, handleFormError, renderState } from './ui.js';

const paths = { passenger: 'passenger-requests', parcel: 'parcel-requests', cargo: 'cargo-requests' };

export function supportsReview(type) {
    return Boolean(paths[type] || getReviewIntegration(type));
}

function reviewActions(type, id) {
    if (paths[type]) {
        const path = `/api/${paths[type]}/${encodeURIComponent(id)}`;
        return {
            loadReview: () => apiRequest(`${path}/review`),
            createReview: body => apiRequest(`${path}/reviews`, { method: 'POST', body })
        };
    }
    const integration = getReviewIntegration(type);
    if (!integration) throw new TypeError('Unknown review type');
    return {
        loadReview: () => integration.loadReview(id),
        createReview: body => integration.createReview(id, body)
    };
}

export function ratingBadge(user) {
    return h('button', {
        type: 'button', class: 'review-rating', dataset: { ratingUser: user.id },
        i18n: 'reviews.loadingRating', on: { click: () => showReviews(user) }
    });
}

function displayRating(button, rating) {
    if (rating.average === null) {
        setText(button, 'reviews.noRatings');
    } else {
        setText(button, 'reviews.summary', {
            average: new Intl.NumberFormat(getLocale(), { minimumFractionDigits: 1, maximumFractionDigits: 1 }).format(rating.average),
            count: rating.count
        });
    }
}

export async function loadRatings(root = document) {
    const buttons = [...root.querySelectorAll('[data-rating-user]')];
    const ids = [...new Set(buttons.map(button => button.dataset.ratingUser))];
    for (let start = 0; start < ids.length; start += 50) {
        const batch = ids.slice(start, start + 50);
        try {
            const ratings = await apiRequest(`/api/reviews/ratings?userIds=${batch.map(encodeURIComponent).join(',')}`);
            for (const rating of ratings) {
                buttons.filter(button => button.dataset.ratingUser === rating.userId).forEach(button => displayRating(button, rating));
            }
        } catch {
            buttons.filter(button => batch.includes(button.dataset.ratingUser)).forEach(button => setText(button, 'reviews.ratingUnavailable'));
        }
    }
}

export function reviewWidget(type, id, state, recipient) {
    if (!supportsReview(type)) throw new TypeError('Unknown review type');
    const slot = h('div', { class: 'review-widget', dataset: { reviewType: type, reviewId: id } });
    slot.reviewState = { canReview: state.canReview, myReview: state.myReview, recipient };
    return slot;
}

export function mountReviews(root) {
    root.querySelectorAll('[data-review-type]').forEach(slot => {
        if (slot.dataset.mounted) return;
        slot.dataset.mounted = 'true';
        renderReview(slot, slot.reviewState);
    });
}

export function participantReviews(loader) {
    const content = h('div', { class: 'review-participants__list' });
    const details = h('details', { class: 'review-participants' },
        h('summary', { i18n: 'reviews.participants' }), content);
    let loading = false;
    let loaded = false;
    async function load() {
        if (loading) return;
        loading = true;
        renderState(content, 'loading');
        try {
            const entries = (await loader()).filter(entry => entry.state.canReview || entry.state.myReview);
            content.replaceChildren(...entries.map(entry => h('section', { class: 'review-participant' },
                h('h4', { text: entry.recipient.name }),
                reviewWidget(entry.type, entry.id, entry.state, entry.recipient))));
            if (!entries.length) content.append(h('p', { class: 'sg-muted', i18n: 'reviews.noParticipants' }));
            content.removeAttribute('aria-busy');
            mountReviews(content);
            translate(content);
            loaded = true;
        } catch {
            renderState(content, 'error', { titleKey: 'reviews.loadError', onRetry: load });
        } finally {
            loading = false;
        }
    }
    details.addEventListener('toggle', () => {
        if (details.open && !loaded) load();
    });
    return details;
}

function showOwnReview(slot, review) {
    slot.replaceChildren(h('p', { class: 'review-own', role: 'status', i18n: 'reviews.yourRating', i18nParams: { rating: review.rating } }),
        ...(review.text ? [h('p', { class: 'review-text', text: review.text })] : []));
}

async function loadReview(slot) {
    const actions = reviewActions(slot.dataset.reviewType, slot.dataset.reviewId);
    setText(slot, 'states.loading');
    try {
        const state = await actions.loadReview();
        renderReview(slot, state);
    } catch {
        slot.removeAttribute('data-i18n');
        slot.replaceChildren(h('p', { role: 'alert', i18n: 'reviews.loadError' }),
            h('button', { type: 'button', class: 'sg-btn sg-btn--outline sg-btn--sm', i18n: 'states.retry', on: { click: () => loadReview(slot) } }));
    }
}

function renderReview(slot, state) {
    slot.removeAttribute('data-i18n');
    slot.replaceChildren();
    if (state.myReview) {
        showOwnReview(slot, state.myReview);
    } else if (state.canReview) {
        slot.append(h('button', {
            type: 'button', class: 'sg-btn sg-btn--outline sg-btn--sm', i18n: 'reviews.leave',
            on: { click: () => showForm(slot, state.recipient) }
        }));
    }
}

function showForm(slot, recipient) {
    const actions = reviewActions(slot.dataset.reviewType, slot.dataset.reviewId);
    const prefix = `review-${slot.dataset.reviewType}-${slot.dataset.reviewId}`;
    const rating = h('select', { class: 'sg-select', name: 'rating', id: `${prefix}-rating`, required: true },
        h('option', { value: '', i18n: 'reviews.chooseRating' }),
        [1, 2, 3, 4, 5].map(value => h('option', { value, text: `${value} / 5` })));
    const text = h('textarea', { class: 'sg-textarea', name: 'text', id: `${prefix}-text`, maxlength: 1000, rows: 3 });
    const submit = h('button', { type: 'submit', class: 'sg-btn sg-btn--primary sg-btn--sm', i18n: 'reviews.send' });
    const form = h('form', { class: 'sg-form review-form', novalidate: true },
        h('p', { class: 'review-recipient', i18n: 'reviews.about', i18nParams: { name: recipient.name } }),
        h('div', { class: 'sg-field' }, h('label', { class: 'sg-label', for: rating.id, i18n: 'reviews.rating' }), rating),
        h('div', { class: 'sg-field' }, h('label', { class: 'sg-label', for: text.id, i18n: 'reviews.text' }), text,
            h('p', { class: 'sg-muted', i18n: 'reviews.textHint' })), submit);
    form.addEventListener('submit', event => {
        event.preventDefault();
        runBusy(submit, async () => {
            clearFieldErrors(form);
            if (!rating.value) return showFieldError(form, 'rating', 'required');
            if (text.value.length > 1000) return showFieldError(form, 'text', 'review_text_length');
            rating.disabled = true;
            text.disabled = true;
            try {
                const review = await actions.createReview({ rating: Number(rating.value), text: text.value });
                showOwnReview(slot, review);
                await loadRatings();
            } catch (error) {
                if (error.code === 'review_exists') {
                    await loadReview(slot);
                    await loadRatings();
                } else {
                    if (error.fieldErrors?.text === 'invalid_length') error.fieldErrors.text = 'review_text_length';
                    if (['out_of_range', 'invalid_precision'].includes(error.fieldErrors?.rating)) error.fieldErrors.rating = 'review_rating';
                    handleFormError(form, error);
                }
            } finally {
                rating.disabled = false;
                text.disabled = false;
            }
        });
    });
    slot.replaceChildren(form);
    rating.focus();
}

export function reviewList(userId) {
    const content = h('div', { class: 'review-list' });
    let token = 0;
    async function load(page = 0) {
        const current = ++token;
        renderState(content, 'loading');
        try {
            const data = await apiRequest(`/api/users/${encodeURIComponent(userId)}/reviews?page=${page}&size=10`);
            if (current !== token) return;
            const summary = h('p', { class: 'review-summary' });
            displayRating(summary, data.rating);
            const items = data.items.map(review => h('li', { class: 'review-entry' },
                h('div', { class: 'review-entry__head' }, h('strong', { text: review.author.name }),
                    h('span', { i18n: 'reviews.score', i18nParams: { rating: review.rating } })),
                dateTimeEl(review.createdAt),
                review.text ? h('p', { class: 'review-text', text: review.text }) : null));
            const navigation = h('div', { class: 'review-pages' },
                h('button', { type: 'button', class: 'sg-btn sg-btn--outline sg-btn--sm', disabled: page === 0,
                    i18n: 'reviews.previous', on: { click: () => load(page - 1) } }),
                h('span', { i18n: 'reviews.page', i18nParams: { page: page + 1 } }),
                h('button', { type: 'button', class: 'sg-btn sg-btn--outline sg-btn--sm', disabled: (page + 1) * data.size >= data.totalElements,
                    i18n: 'reviews.next', on: { click: () => load(page + 1) } }));
            content.replaceChildren(summary, h('ul', { class: 'review-entries' }, items), ...(data.totalElements > data.size ? [navigation] : []));
            content.removeAttribute('aria-busy');
            translate(content);
        } catch {
            if (current !== token) return;
            renderState(content, 'error', { titleKey: 'reviews.loadError', onRetry: () => load(page) });
        }
    }
    load();
    return content;
}

function showReviews(user) {
    const dialog = h('dialog', { class: 'review-dialog', 'aria-labelledby': 'review-dialog-title' },
        h('div', { class: 'review-dialog__head' },
            h('h2', { id: 'review-dialog-title', i18n: 'reviews.title', i18nParams: { name: user.name } }),
            h('button', { type: 'button', class: 'sg-btn sg-btn--outline sg-btn--sm', i18n: 'common.close', on: { click: () => dialog.close() } })),
        reviewList(user.id));
    dialog.addEventListener('close', () => dialog.remove(), { once: true });
    document.body.append(dialog);
    dialog.showModal();
}
