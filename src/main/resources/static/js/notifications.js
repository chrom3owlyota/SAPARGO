import { services } from './services.js';
import { t, translate } from './i18n.js';
import { h, icon, dateTimeEl, formatDateTime, formatMoney, renderState, runBusy } from './ui.js';

const PAGE_SIZE = 20;
const REFRESH_MS = 30000;

function badgeText(count) {
    return count > 99 ? '99+' : String(count);
}

function notificationItem(notification, onOpen) {
    const params = {
        driver: notification.driverName,
        price: notification.price == null ? '' : formatMoney(notification.price),
        cargo: notification.cargoType,
        from: notification.from,
        to: notification.to,
        reason: notification.reason,
        restriction: notification.restrictionType ? t(`notifications.restrictions.${notification.restrictionType}`) : '',
        until: notification.endsAt
            ? t('notifications.until', { date: formatDateTime(notification.endsAt) })
            : t('notifications.permanent')
    };
    const link = h('a', {
            class: `sg-notify__item${notification.read ? '' : ' is-unread'}`,
            href: notification.link
        },
        h('span', { class: 'sg-notify__dot', 'aria-hidden': 'true' }),
        h('span', { class: 'sg-notify__body' },
            h('span', { class: 'sg-notify__text', i18n: `notifications.types.${notification.type}`, i18nParams: params }),
            h('span', { class: 'sg-notify__time' },
                notification.read ? null : h('span', { class: 'sg-visually-hidden', i18n: 'notifications.unreadMark' }),
                dateTimeEl(notification.createdAt))));
    link.addEventListener('click', event => onOpen(event, notification, link));
    return h('li', {}, link);
}

export function notificationBell() {
    const badge = h('span', { class: 'sg-notify__badge', 'aria-hidden': 'true', hidden: true });
    const toggle = h('button', {
        type: 'button', class: 'sg-icon-btn sg-notify__toggle', 'aria-haspopup': 'true',
        'data-i18n-aria': 'notifications.open', 'aria-label': 'Уведомления'
    }, icon('bell'), badge);
    const list = h('ul', { class: 'sg-notify__list' });
    const message = h('div', { class: 'sg-notify__state' });
    const more = h('button', { type: 'button', class: 'sg-btn sg-btn--ghost sg-btn--sm sg-notify__more', i18n: 'feed.loadMore', hidden: true });
    const panel = h('div', { class: 'sg-dropdown sg-notify__panel', 'uk-dropdown': 'mode: click; pos: bottom-right; offset: 8; shift: true; flip: false' },
        h('div', { class: 'sg-notify__head' }, h('strong', { i18n: 'notifications.title' })),
        h('div', { class: 'sg-notify__scroll', 'aria-live': 'polite' }, list, message, more));
    const root = h('div', { class: 'sg-notify' }, toggle, panel);

    let page = 0;
    let stopped = false;
    let listToken = 0;

    function setCount(count) {
        badge.hidden = count < 1;
        badge.textContent = badgeText(count);
        if (count > 0) {
            toggle.dataset.i18nAria = 'notifications.openUnread';
            toggle.dataset.i18nParams = JSON.stringify({ count });
        } else {
            toggle.dataset.i18nAria = 'notifications.open';
            delete toggle.dataset.i18nParams;
        }
        translate(root);
    }

    async function refreshCount() {
        if (stopped || document.hidden) return;
        try {
            const { count } = await services.unreadNotificationCount();
            setCount(count);
        } catch (error) {
            if (error.status === 401) stopped = true;
        }
    }

    async function open(event, notification, link) {
        if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) {
            if (!notification.read) void services.readNotification(notification.id).then(refreshCount, () => {});
            return;
        }
        event.preventDefault();
        if (!notification.read) {
            link.setAttribute('aria-busy', 'true');
            try {
                await services.readNotification(notification.id);
            } catch {
                link.removeAttribute('aria-busy');
            }
        }
        window.location.href = notification.link;
    }

    async function loadPage({ append = false } = {}) {
        const token = ++listToken;
        if (!append) {
            page = 0;
            list.replaceChildren();
            more.hidden = true;
            renderState(message, 'loading');
            translate(message);
        }
        try {
            const result = await services.notifications({ page, size: PAGE_SIZE });
            if (token !== listToken) return;
            message.replaceChildren();
            message.removeAttribute('aria-busy');
            list.append(...result.items.map(item => notificationItem(item, open)));
            if (!result.totalElements) {
                renderState(message, 'empty', { icon: 'bell', titleKey: 'notifications.emptyTitle', textKey: 'notifications.emptyText' });
            }
            more.hidden = (page + 1) * PAGE_SIZE >= result.totalElements;
            page++;
            translate(panel);
        } catch {
            if (token !== listToken) return;
            renderState(message, 'error', { onRetry: () => loadPage({ append }) });
            translate(message);
        }
    }

    more.addEventListener('click', () => runBusy(more, () => loadPage({ append: true })));
    panel.addEventListener('beforeshow', () => {
        void loadPage();
        void refreshCount();
    });
    document.addEventListener('visibilitychange', () => {
        if (!document.hidden) void refreshCount();
    });
    window.setInterval(refreshCount, REFRESH_MS);
    void refreshCount();
    return root;
}
