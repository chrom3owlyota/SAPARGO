const STORAGE_KEY = 'sapargo.language';
const LANGUAGES = ['ru', 'ky'];
const DEFAULT_LANGUAGE = 'ru';
const LOCALES = { ru: 'ru-RU', ky: 'ky-KG' };
const FILES = { ru: 'ru', ky: 'kg' };

const dictionaries = {};
let current = DEFAULT_LANGUAGE;
let languageRequest = 0;

function readStoredLanguage() {
    try {
        const value = localStorage.getItem(STORAGE_KEY);
        return LANGUAGES.includes(value) ? value : null;
    } catch {
        return null;
    }
}

function storeLanguage(language) {
    try {
        localStorage.setItem(STORAGE_KEY, language);
    } catch {
        return;
    }
}

async function loadDictionary(language) {
    if (dictionaries[language]) return dictionaries[language];
    try {
        const url = new URL(`../i18n/${FILES[language]}.json`, import.meta.url);
        const response = await fetch(url);
        dictionaries[language] = response.ok ? await response.json() : {};
    } catch {
        dictionaries[language] = {};
    }
    return dictionaries[language];
}

function lookup(dictionary, key) {
    return key.split('.').reduce((node, part) => (node && typeof node === 'object' ? node[part] : undefined), dictionary);
}

function pluralForm(entry, count) {
    const rule = new Intl.PluralRules(LOCALES[current]).select(count);
    return entry[rule] ?? entry.other ?? entry.many ?? Object.values(entry)[0];
}

function interpolate(text, params) {
    return text.replace(/\{(\w+)\}/g, (match, name) => (params[name] ?? match));
}

export function t(key, params = {}) {
    let entry = lookup(dictionaries[current], key);
    if (entry === undefined || entry === '') entry = lookup(dictionaries[DEFAULT_LANGUAGE], key);
    if (entry === undefined) return key;
    if (typeof entry === 'object') entry = pluralForm(entry, Number(params.count) || 0);
    return interpolate(String(entry), params);
}

export function list(key) {
    const entry = lookup(dictionaries[current], key);
    if (Array.isArray(entry) && entry.length) return entry;
    const fallback = lookup(dictionaries[DEFAULT_LANGUAGE], key);
    return Array.isArray(fallback) ? fallback : [];
}

export function has(key) {
    return lookup(dictionaries[current], key) !== undefined || lookup(dictionaries[DEFAULT_LANGUAGE], key) !== undefined;
}

export function getLanguage() {
    return current;
}

export function getLocale() {
    return LOCALES[current];
}

function readParams(element) {
    const raw = element.dataset.i18nParams;
    if (!raw) return {};
    try {
        return JSON.parse(raw);
    } catch {
        return {};
    }
}

const ATTRIBUTE_BINDINGS = [
    ['i18nPlaceholder', 'placeholder'],
    ['i18nAria', 'aria-label'],
    ['i18nTitle', 'title']
];

export function translate(root = document) {
    applyDocumentLanguage();
    root.querySelectorAll('[data-i18n]').forEach(element => {
        element.textContent = t(element.dataset.i18n, readParams(element));
    });
    for (const [dataKey, attribute] of ATTRIBUTE_BINDINGS) {
        const selector = `[data-${dataKey.replace(/[A-Z]/g, c => `-${c.toLowerCase()}`)}]`;
        root.querySelectorAll(selector).forEach(element => {
            element.setAttribute(attribute, t(element.dataset[dataKey], readParams(element)));
        });
    }
    document.dispatchEvent(new CustomEvent('sapargo:translate', { detail: { root } }));
}

export function setText(element, key, params) {
    element.dataset.i18n = key;
    if (params) element.dataset.i18nParams = JSON.stringify(params);
    else delete element.dataset.i18nParams;
    element.textContent = t(key, params);
    return element;
}

function applyDocumentLanguage() {
    document.documentElement.lang = current;
    document.querySelectorAll('[data-language]').forEach(button => {
        const active = button.dataset.language === current;
        button.classList.toggle('is-active', active);
        button.setAttribute('aria-pressed', String(active));
    });
}

export async function setLanguage(language, { persist = true } = {}) {
    if (!LANGUAGES.includes(language)) return;
    const request = ++languageRequest;
    await loadDictionary(language);
    if (request !== languageRequest) return;
    current = language;
    if (persist) storeLanguage(language);
    translate(document);
    document.dispatchEvent(new CustomEvent('sapargo:language', { detail: { language } }));
}

export async function initI18n() {
    const language = readStoredLanguage() || DEFAULT_LANGUAGE;
    await Promise.all([...new Set([DEFAULT_LANGUAGE, language])].map(loadDictionary));
    current = language;
    translate(document);
    document.addEventListener('click', event => {
        const button = event.target.closest('[data-language]');
        if (!button) return;
        setLanguage(button.dataset.language);
    });
}
