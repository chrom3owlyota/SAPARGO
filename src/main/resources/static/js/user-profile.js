import { initPage, getAccount } from './layout.js';
import { services } from './services.js';
import { translate } from './i18n.js';
import { freeTransportCard } from './free-transport.js';
import { reviewList } from './reviews.js';
import { h, icon, avatar, dateTimeEl, renderState, readQuery, formatNumber, runBusy } from './ui.js';

const root = document.getElementById('public-profile');
const userId = readQuery().get('id');

function stat(value, labelKey) {
    return h('div', { class: 'public-profile__stat' },
        h('strong', { text: value }),
        h('span', { i18n: labelKey }));
}

function render(profile) {
    const own = getAccount()?.id === profile.id;
    const vehicle = profile.vehicle
        ? h('p', { class: 'sg-muted public-profile__vehicle' }, icon('car', 0.85), ' ',
            h('span', { i18n: `vehicleType.${profile.vehicle.type}` }), ` · ${profile.vehicle.brand}`)
        : h('p', { class: 'sg-muted', i18n: 'publicProfile.noVehicle' });
    const rating = profile.rating === null || profile.rating === undefined
        ? h('span', { i18n: 'reviews.noRatings' })
        : h('span', { text: formatNumber(profile.rating, 1) });
    const content = [
        h('a', { class: 'public-profile__back', href: own ? '/profile.html' : '/?view=search' }, icon('chevron-left'), h('span', { i18n: own ? 'nav.profile' : 'nav.search' })),
        h('article', { class: 'sg-card sg-card--pad public-profile__card' },
            h('div', { class: 'profile__head' },
                avatar(profile.name),
                h('div', { class: 'profile__title' },
                    h('h1', { text: profile.name }),
                    h('p', { class: 'sg-muted' }, h('span', { i18n: 'publicProfile.since' }), ' ',
                        dateTimeEl(profile.registeredAt, 'date', 'span'))),
                own ? h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm', href: '/profile.html', i18n: 'publicProfile.edit' }) : null),
            vehicle,
            h('div', { class: 'public-profile__stats' },
                stat(String(profile.completedTransports), 'publicProfile.completed'),
                h('div', { class: 'public-profile__stat' }, h('strong', {}, rating), h('span', { i18n: 'publicProfile.rating' })),
                stat(String(profile.reviewsCount), 'publicProfile.reviewsCount'))),
        profile.vehicle ? freeTransportsSection(profile.id) : null,
        h('section', { class: 'sg-card sg-card--pad public-profile__reviews', id: 'reviews' },
            h('h2', { i18n: 'publicProfile.reviewsTitle' }),
            reviewList(profile.id))];
    root.replaceChildren(...content.filter(Boolean));
    translate(root);
    document.title = `${profile.name} · SaparGo`;
    if (window.location.hash === '#reviews') requestAnimationFrame(() => document.getElementById('reviews')?.scrollIntoView({ block: 'start' }));
}

function freeTransportsSection(driverId) {
    const list = h('div', { class: 'feed-grid' });
    const more = h('button', { type: 'button', class: 'sg-btn sg-btn--outline', i18n: 'feed.loadMore', hidden: true });
    const message = h('div');
    const section = h('section', { class: 'public-profile__transports' },
        h('h2', { i18n: 'freeTransport.title' }), list, message, more);
    let page = 0;
    async function loadPage() {
        renderState(message, 'loading');
        try {
            const result = await services.driverFreeTransports(driverId, { page, size: 6 });
            list.append(...result.items.map(freeTransportCard));
            message.replaceChildren();
            message.removeAttribute('aria-busy');
            more.hidden = (page + 1) * result.size >= result.totalElements;
            page++;
            if (!result.totalElements) renderState(message, 'empty', { titleKey: 'home.noOffers' });
            translate(section);
        } catch {
            renderState(message, 'error', { onRetry: () => runBusy(more, loadPage) });
        }
    }
    more.addEventListener('click', () => runBusy(more, loadPage));
    void loadPage();
    return section;
}

async function load() {
    if (!userId) {
        renderNotFound();
        return;
    }
    renderState(root, 'loading');
    try {
        render(await services.getPublicProfile(userId));
    } catch (error) {
        if (error.status === 404 || error.status === 400) renderNotFound();
        else renderState(root, 'error', { textKey: 'states.errorText', onRetry: load });
    }
}

function renderNotFound() {
    renderState(root, 'error', {
        titleKey: 'publicProfile.notFoundTitle',
        textKey: 'publicProfile.notFoundText',
        action: h('a', { class: 'sg-btn sg-btn--primary', href: '/', i18n: 'details.backToFeed' })
    });
}

async function start() {
    await initPage({ active: 'user' });
    await load();
}

start();
