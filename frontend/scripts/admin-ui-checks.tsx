import assert from 'node:assert/strict';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { calendarMonth, calendarWeekday, LanguageProvider } from '../src/i18n';
import { SessionProvider } from '../src/session';
import { LayoutProvider } from '../src/layout';
import AdminPage from '../src/pages/AdminPage';
import NotificationsPage, { notificationLink } from '../src/pages/NotificationsPage';
import { CatalogLabel, CatalogSelect } from '../src/components/Catalog';
import { DateTime } from '../src/components/ui';
import { collectPublication, newDraft } from '../src/publications/draft';
import type { Account } from '../src/types';
import { statisticsDate } from '../src/admin/statisticsDate';
import { Shell } from '../src/components/Shell';

export function run() {
    let checked = 0;
    let language = 'ru';
    Object.defineProperty(globalThis, 'localStorage', {
        configurable: true,
        value: { getItem: (key: string) => (key === 'sapargo.language' ? language : null) },
    });
    Object.defineProperty(globalThis, 'window', {
        configurable: true,
        value: { location: { origin: 'http://localhost' } },
    });
    const admin: Account = {
        id: 'admin',
        name: 'Администратор',
        email: 'admin@example.test',
        roles: ['ADMIN'],
        phone: null,
        vehicle: null,
        language: 'ru',
    };
    const date = '2026-11-07T12:00:00+06:00';
    function render(
        path: string,
        account: Account | null,
        populate: (client: QueryClient) => void,
        content = <AdminPage />,
    ) {
        const client = new QueryClient({
            defaultOptions: { queries: { retry: false, staleTime: Infinity } },
        });
        client.setQueryData(['account'], account);
        populate(client);
        const html = renderToStaticMarkup(
            <QueryClientProvider client={client}>
                <LanguageProvider>
                    <LayoutProvider>
                        <SessionProvider>
                            <MemoryRouter initialEntries={[path]}>{content}</MemoryRouter>
                        </SessionProvider>
                    </LayoutProvider>
                </LanguageProvider>
            </QueryClientProvider>,
        );
        assert.doesNotMatch(
            html,
            /(?:adminWorkspace|commissions|catalogs|adminReviews|adminSettings|notifications\.types|notifications\.reasons|admin\.kinds)\.[a-zA-Z_]+/,
        );
        client.clear();
        checked++;
        return html;
    }
    assert.equal(statisticsDate('2026-11-06T18:00:00.000Z'), '07.11');
    assert.equal(statisticsDate('2026-11-07'), '07.11');
    assert.equal(statisticsDate('2026-12-31T18:00:00.000Z'), '01.01');
    assert.equal(statisticsDate('2026-12-31T17:59:59.000Z'), '31.12');
    assert.equal(statisticsDate('2026-12-31T18:00:00.000Z', true), '01.01.2027');
    assert.equal(statisticsDate('2026-11-07', true), '07.11.2026');
    for (language of ['ru', 'ky']) {
        for (const tab of [
            'complaints',
            'reviews',
            'balances',
            'orders',
            'listings',
            'actions',
            'promotions',
        ]) {
            const markup = render('/admin.html?tab=' + tab, admin, () => {});
            assert.doesNotMatch(markup, /<select|<summary>/, tab);
            if (tab === 'actions') {
                assert.match(markup, /class="aw-action-filters" role="group"/);
                assert.equal((markup.match(/type="button" title="[^"]+" aria-pressed=/g) || []).length, 17);
                assert.match(markup, language === 'ru' ? /Изменён тариф/ : /Баа өзгөртүлдү/);
                assert.match(markup, language === 'ru' ? /Отключено/ : /Өчүрүлдү/);
            } else assert.match(markup, /class="aw-tabs" role="group"/, tab);
        }
        const customDay = render('/admin.html?tab=complaints&date=2020-01-08', admin, () => {});
        assert.match(customDay, /type="text"[^>]*value="08.01.2020"/);
        assert.match(customDay, /popover="auto"/);
        const statistics = render('/admin.html?tab=statistics', admin, (client) =>
            client.setQueryData(['admin', admin.id, 'statistics', { period: '30d' }], {
                currency: 'KGS',
                metrics: {
                    users: 2,
                    drivers: 1,
                    vehicles: 1,
                    created: 3,
                    completed: 1,
                    cancelled: 0,
                    turnover: 1500,
                    commissions: 150,
                },
                types: [{ type: 'PASSENGER', count: 3 }],
                daily: [{ day: '2026-11-07', created: 3, completed: 1, commission: 150 }],
            }),
        );
        assert.match(statistics, language === 'ru' ? /Начисленные комиссии/ : /Эсептелген комиссиялар/);
        assert.match(statistics, language === 'ru' ? /Динамика заказов/ : /Буйрутмалардын динамикасы/);
        assert.doesNotMatch(statistics, /statistics\.[a-zA-Z]+/);
        assert.equal((statistics.match(/class="statistics-legend"/g) || []).length, 3);
        const emptyStatistics = render('/admin.html?tab=statistics', admin, (client) =>
            client.setQueryData(['admin', admin.id, 'statistics', { period: '30d' }], {
                currency: 'KGS',
                metrics: { created: 0, completed: 0, turnover: 0, commissions: 0 },
                types: [],
                daily: [],
            }),
        );
        assert.doesNotMatch(emptyStatistics, /statistics\.[a-zA-Z]+/);
        const registrationsOnly = render('/admin.html?tab=statistics&metric=users', admin, (client) =>
            client.setQueryData(['admin', admin.id, 'statistics', { period: '30d' }], {
                currency: 'KGS',
                metrics: { users: 1, created: 0, completed: 0, commissions: 0 },
                types: [],
                daily: [{ day: '2026-11-12', users: 1, created: 0, completed: 0, commission: 0 }],
            }),
        );
        assert.match(registrationsOnly, /class="statistics-charts"/);
        assert.doesNotMatch(emptyStatistics, /class="statistics-charts"/);
        for (const types of [[], [{ type: 'PASSENGER', count: 0 }]]) {
            const completedOnly = render('/admin.html?tab=statistics', admin, (client) =>
                client.setQueryData(['admin', admin.id, 'statistics', { period: '30d' }], {
                    currency: 'KGS',
                    metrics: { created: 0, completed: 1, turnover: 650, commissions: 65 },
                    types,
                    daily: [{ day: '2026-11-12', created: 0, completed: 1, commission: 65 }],
                }),
            );
            assert.match(
                completedOnly,
                language === 'ru' ? /За этот период новых заказов нет/ : /Бул мезгилде жаңы буйрутмалар жок/,
            );
            assert.match(completedOnly, /650/);
            assert.equal((completedOnly.match(/class="statistics-legend"/g) || []).length, 2);
        }
        for (const [path, role] of [
            ['/profile.html', 'ADMIN'],
            ['/admin.html', 'ADMIN'],
            ['/', 'DRIVER'],
            ['/', 'CLIENT'],
        ]) {
            const shell = render(
                path,
                { ...admin, roles: [role] },
                () => {},
                <Shell>
                    <p>Page</p>
                </Shell>,
            );
            assert.match(shell, /<img[^>]*alt="SaparGo"/);
            assert.match(
                shell,
                /href="\/profile.html" class="sg-account__profile"|class="sg-account__profile"[^>]*href="\/profile.html"/,
            );
            assert.doesNotMatch(shell, /sg-account__toggle|sg-dropdown|nav\.[a-zA-Z]+/);
            if (role === 'ADMIN') {
                const header = shell.match(/<header\b[^>]*>[\s\S]*?<\/header>/)?.[0] ?? '';
                assert.match(header, /<span class="sg-logo">/);
                assert.deepEqual(
                    Array.from(header.matchAll(/<a\b[^>]*\bhref="([^"]+)"/g), ([, href]) => href),
                    ['/profile.html', '/profile.html#settings'],
                );
                assert.doesNotMatch(header, /<button\b|<nav\b|sg-admin-heading/);
                assert.doesNotMatch(shell, /sg-bottom/);
            } else {
                assert.match(shell, /data-nav="home"/);
            }
        }
        const deniedStatistics = render(
            '/admin.html?tab=statistics',
            { ...admin, roles: ['CLIENT'] },
            () => {},
        );
        assert.doesNotMatch(deniedStatistics, /statistics-filters/);
        const oldDate = render('/', admin, () => {}, <DateTime value="2020-01-01T09:00:00+06:00" />);
        assert.match(oldDate, language === 'ru' ? /ср/ : /шарш\./);
        const commission = render('/admin.html?tab=commissions', admin, (client) =>
            client.setQueryData(
                ['admin', admin.id, 'commissions', {}],
                [
                    {
                        id: 'g',
                        scope: 'GENERAL',
                        serviceType: null,
                        vehicleType: null,
                        enabled: true,
                        percent: 0,
                        updatedAt: date,
                    },
                    {
                        id: 'v',
                        scope: 'VEHICLE',
                        serviceType: null,
                        vehicleType: 'TRUCK',
                        enabled: false,
                        percent: null,
                        updatedAt: date,
                    },
                ],
            ),
        );
        assert.match(commission, /0%/);
        const newServiceRule = render('/admin.html?tab=commissions&scope=SERVICE&id=new', admin, (client) =>
            client.setQueryData(['admin', admin.id, 'commissions', {}], []),
        );
        assert.match(
            newServiceRule,
            language === 'ru' ? /aria-pressed="true">Комиссии по услугам/ : /aria-pressed="true">Кызмат/,
        );
        assert.match(newServiceRule, /id="commission-target"/);
        assert.match(
            newServiceRule,
            /class="aw-filter aw-filter--wrap"><span[^>]*>[^<]*<\/span><div class="aw-tab-frame"><div id="commission-target"/,
            'Commission targets wrap instead of hiding behind horizontal scroll',
        );
        assert.match(commission, language === 'ru' ? /Комиссия отключена/ : /Комиссия өчүрүлгөн/);
        const catalog = render('/admin.html?tab=catalog&id=c', admin, (client) =>
            client.setQueryData(
                ['admin', admin.id, 'catalog', { kind: 'PARCEL_CATEGORY' }],
                [
                    {
                        id: 'c',
                        kind: 'PARCEL_CATEGORY',
                        code: 'GLASS',
                        nameRu: 'Стекло',
                        nameKy: 'Айнек',
                        active: true,
                        system: false,
                        editable: true,
                        sortOrder: 0,
                        usageCount: 1,
                        deletable: false,
                        updatedAt: date,
                        updatedBy: admin,
                    },
                ],
            ),
        );
        assert.match(catalog, language === 'ru' ? /Стекло/ : /Айнек/);
        assert.match(catalog, /Код · GLASS/);
        assert.doesNotMatch(catalog, /Код \* · GLASS/);
        assert.doesNotMatch(catalog, language === 'ru' ? />Удалить</ : />Өчүрүү</);
        const readonly = render('/admin.html?tab=catalog&kind=SERVICE_TYPE', admin, (client) =>
            client.setQueryData(
                ['admin', admin.id, 'catalog', { kind: 'SERVICE_TYPE' }],
                [
                    {
                        id: 'v',
                        kind: 'SERVICE_TYPE',
                        code: 'TRIP',
                        nameRu: 'Поездка',
                        nameKy: 'Сапар',
                        active: true,
                        system: true,
                        editable: false,
                        usageCount: 1,
                        deletable: false,
                        updatedAt: date,
                    },
                ],
            ),
        );
        assert.doesNotMatch(readonly, language === 'ru' ? />Добавить значение</ : />Маани кошуу</);
        const review = {
            id: 'r',
            author: { id: 'a', name: 'Автор', email: 'a@example.test' },
            recipient: { id: 'd', name: 'Водитель', email: 'd@example.test' },
            rating: 4,
            text: '<script>alert(1)</script>',
            createdAt: date,
            status: 'PUBLISHED',
            hiddenAt: null,
            hiddenBy: null,
            hiddenReason: null,
            orderType: 'PASSENGER',
            orderId: 'order',
        };
        const reviews = render('/admin.html?tab=reviews', admin, (client) =>
            client.setQueryData(
                [
                    'admin',
                    admin.id,
                    'reviews',
                    { authorId: '', recipientId: '', rating: '', status: '', page: 0, size: 20 },
                ],
                { items: [review], page: 0, size: 20, totalElements: 21 },
            ),
        );
        assert.match(reviews, /1 \/ 2/);
        assert.doesNotMatch(reviews, /<script>/);
        const details = render('/admin.html?tab=reviews&id=r', admin, (client) =>
            client.setQueryData(['admin', admin.id, 'reviews/r', {}], {
                review: {
                    ...review,
                    status: 'HIDDEN',
                    hiddenAt: date,
                    hiddenBy: admin,
                    hiddenReason: 'Спам',
                },
                adminActions: [
                    {
                        id: 'action',
                        admin,
                        action: 'REVIEW_HIDDEN',
                        reason: 'Спам',
                        createdAt: date,
                        targetType: 'REVIEW',
                        targetKind: null,
                        targetId: 'r',
                        changes: { status: { to: 'HIDDEN', from: 'PUBLISHED' } },
                    },
                ],
            }),
        );
        assert.match(details, /Спам/);
        if (language === 'ru') assert.match(details, /Было: Опубликован[\s\S]*Стало: Снят с публикации/);
        assert.doesNotMatch(
            details,
            language === 'ru' ? />Снять отзыв с публикации</ : />Пикирди жарыялоодон алуу</,
        );
        const balanceAction = {
            id: 'payment',
            admin,
            createdAt: date,
            action: 'BALANCE_TOPPED_UP',
            targetType: 'BALANCE_OPERATION',
            targetKind: 'TOP_UP',
            targetId: 'operation',
            userId: 'driver',
            changes: { amount: 10000, balance: { from: -61.9, to: 9938.1 } },
        };
        const journal = render('/admin.html?tab=actions', admin, (client) =>
            client.setQueryData(['admin', admin.id, 'actions', { page: 0, size: 20 }], {
                items: [balanceAction],
                page: 0,
                size: 20,
                totalElements: 1,
            }),
        );
        assert.match(journal, /class="aw-changes"/);
        assert.doesNotMatch(journal, /<summary>/);
        if (language === 'ru') {
            assert.match(journal, /10\s000 сом/);
            assert.match(journal, /9\s938,1 сом/);
        }
        const vehicle = {
            id: 'vehicle-1',
            type: 'SEMI_TRUCK',
            brand: 'Volvo',
            model: 'FH',
            licensePlate: '01777AAA',
            color: 'WHITE',
            passengerCapacity: 1,
            loadCapacityKg: 20000,
            bodyType: 'TENT',
            supportsAnimalTransport: false,
            owner: {
                id: 'driver-7',
                name: 'Водитель Фуры',
                email: 'truck@example.test',
                phone: '+996700000007',
            },
            restricted: true,
            restrictedAt: date,
            restrictionReason: 'Документы на проверке',
            restrictedBy: { id: admin.id, name: admin.name },
            createdAt: date,
        };
        const vehicles = render('/admin.html?tab=vehicles&id=vehicle-1', admin, (client) => {
            client.setQueryData(['admin', admin.id, 'vehicles', { page: 0, size: 20 }], {
                items: [vehicle],
                page: 0,
                size: 20,
                totalElements: 1,
            });
            client.setQueryData(['admin', admin.id, 'vehicles/vehicle-1', {}], vehicle);
        });
        assert.match(vehicles, /01 777 AAA/);
        assert.match(vehicles, /Volvo FH/);
        assert.match(vehicles, /href="\/admin\.html\?tab=users&amp;id=driver-7"/);
        assert.match(vehicles, /Документы на проверке/);
        assert.match(vehicles, language === 'ru' ? /Снять ограничение/ : /Чектөөнү алуу/);
        assert.match(vehicles, /targetType=VEHICLE&amp;targetId=vehicle-1/);
        const vehicleJournal = render('/admin.html?tab=actions', admin, (client) =>
            client.setQueryData(['admin', admin.id, 'actions', { page: 0, size: 20 }], {
                items: [
                    {
                        ...balanceAction,
                        id: 'vehicle-action',
                        action: 'VEHICLE_RESTRICTED',
                        targetType: 'VEHICLE',
                        targetKind: null,
                        targetId: 'vehicle-1',
                        reason: 'Документы на проверке',
                        changes: { licensePlate: '01777AAA', vehicle: 'Volvo FH' },
                    },
                ],
                page: 0,
                size: 20,
                totalElements: 1,
            }),
        );
        assert.match(
            vehicleJournal,
            language === 'ru' ? /Ограничено использование автомобиля/ : /Унааны колдонуу чектелди/,
        );
        assert.match(vehicleJournal, /href="\/admin\.html\?tab=vehicles&amp;id=vehicle-1"/);
        const user = {
            id: 'u',
            name: 'Пользователь',
            email: 'u@example.test',
            phone: null,
            roles: ['CLIENT'],
            createdAt: date,
        };
        const users = render('/admin.html?tab=users&q=abc', admin, (client) =>
            client.setQueryData(['admin', admin.id, 'users', { q: 'abc', page: 0, size: 20 }], {
                items: [user],
                page: 0,
                size: 20,
                totalElements: 25,
            }),
        );
        assert.match(users, language === 'ru' ? /Всего записей: 25/ : /Бардык жазуулар: 25/);
        assert.match(users, /1 \/ 2/);
        for (const size of [10, 20, 50]) {
            assert.match(
                users,
                new RegExp(
                    '<button type="button" aria-pressed="' + (size === 20) + '">' + size + '</button>',
                ),
            );
        }
        assert.match(users, /href="\/admin.html\?tab=users&amp;q=abc&amp;id=u"/);
        const nothing = render('/admin.html?tab=users&q=zzz&size=10', admin, (client) =>
            client.setQueryData(['admin', admin.id, 'users', { q: 'zzz', page: 0, size: 10 }], {
                items: [],
                page: 0,
                size: 10,
                totalElements: 0,
            }),
        );
        assert.match(nothing, language === 'ru' ? /Ничего не найдено/ : /Эч нерсе табылган жок/);
        const listing = (id: string, from: string, to: string | null) => ({
            id,
            publicId: 'SGO' + id.toUpperCase(),
            type: 'FREE_TRANSPORT',
            status: 'OPEN',
            author: { id: admin.id, name: 'Водитель' },
            from,
            to,
            removed: false,
            removalReason: null,
            authorRestricted: false,
            visibleInSearch: true,
            link: '/details.html?type=free-transport&id=' + id,
        });
        for (const id of ['area', 'route']) {
            const listings = render('/admin.html?tab=listings&id=' + id, admin, (client) =>
                client.setQueryData(['admin', admin.id, 'listings', { page: 0, size: 20 }], {
                    items: [listing('area', 'Бишкек', null), listing('route', 'Бишкек', 'Ош')],
                    page: 0,
                    size: 20,
                    totalElements: 2,
                }),
            );
            assert.doesNotMatch(listings, /null|undefined|→ <|→ ·|→\s*$/m, id);
            assert.match(listings, /Бишкек → Ош/, id);
            assert.match(listings, id === 'area' ? /<h2>Бишкек<\/h2>/ : /<h2>Бишкек → Ош<\/h2>/, id);
        }
        const linkedListing = render(
            '/admin.html?tab=listings&detailType=FREE_TRANSPORT&id=linked',
            admin,
            (client) =>
                client.setQueryData(
                    ['admin', admin.id, 'listings/FREE_TRANSPORT/linked', {}],
                    listing('linked', 'Ош', 'Нарын'),
                ),
        );
        assert.match(linkedListing, /<h2>Ош → Нарын<\/h2>/);
        assert.doesNotMatch(linkedListing, /href="\/details\.html/);
        const beyond = render('/admin.html?tab=listings&page=9', admin, (client) =>
            client.setQueryData(['admin', admin.id, 'listings', { page: 9, size: 20 }], {
                items: [],
                page: 9,
                size: 20,
                totalElements: 3,
            }),
        );
        assert.match(beyond, language === 'ru' ? /К первой странице/ : /Биринчи бетке/);
        const back = render('/admin.html?tab=users&q=abc&page=1&size=50&id=u', admin, () => {});
        assert.match(back, /href="\/admin.html\?tab=users&amp;q=abc&amp;page=1&amp;size=50"/);
        const clientAccount = { ...admin, roles: ['CLIENT'] };
        const denied = render('/admin.html?tab=commissions', clientAccount, () => {});
        assert.doesNotMatch(denied, language === 'ru' ? />Добавить настройку</ : />Жөндөө кошуу</);
        const labels = render(
            '/',
            clientAccount,
            (client) => {
                client.setQueryData(
                    ['catalog', 'ANIMAL_TYPE'],
                    [{ code: 'YAKS', nameRu: 'Яки', nameKy: 'Топоздор' }],
                );
                client.setQueryData(
                    ['catalog', 'ANIMAL_TYPE', 'labels'],
                    [{ code: 'OLD', nameRu: 'Архивный вид', nameKy: 'Архивдеги түр' }],
                );
            },
            <>
                <CatalogLabel kind="ANIMAL_TYPE" code="OLD" />
                <CatalogSelect
                    kind="ANIMAL_TYPE"
                    id="animal"
                    name="animalType"
                    label="future.animals.type"
                    value="OLD"
                    onChange={() => {}}
                />
            </>,
        );
        assert.match(labels, /value="YAKS"/);
        assert.match(labels, /aria-invalid="true"/);
        assert.match(labels, language === 'ru' ? /Архивный вид/ : /Архивдеги түр/);
        assert.match(labels, /value="OLD" disabled/);
        const notifications = render(
            '/notifications.html',
            clientAccount,
            (client) => {
                client.setQueryData(['notifications', clientAccount.id, 'client', 'ALL'], {
                    pages: [
                        {
                            items: [
                                {
                                    id: 'n',
                                    type: 'REQUEST_CLOSED',
                                    read: false,
                                    createdAt: date,
                                    reason: 'expired',
                                    link: '/details.html?type=trip&id=t',
                                },
                                {
                                    id: 'r',
                                    type: 'REVIEW_HIDDEN',
                                    read: false,
                                    createdAt: date,
                                    reason: 'Причина автора',
                                    link: '/user.html?id=d',
                                },
                            ],
                            page: 0,
                            size: 20,
                            totalElements: 2,
                        },
                    ],
                    pageParams: [0],
                });
                client.setQueryData(['notification-actions', clientAccount.id, 'client', 'ALL'], []);
                client.setQueryData(['notification-summary', clientAccount.id, 'client'], {
                    counts: { ALL: 2, REQUESTS: 1, OFFERS: 0, TRANSPORT: 0 },
                    unreadCount: 2,
                });
            },
            <NotificationsPage />,
        );
        assert.match(notifications, /data-notification-id="n"/);
        assert.match(notifications, /data-notification-id="r"/);
        assert.doesNotMatch(notifications, />expired</);
        assert.match(notifications, /Причина автора/);
    }
    assert.equal(notificationLink('/user.html?id=a', 'http://localhost'), '/user.html?id=a');
    assert.equal(notificationLink('https://other.test/details.html', 'http://localhost'), null);
    assert.equal(notificationLink('javascript:alert(1)', 'http://localhost'), null);
    assert.equal(notificationLink('/api/admin/users', 'http://localhost'), null);
    assert.equal(notificationLink('http://[bad', 'http://localhost'), null);
    for (const type of ['ride', 'animals', 'cargo', 'parcel', 'trip', 'free-transport'] as const) {
        const values = {
            ...newDraft(),
            contactMethod: 'TELEGRAM',
            telegramContact: 'https://t.me/demo_sender',
        };
        assert.equal(collectPublication(type, values, admin).body.telegramContact, '@demo_sender');
        assert.equal(
            collectPublication(type, { ...values, telegramContact: '?' }, admin).errors.telegramContact,
            'invalid',
        );
        const whatsapp = collectPublication(type, { ...values, contactMethod: 'WHATSAPP' }, admin);
        assert.equal(whatsapp.body.contactMethod, 'WHATSAPP');
        assert.equal(whatsapp.body.telegramContact, undefined);
    }
    const draft = { ...newDraft(), animalType: 'YAKS' };
    assert.equal(
        collectPublication('animals', draft, { ...admin, roles: ['CLIENT'] }).errors.animalType,
        undefined,
    );
    assert.equal(calendarMonth(new Date('2026-11-01T12:00:00Z'), 'ky'), '2026-ж., ноябрь');
    assert.deepEqual(
        Array.from({ length: 7 }, (_, index) => calendarWeekday(index, 'ky')),
        ['дүй.', 'шейш.', 'шарш.', 'бейш.', 'жума', 'ишм.', 'жек.'],
    );
    return checked + 8;
}
