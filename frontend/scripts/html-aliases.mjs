import { readFile, writeFile } from 'node:fs/promises';

const pages = [
    'map-demo',
    'auth',
    'login',
    'register',
    'profile',
    'user',
    'create',
    'details',
    'notifications',
    'messages',
    'complaints',
    'balance',
    'favorites',
    'animals',
    'admin',
    'admin-user',
    'forgot-password',
    'reset-password',
];
const html = await readFile(new URL('../dist/index.html', import.meta.url), 'utf8');
await Promise.all(pages.map((page) => writeFile(new URL(`../dist/${page}.html`, import.meta.url), html)));
