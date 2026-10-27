const paths = {
    home: ['M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1Z'],
    search: ['M20 20l-4.8-4.8', 'M17 10a7 7 0 1 1-14 0 7 7 0 0 1 14 0'],
    plus: ['M12 7v10M7 12h10', 'M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3Z'],
    inbox: ['M4 5h16l2 11v4H2v-4Z', 'M2 14h6l2 3h4l2-3h6'],
    user: ['M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0', 'M15 9a3 3 0 1 1-6 0 3 3 0 0 1 6 0', 'M6.5 19a5.6 5.6 0 0 1 11 0'],
    bell: ['M5 16V10a7 7 0 0 1 14 0v6l2 3H3Z', 'M10 22h4M11 2h2'],
    menu: ['M4 6h16M4 12h16M4 18h16'],
    close: ['M6 6l12 12M18 6 6 18'],
    'chevron-right': ['m9 5 7 7-7 7'],
    'chevron-left': ['m15 5-7 7 7 7'],
    'chevron-down': ['m5 9 7 7 7-7'],
    'arrow-right': ['M4 12h16m-6-6 6 6-6 6'],
    'arrow-left': ['M20 12H4m6-6-6 6 6 6'],
    car: ['m5 8 1.5-5h11L19 8', 'M4 8h16a2 2 0 0 1 2 2v7H2v-7a2 2 0 0 1 2-2Z', 'M4 17v4h3v-4M17 17v4h3v-4M6 12h2M16 12h2'],
    truck: ['M2 5h12v13H2Z', 'M14 9h5l3 5v4h-8', 'M6.5 20a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5M17.5 20a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5'],
    package: ['m12 2 9 5v10l-9 5-9-5V7Z', 'm3 7 9 5 9-5M12 12v10M7.5 4.5l9 5'],
    paw: ['M8 13c1-3 7-3 8 0l3 4c2 4-3 6-7 3-4 3-9 1-7-3Z', 'M6 8a2 3 0 1 1-4 0 2 3 0 0 1 4 0M22 8a2 3 0 1 1-4 0 2 3 0 0 1 4 0M11 5a2 3 0 1 1-4 0 2 3 0 0 1 4 0M17 5a2 3 0 1 1-4 0 2 3 0 0 1 4 0'],
    megaphone: ['m4 9 12-4v14L4 15H2V9Zm4 7 2 6H6l-2-7M20 8l2-2M20 16l2 2M20 12h3'],
    heart: ['M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8L12 21l8.8-8.6a5.5 5.5 0 0 0 0-7.8Z'],
    settings: ['M4 6h16M4 18h16M4 12h16', 'M9 3v6M16 9v6M8 15v6'],
    logout: ['M9 3H4v18h5M9 12h12m-4-4 4 4-4 4'],
    phone: ['M6 3 3 5c0 8 8 16 16 16l2-3-5-4-2 2-6-6 2-2Z'],
    calendar: ['M6 5h12a3 3 0 0 1 3 3v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a3 3 0 0 1 3-3ZM7 2v6M17 2v6M3 11h18'],
    pin: ['M19 10c0 5-7 12-7 12S5 15 5 10a7 7 0 1 1 14 0Z', 'M14.5 10a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0'],
    map: ['m3 5 6-3 6 3 6-3v17l-6 3-6-3-6 3Z', 'M9 2v17M15 5v17'],
    shield: ['m12 2 8 3v7c0 5-8 10-8 10S4 17 4 12V5Z', 'm8 12 3 3 5-6'],
    star: ['m12 2 3 6.3 7 .9-5.1 4.9 1.3 6.9-6.2-3.3L5.8 21l1.3-6.9L2 9.2l7-.9Z'],
    add: ['M12 5v14M5 12h14'],
    minus: ['M5 12h14'],
    check: ['m5 12 4 4L19 6'],
    eye: ['M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12Z', 'M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0'],
    lock: ['M7 10V7a5 5 0 0 1 10 0v3', 'M6 10h12a2 2 0 0 1 2 2v8H4v-8a2 2 0 0 1 2-2ZM12 14v3'],
    mail: ['M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Z', 'm3 6 9 7 9-7'],
    clock: ['M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0', 'M12 6v6l4 3'],
    bag: ['M7 7V5a3 3 0 0 1 3-3h4a3 3 0 0 1 3 3v2', 'M5 7h14a2 2 0 0 1 2 2v11H3V9a2 2 0 0 1 2-2ZM7 7v13M17 7v13'],
    users: ['M15 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0', 'M3 21v-2a8 8 0 0 1 16 0v2M18 3a4 4 0 0 1 0 8M21 15a7 7 0 0 1 2 6'],
    weight: ['M15 5a3 3 0 1 1-6 0 3 3 0 0 1 6 0', 'M6 8h12l4 13H2Z'],
    warning: ['M10.3 3.5 2 18a2 2 0 0 0 1.7 3h16.6a2 2 0 0 0 1.7-3L13.7 3.5a2 2 0 0 0-3.4 0Z', 'M12 8v5M12 17v.1'],
    info: ['M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0', 'M12 11v6M12 7v.1'],
    refresh: ['M20 8a9 9 0 1 0 1 8M20 2v6h-6'],
    list: ['M9 6h12M9 12h12M9 18h12M3 6h.1M3 12h.1M3 18h.1'],
    history: ['M3 10a9 9 0 1 1 1 7M3 4v6h6', 'M12 7v5l4 3']
};

export function appIcon(name, size = 24) {
    const namespace = 'http://www.w3.org/2000/svg';
    const svg = document.createElementNS(namespace, 'svg');
    const attributes = {
        class: 'sg-icon sg-app-icon', viewBox: '0 0 24 24', width: size, height: size,
        fill: 'none', stroke: 'currentColor', 'stroke-width': '1.65',
        'stroke-linecap': 'round', 'stroke-linejoin': 'round', 'aria-hidden': 'true', focusable: 'false'
    };
    Object.entries(attributes).forEach(([key, value]) => svg.setAttribute(key, value));
    for (const data of paths[name] || paths['chevron-right']) {
        const path = document.createElementNS(namespace, 'path');
        path.setAttribute('d', data);
        svg.append(path);
    }
    return svg;
}

export function hydrateIcons(root = document) {
    root.querySelectorAll('[data-icon]').forEach(slot => {
        const size = Number(slot.dataset.iconSize) || 24;
        slot.replaceChildren(appIcon(slot.dataset.icon, size));
    });
}
