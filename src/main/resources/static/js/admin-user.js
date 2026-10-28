import { initPage } from './layout.js';
import { services } from './services.js';
import { translate } from './i18n.js';
import { h, icon, avatar, dateTimeEl, renderState, readQuery, formatNumber } from './ui.js';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

const root = document.getElementById('admin-user-root');
const userId = readQuery().get('id') || '';

function infoRow(labelKey, value) {
    return h('div', { class: 'profile-info__row' }, h('dt', { i18n: labelKey }), h('dd', {}, value));
}

function text(value) {
    return value ? h('span', { text: value }) : h('span', { class: 'sg-muted', text: '—' });
}

function backLink() {
    return h('a', { class: 'sg-btn sg-btn--ghost sg-btn--sm admin__back', href: '/admin.html' },
        icon('arrow-left'), h('span', { i18n: 'admin.back' }));
}

function vehicleSection(vehicle) {
    const section = h('section', { class: 'sg-card sg-card--pad profile-section' },
        h('h2', { i18n: 'admin.vehicleTitle' }));
    if (!vehicle) {
        section.append(h('p', { class: 'sg-muted admin__empty', i18n: 'admin.noVehicle' }));
        return section;
    }
    section.append(h('dl', { class: 'profile-info' },
        infoRow('vehicle.fields.type', h('span', { i18n: `vehicleType.${vehicle.type}` })),
        infoRow('vehicle.fields.brand', h('span', { text: `${vehicle.brand} ${vehicle.model}` })),
        infoRow('vehicle.fields.color', h('span', { text: vehicle.color })),
        infoRow('vehicle.fields.licensePlate', h('span', { text: vehicle.licensePlate })),
        infoRow('vehicle.fields.passengerCapacity', h('span', { text: String(vehicle.passengerCapacity) })),
        vehicle.loadCapacityKg ? infoRow('vehicle.fields.loadCapacityKg', h('span', { text: formatNumber(vehicle.loadCapacityKg, 3) })) : null,
        vehicle.bodyType ? infoRow('vehicle.fields.bodyType', h('span', { i18n: `bodyType.${vehicle.bodyType}` })) : null));
    return section;
}

function render(user) {
    root.replaceChildren(
        backLink(),
        h('article', { class: 'sg-card sg-card--pad profile-section' },
            h('div', { class: 'profile__head' },
                avatar(user.name),
                h('div', { class: 'profile__title' },
                    h('h1', { text: user.name }),
                    h('div', { class: 'profile__roles' },
                        user.roles.map(role => h('span', { class: `sg-chip${role === 'ADMIN' ? ' sg-chip--dark' : ''}`, i18n: `profile.roles.${role}` }))))),
            h('p', { class: 'sg-alert admin__readonly' }, icon('lock'), h('span', { i18n: 'admin.readOnly' })),
            h('dl', { class: 'profile-info' },
                infoRow('admin.email', text(user.email)),
                infoRow('admin.phone', user.phone ? text(user.phone) : h('span', { class: 'sg-muted', i18n: 'admin.noPhone' })),
                infoRow('admin.language', h('span', { i18n: `profile.languages.${user.language}` })),
                infoRow('admin.registered', dateTimeEl(user.createdAt, 'datetime', 'span')),
                infoRow('admin.updated', dateTimeEl(user.updatedAt, 'datetime', 'span')))),
        vehicleSection(user.vehicle));
    translate(root);
    document.title = `${user.name} · SaparGO`;
}

function renderNotFound() {
    renderState(root, 'error', {
        titleKey: 'admin.notFoundTitle',
        textKey: 'admin.notFoundText',
        action: h('a', { class: 'sg-btn sg-btn--primary', href: '/admin.html', i18n: 'admin.back' })
    });
    translate(root);
}

async function load() {
    if (!UUID.test(userId)) {
        renderNotFound();
        return;
    }
    renderState(root, 'loading');
    translate(root);
    try {
        render(await services.adminUser(userId));
    } catch (error) {
        if (error.status === 404) {
            renderNotFound();
            return;
        }
        renderState(root, 'error', { onRetry: load });
        translate(root);
    }
}

async function start() {
    await initPage({ active: 'admin' });
    await load();
}

start();
