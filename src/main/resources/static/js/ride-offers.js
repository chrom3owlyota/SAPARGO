import { h, moneyEl, statusBadge } from './ui.js';

export function createRideOffers(dependencies) {
    const {
        getAccount,
        services,
        loadAllPages,
        personRow,
        section,
        hint,
        actionButton,
        contactsButton,
        append,
        submitInline,
        withPhone,
        moneyValid,
        routeTitle,
        icon,
        dateTimeEl,
        infoRow,
        yesNo,
        guestPanel
    } = dependencies;

    function rideInfo(ride) {
        return h('dl', { class: 'details-info' },
            infoRow('search.from', h('span', { text: ride.from.label })),
            infoRow('search.to', h('span', { text: ride.to.label })),
            infoRow('details.departure', dateTimeEl(ride.departureAt)),
            infoRow('fields.passengers', h('span', { text: String(ride.passengers) })),
            infoRow('fields.baggage', yesNo(ride.baggage)),
            infoRow('fields.desiredPrice', ride.desiredPrice
                ? moneyEl(ride.desiredPrice)
                : h('span', { i18n: 'card.priceNotSet' })),
            infoRow('fields.contactMethod', h('span', {
                i18n: `contactMethod.${ride.contactMethod}`
            })));
    }

    function rideOfferForm(ride) {
        const form = h('form', { class: 'sg-form', novalidate: true },
            h('div', { class: 'sg-field' },
                h('label', {
                    class: 'sg-label',
                    for: 'ride-offer-price',
                    i18n: 'fields.pricePerPassenger'
                }),
                h('input', {
                    class: 'sg-input',
                    id: 'ride-offer-price',
                    name: 'price',
                    type: 'number',
                    inputmode: 'decimal',
                    min: '0',
                    step: '0.01',
                    'data-keep': 'ride-offer-price'
                })),
            h('div', { class: 'sg-field' },
                h('label', {
                    class: 'sg-label',
                    for: 'ride-offer-comment',
                    i18n: 'fields.comment'
                }),
                h('textarea', {
                    class: 'sg-textarea',
                    id: 'ride-offer-comment',
                    name: 'comment',
                    maxlength: '1000',
                    'data-keep': 'ride-offer-comment'
                })),
            h('button', {
                type: 'submit',
                class: 'sg-btn sg-btn--primary sg-btn--block'
            }, h('span', { i18n: 'rideOffers.sendOffer' })));

        form.addEventListener('submit', event => submitInline(event, form, () => {
            const price = form.elements.price.value.trim();

            if (!price) return { errors: { price: 'required' } };
            if (!moneyValid(price)) return { errors: { price: 'invalid_money' } };

            const comment = form.elements.comment.value.trim() || null;

            return {
                action: withPhone(() => services.sendRideOffer(ride.id, {
                    price,
                    comment
                })),
                successKey: 'rideOffers.offerSent'
            };
        }));

        return form;
    }

    function rideOfferCard(offer, ride, { asPassenger }) {
        const actions = h('div', { class: 'details-item__actions' });

        if (asPassenger && offer.status === 'PENDING'
            && ride.status === 'OPEN' && ride.active) {
            append(actions, actionButton(
                'rideOffers.acceptOffer',
                'primary',
                () => services.acceptRideOffer(offer.id),
                {
                    confirmKey: 'details.mode.acceptRideOffer',
                    confirmParams: { name: offer.driver.name, price: offer.price },
                    successKey: 'rideOffers.accepted'
                }
            ));
        }

        if (!asPassenger && offer.status === 'PENDING'
            && ride.status === 'OPEN' && ride.active) {
            append(actions, actionButton(
                'rideOffers.withdrawOffer',
                'danger',
                () => services.withdrawRideOffer(offer.id),
                {
                    confirmKey: 'rideOffers.withdrawConfirm',
                    successKey: 'rideOffers.withdrawn'
                }
            ));
        }

        if (offer.status === 'ACCEPTED'
            && ['DRIVER_SELECTED', 'COMPLETED'].includes(ride.status)) {
            append(actions, contactsButton(() => services.rideRequestContacts(ride.id)));
        }

        const vehicle = offer.vehicle;

        return h('li', {
                class: `details-item details-offer${offer.status === 'ACCEPTED' ? ' is-selected' : ''}`
            },
            h('div', { class: 'details-item__head' },
                asPassenger
                    ? personRow(offer.driver, h('span', {
                            class: 'sg-muted details-person__sub'
                        },
                        vehicle ? `${vehicle.brand} ${vehicle.model} · ` : '',
                        vehicle ? h('span', { i18n: `vehicleType.${vehicle.type}` }) : null
                    ))
                    : h('span', {
                        class: 'sg-muted details-person__sub',
                        i18n: 'rideOffers.yourOffer'
                    }),
                h('div', { class: 'details-offer__price' },
                    moneyEl(offer.price, 'strong'),
                    statusBadge('offer', offer.status)
                )
            ),
            offer.comment
                ? h('p', { class: 'details-item__text', text: offer.comment })
                : null,
            actions.childElementCount ? actions : null
        );
    }

    function passengerRideOffersPanel(ride, offers) {
        const panel = section(null,
            h('h2', {
                class: 'details-panel__title',
                i18n: 'rideOffers.offersTitle',
                i18nParams: { count: offers.length }
            })
        );

        if (!offers.length) {
            append(panel, hint('rideOffers.noOffers'));
            return panel;
        }

        const sorted = [...offers].sort((a, b) => Number(a.price) - Number(b.price));

        append(panel, h('ul', { class: 'details-list' },
            sorted.map(offer => rideOfferCard(offer, ride, { asPassenger: true }))
        ));

        return panel;
    }

    function driverRideOfferPanel(ride, offers) {
        const account = getAccount();
        const mine = offers.filter(offer => offer.rideRequestId === ride.id);
        const active = mine.find(offer =>
            offer.status === 'PENDING' || offer.status === 'ACCEPTED'
        );
        const panel = section('rideOffers.driverOffersTitle');

        if (active) {
            append(panel, h('ul', { class: 'details-list' },
                rideOfferCard(active, ride, { asPassenger: false })
            ));

            if (active.status === 'ACCEPTED' && ride.status === 'DRIVER_SELECTED') {
                append(panel,
                    actionButton(
                        'rideOffers.complete',
                        'dark',
                        () => services.completeRideRequest(ride.id),
                        {
                            confirmKey: 'rideOffers.completeConfirm',
                            successKey: 'rideOffers.completed',
                            block: true
                        }
                    ),
                    actionButton(
                        'rideOffers.cancel',
                        'danger',
                        () => services.cancelRideRequest(ride.id),
                        {
                            confirmKey: 'rideOffers.cancelConfirm',
                            successKey: 'rideOffers.cancelled',
                            block: true
                        }
                    )
                );
            }

            return panel;
        }

        if (mine.length) {
            append(panel, h('div', { class: 'details-status' },
                statusBadge('offer', mine[0].status)
            ));
        }

        if (ride.status !== 'OPEN' || !ride.active) {
            append(panel, hint('rideOffers.offersClosed'));
            return panel;
        }

        if (dependencies.canOffer && !dependencies.canOffer()) {
            append(panel, dependencies.rolePrompt());
            return panel;
        }

        if (!account.vehicle) {
            const next = encodeURIComponent(`/details.html?type=ride&id=${ride.id}`);
            append(panel,
                hint('details.offers.needVehicle'),
                h('a', {
                    class: 'sg-btn sg-btn--primary sg-btn--block',
                    href: `/profile.html?next=${next}#vehicle`,
                    i18n: 'nav.addVehicle'
                })
            );
            return panel;
        }

        append(panel, rideOfferForm(ride));
        return panel;
    }

    function rideStatePanel(ride, isAuthor) {
        const panel = section('rideOffers.title',
            ride.desiredPrice
                ? h('p', { class: 'details-price' },
                    moneyEl(ride.desiredPrice, 'strong'),
                    h('span', {
                        class: 'sg-muted',
                        i18n: 'details.passenger.perSeat'
                    }))
                : null,
            h('div', { class: 'details-status' },
                statusBadge('ride', ride.status),
                hint(
                    ride.status === 'OPEN' && !ride.active
                        ? 'details.closedByTime'
                        : `rideOffers.status.${ride.status}`,
                    null,
                    ride.status === 'OPEN' && !ride.active ? 'is-warning' : ''
                ))
        );

        if (isAuthor && (ride.status === 'DRIVER_SELECTED'
            || (ride.status === 'OPEN' && ride.active))) {
            append(panel, actionButton(
                'rideOffers.cancel',
                'danger',
                () => services.cancelRideRequest(ride.id),
                {
                    confirmKey: 'rideOffers.cancelConfirm',
                    successKey: 'rideOffers.cancelled',
                    block: true
                }
            ));
        }

        return panel;
    }

    async function renderRide(ride) {
        const account = getAccount();
        const isAuthor = Boolean(account && ride.passenger.id === account.id);

        const main = h('div', { class: 'details-main' },
            h('article', { class: 'sg-card details-card' },
                h('div', { class: 'details-head' },
                    h('div', { class: 'details-head__chips' },
                        h('span', { class: 'sg-chip sg-chip--dark', i18n: 'card.ride' }),
                        statusBadge('ride', ride.status),
                        isAuthor ? h('span', { class: 'sg-chip', i18n: 'details.yours' }) : null
                    ),
                    routeTitle(ride.from, ride.to, 'h1', 'sg-route details-head__route'),
                    h('p', { class: 'details-head__meta sg-muted' },
                        icon('calendar', 0.85),
                        dateTimeEl(ride.departureAt)
                    )
                ),
                dependencies.mapBlock(ride.from, ride.to),
                rideInfo(ride)
            ),
            ride.comment
                ? section('details.passengerComment',
                    h('p', { class: 'details-comment', text: ride.comment }))
                : null
        );

        const aside = h('aside', { class: 'details-aside' }, rideStatePanel(ride, isAuthor));

        if (isAuthor) {
            const offers = await loadAllPages(
                params => services.rideOffers(ride.id, params)
            );
            append(main, passengerRideOffersPanel(ride, offers.items));
        } else if (!account) {
            append(aside, guestPanel('details.guest.ride'));
        } else {
            const offers = await loadAllPages(services.myRideOffers);
            append(aside, driverRideOfferPanel(ride, offers.items));
        }

        append(aside,
            section('details.passengerAuthor',
                personRow(ride.passenger,
                    h('span', {
                        class: 'sg-muted details-person__sub',
                        i18n: 'rideOffers.contactsHidden'
                    }))
            )
        );

        return [main, aside];
    }

    return { renderRide };
}
