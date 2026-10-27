import { services, loadAllPages } from './services.js';
import { translate } from './i18n.js';
import {
    h, icon, dateTimeEl, moneyEl, statusBadge, notify, notifyError, confirmAction,
    runBusy, clearFieldErrors, showFieldError, handleFormError, append
} from './ui.js';

function panel(titleKey, ...children) {
    return h('section', { class: 'sg-card details-panel' },
        titleKey ? h('h2', { class: 'details-panel__title', i18n: titleKey }) : null,
        ...children);
}

function hint(key, tone = '') {
    return h('p', { class: `details-hint ${tone}`, i18n: key });
}

function button(labelKey, variant, action, options = {}) {
    const element = h('button', {
        type: 'button',
        class: `sg-btn sg-btn--${variant} sg-btn--sm${options.block ? ' sg-btn--block' : ''}`
    }, h('span', { i18n: labelKey }));
    element.addEventListener('click', async () => {
        await runBusy(element, async () => {
            if (options.confirmKey && !(await confirmAction(options.confirmKey, options.confirmParams))) return;
            try {
                await action();
                if (options.successKey) notify(options.successKey);
                if (typeof options.reload === 'function') await options.reload();
            } catch (error) {
                if (!error.silent) notifyError(error);
                if ((error.status === 403 || error.status === 409) && typeof options.reload === 'function') await options.reload();
            }
        });
    });
    return element;
}

function participantContact(titleKey, contact) {
    return h('div', { class: 'details-contacts__party' },
        h('strong', { i18n: titleKey }),
        h('span', { text: contact.name }),
        contact.phone
            ? h('a', { href: `tel:${contact.phone}`, text: contact.phone })
            : h('span', { class: 'sg-muted', i18n: 'details.parcelOffer.unknownPhone' }));
}

function contactsPanel(contacts) {
    return h('div', { class: 'details-contacts' },
        h('dl', { class: 'details-contacts__list' },
            participantContact('details.client', contacts.client),
            participantContact('details.driver', contacts.driver),
            contacts.licensePlate
                ? h('div', { class: 'details-contacts__party' },
                    h('strong', { i18n: 'details.parcelOffer.driverVehicle' }),
                    h('span', { text: contacts.licensePlate }))
                : null));
}

async function showContacts(container, offerId) {
    try {
        const contacts = await services.parcelOfferContacts(offerId);
        container.querySelector('.details-contacts')?.remove();
        container.append(contactsPanel(contacts));
        translate(container);
    } catch (error) {
        notifyError(error);
    }
}

function offerCard(offer, order, isAuthor, onReload) {
    const selected = offer.status === 'ACCEPTED';
    const card = h('article', {
            class: `details-item details-offer${selected ? ' details-offer--selected' : ''}`
        },
        selected ? h('p', { class: 'details-hint details-offer__selected-label', i18n: 'details.parcelOffer.selectedTitle' }) : null,
        h('div', { class: 'details-item__head' },
            h('div', { class: 'details-item__text' },
                h('strong', { text: offer.driver.name }),
                h('div', { class: 'sg-muted details-person__sub', text: `${offer.vehicle.brand} ${offer.vehicle.model}` }),
                h('div', { class: 'sg-muted details-person__sub' }, icon('calendar', 0.8), ' ', dateTimeEl(offer.pickupAt))),
            h('div', { class: 'details-offer__price' },
                moneyEl(offer.price, 'strong'),
                statusBadge('parcelOffer', offer.status))),
        offer.comment ? h('p', { class: 'details-item__text', text: offer.comment }) : null);

    const actions = h('div', { class: 'details-item__actions' });
    if (isAuthor && offer.status === 'PENDING' && order.status === 'OPEN' && order.active) {
        append(actions, button('details.parcelOffer.choose', 'primary',
            () => services.acceptParcelOffer(offer.id), {
                confirmKey: 'details.mode.acceptOffer', confirmParams: { name: offer.driver.name, price: offer.price }, successKey: 'details.parcelOffer.chosen', reload: onReload
            }));
    }
    if (selected && ['DRIVER_SELECTED', 'COMPLETED'].includes(order.status)) {
        append(actions, button('details.contacts.show', 'outline', () => showContacts(card, offer.id), { reload: false }));
    }
    if (actions.childElementCount) append(card, actions);
    return card;
}

function bishkekDateTimeValue(timestamp) {
    // Keep the wall-clock value independent from the visitor's browser timezone.
    const bishkek = new Date(timestamp + (6 * 60 * 60 * 1000));
    const pad = value => String(value).padStart(2, '0');
    return `${bishkek.getUTCFullYear()}-${pad(bishkek.getUTCMonth() + 1)}-${pad(bishkek.getUTCDate())}T${pad(bishkek.getUTCHours())}:${pad(bishkek.getUTCMinutes())}`;
}

function minimumPickupValue() {
    // datetime-local has minute precision; round up to the next minute in Bishkek time.
    return bishkekDateTimeValue(Math.floor(Date.now() / 60000) * 60000 + 60000);
}

function createOfferForm(order, onReload) {
    const form = h('form', { class: 'sg-form details-parcel-offer-form', novalidate: true },
        h('div', { class: 'sg-field' },
            h('label', { class: 'sg-label', for: 'parcel-offer-price', i18n: 'details.parcelOffer.price' }),
            h('input', { class: 'sg-input', id: 'parcel-offer-price', name: 'price', 'data-keep': 'parcel-offer-price', type: 'number', min: '0', max: '9999999999.99', step: '0.01', required: true, inputmode: 'decimal' })),
        h('div', { class: 'sg-field' },
            h('label', { class: 'sg-label', for: 'parcel-offer-pickup', i18n: 'details.parcelOffer.pickupAt' }),
            h('input', { class: 'sg-input', id: 'parcel-offer-pickup', name: 'pickupAt', 'data-keep': 'parcel-offer-pickup', type: 'datetime-local', required: true }),
            h('p', { class: 'sg-field__hint', i18n: 'details.parcelOffer.pickupHint' })),
        h('div', { class: 'sg-field' },
            h('label', { class: 'sg-label', for: 'parcel-offer-comment', i18n: 'details.parcelOffer.comment' }),
            h('textarea', { class: 'sg-input', id: 'parcel-offer-comment', name: 'comment', 'data-keep': 'parcel-offer-comment', rows: '3', maxlength: '1000', placeholder: '', 'data-i18n-placeholder': 'details.parcelOffer.commentPlaceholder' })),
        h('button', { type: 'submit', class: 'sg-btn sg-btn--primary sg-btn--block' }, h('span', { i18n: 'details.parcelOffer.send' })));

    const pickupInput = form.elements.pickupAt;
    const minPickup = minimumPickupValue();
    const minDay = minPickup.slice(0, 10);
    const minTime = minPickup.slice(11, 16);
    pickupInput.min = minPickup;
    pickupInput.max = `${order.date}T23:59`;
    pickupInput.value = order.date === minDay ? `${minDay}T${minTime}` : `${order.date}T10:00`;

    form.addEventListener('submit', async event => {
        event.preventDefault();
        clearFieldErrors(form);
        const price = form.elements.price.value.trim();
        const pickupValue = form.elements.pickupAt.value;
        if (!/^\d{1,10}(\.\d{1,2})?$/.test(price)) {
            showFieldError(form, 'price', 'invalid_money');
            form.elements.price.focus();
            return;
        }
        if (!pickupValue) {
            showFieldError(form, 'pickupAt', 'required');
            form.elements.pickupAt.focus();
            return;
        }
        const currentMinimum = minimumPickupValue();
        const latestPickup = `${order.date}T23:59`;
        pickupInput.min = currentMinimum;
        if (pickupValue < currentMinimum || pickupValue > latestPickup) {
            showFieldError(form, 'pickupAt', 'must_be_future');
            pickupInput.focus();
            return;
        }
        await runBusy(form.querySelector('[type="submit"]'), async () => {
            try {
                // datetime-local is interpreted as Bishkek local time for SAPARGO.
                const pickupAt = `${pickupValue}:00+06:00`;
                await services.sendParcelOffer(order.id, {
                    price,
                    pickupAt,
                    comment: form.elements.comment.value.trim() || null
                });
                notify('details.parcelOffer.sent');
                await onReload();
            } catch (error) {
                handleFormError(form, error);
            }
        });
    });
    translate(form);
    return form;
}

function orderActions(order, isAuthor, isSelectedDriver, onReload) {
    const actions = [];
    const canCancel = (order.status === 'OPEN' && order.active) || order.status === 'DRIVER_SELECTED';
    if (canCancel && (isAuthor || isSelectedDriver)) {
        actions.push(button('details.parcelOrder.cancel', 'danger',
            () => services.cancelParcelOrder(order.id), {
                confirmKey: 'details.parcelOrder.cancelConfirm', successKey: 'details.parcelOrder.cancelled',
                reload: onReload, block: true
            }));
    }
    if (order.status === 'DRIVER_SELECTED' && isSelectedDriver) {
        actions.push(button('details.parcelOrder.complete', 'primary',
            () => services.completeParcelOrder(order.id), {
                confirmKey: 'details.parcelOrder.completeConfirm', successKey: 'details.parcelOrder.completed',
                reload: onReload, block: true
            }));
        actions.push(hint('details.parcelOffer.driverCanComplete'));
    }
    return actions;
}

export async function renderParcelOffers(order, account, onReload, context = {}) {
    const panels = [];
    const isAuthor = Boolean(account && account.id === order.sender.id);
    if (!account) {
        panels.push(panel('details.parcelOffer.offersTitle',
            hint('details.guest.parcelOrder'),
            h('a', { class: 'sg-btn sg-btn--primary sg-btn--block', href: context.loginHref || `/login.html?next=${encodeURIComponent(window.location.pathname + window.location.search)}`, i18n: 'nav.login' })));
        return panels;
    }

    let ownOffers = { items: [] };
    if (!isAuthor) {
        ownOffers = await loadAllPages(services.myParcelOffers);
    }
    const ownOffer = ownOffers.items.find(item => item.parcelOrderId === order.id);
    const isSelectedDriver = Boolean(ownOffer && ownOffer.status === 'ACCEPTED');

    const actionsPanel = panel('details.parcelOrder.state',
        h('div', { class: 'details-status' }, statusBadge('parcelOrder', order.status)),
        order.status === 'OPEN' && !order.active ? hint('details.closedByTime', 'is-warning') : null,
        ...orderActions(order, isAuthor, isSelectedDriver, onReload));
    panels.push(actionsPanel);

    if (isAuthor) {
        const result = await loadAllPages(params => services.parcelOffers(order.id, params));
        const list = result.items.length
            ? h('div', { class: 'details-list' }, ...result.items.map(offer => offerCard(offer, order, true, onReload)))
            : hint('details.parcelOffer.noOffers');
        panels.push(panel('details.parcelOffer.offersTitle', list));
    } else {
        const earliestPickup = minimumPickupValue();
        const latestPickup = `${order.date}T23:59`;
        const canOffer = order.status === 'OPEN' && order.active && earliestPickup <= latestPickup;
        if (ownOffer && ownOffer.status === 'PENDING') {
            const yourOffer = panel('details.parcelOffer.yourOffer',
                h('div', { class: 'details-status' }, statusBadge('parcelOffer', ownOffer.status)),
                h('p', { class: 'details-price' }, moneyEl(ownOffer.price, 'strong')),
                h('p', { class: 'details-item__text' }, dateTimeEl(ownOffer.pickupAt)),
                ownOffer.comment ? h('p', { class: 'details-item__text', text: ownOffer.comment }) : null,
                hint('details.parcelOffer.pending'));
            append(yourOffer, button('details.parcelOffer.withdraw', 'danger',
                () => services.withdrawParcelOffer(ownOffer.id), {
                    confirmKey: 'details.parcelOffer.withdrawConfirm', successKey: 'details.parcelOffer.withdrawn',
                    reload: onReload, block: true
                }));
            panels.push(yourOffer);
        } else if (ownOffer && ownOffer.status === 'ACCEPTED') {
            const selectedPanel = panel('details.parcelOffer.selectedTitle',
                h('div', { class: 'details-status' }, statusBadge('parcelOffer', ownOffer.status)),
                h('p', { class: 'details-price' }, moneyEl(ownOffer.price, 'strong')),
                h('p', { class: 'details-item__text' }, dateTimeEl(ownOffer.pickupAt)),
                ['DRIVER_SELECTED', 'COMPLETED'].includes(order.status)
                    ? button('details.contacts.show', 'outline', () => showContacts(selectedPanel, ownOffer.id), { reload: false }) : null);
            panels.push(selectedPanel);
        } else if (ownOffer && ownOffer.status === 'NOT_SELECTED') {
            panels.push(panel('details.parcelOffer.yourOffer', h('div', { class: 'details-status' }, statusBadge('parcelOffer', ownOffer.status))));
        }

        if (canOffer && (!ownOffer || ownOffer.status === 'WITHDRAWN' || ownOffer.status === 'NOT_SELECTED')) {
            const formPanel = panel('details.parcelOffer.formTitle');
            if (context.canOffer === false && context.rolePrompt) {
                append(formPanel, context.rolePrompt());
            } else if (!account.phone) {
                append(formPanel, hint('details.parcelOffer.needPhone'),
                    h('a', { class: 'sg-btn sg-btn--outline sg-btn--block', href: `/profile.html?next=${encodeURIComponent(window.location.pathname + window.location.search)}#vehicle`, i18n: 'nav.profile' }));
            } else if (!account.vehicle) {
                append(formPanel, hint('details.parcelOffer.needVehicle'),
                    h('a', { class: 'sg-btn sg-btn--outline sg-btn--block', href: `/profile.html?next=${encodeURIComponent(window.location.pathname + window.location.search)}#vehicle`, i18n: 'nav.profile' }));
            } else {
                append(formPanel, createOfferForm(order, onReload));
            }
            panels.push(formPanel);
        } else if (!canOffer && order.status === 'OPEN') {
            panels.push(panel('details.parcelOffer.formTitle', hint(
                order.status === 'OPEN' && order.active
                    ? 'details.parcelOffer.pickupWindowUnavailable'
                    : 'details.parcelOffer.notAvailable',
                'is-warning')));
        }
    }
    return panels;
}
