import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import ru from './i18n/ru.json';
import ky from './i18n/kg.json';
import en from './i18n/en.json';
import type { Language } from './types';

type Dictionary = { [key: string]: string | string[] | Dictionary };
const dictionaries: Record<Language, Dictionary> = { ru, ky, en };
export const languages: Language[] = ['ru', 'ky', 'en'];
export const locales = { ru: 'ru-RU', ky: 'ky-KG', en: 'en-GB' };
export const isLanguage = (value: unknown): value is Language => languages.includes(value as Language);
export function saved(key: string, fallback: string) {
    try {
        return localStorage.getItem(key) || fallback;
    } catch {
        return fallback;
    }
}
export function save(key: string, value: string) {
    try {
        localStorage.setItem(key, value);
    } catch {
        return;
    }
}
function lookup(dictionary: Dictionary, key: string): string | string[] | Dictionary | undefined {
    let entry: string | string[] | Dictionary | undefined = dictionary;
    for (const part of key.split('.'))
        entry = entry && typeof entry === 'object' && !Array.isArray(entry) ? entry[part] : undefined;
    return entry;
}
export function translate(language: Language, key: string, params: Record<string, string | number> = {}) {
    let entry = lookup(dictionaries[language], key) ?? lookup(ru, key);
    if (entry && typeof entry === 'object' && !Array.isArray(entry)) {
        entry =
            entry[new Intl.PluralRules(locales[language]).select(Number(params.count) || 0)] ??
            entry.other ??
            entry.many;
    }
    return typeof entry === 'string'
        ? entry.replace(/\{(\w+)\}/g, (match, name) => String(params[name] ?? match))
        : key;
}
export function hasTranslation(key: string, language?: Language) {
    return lookup(language ? dictionaries[language] : ru, key) !== undefined;
}
export function localName(item: { nameRu: string; nameKy: string }, language: Language, key?: string) {
    if (language === 'ky') return item.nameKy;
    if (language === 'en' && key && hasTranslation(key, 'en')) return translate('en', key);
    return item.nameRu;
}

export function calendarMonth(date: Date, language: Language) {
    return language === 'ky'
        ? translate(language, 'calendar.monthYear', {
              year: date.getUTCFullYear(),
              month: translate(language, `calendar.months.${date.getUTCMonth()}`).toLowerCase(),
          })
        : new Intl.DateTimeFormat(locales[language], {
              month: 'long',
              year: 'numeric',
              timeZone: 'UTC',
          }).format(date);
}

export function calendarWeekday(index: number, language: Language) {
    return language === 'ky'
        ? translate(language, `calendar.weekdays.${index}`)
        : new Intl.DateTimeFormat(locales[language], {
              weekday: 'short',
              timeZone: 'UTC',
          }).format(new Date(Date.UTC(2026, 0, 5 + index)));
}

const LanguageContext = createContext({
    language: 'ru' as Language,
    setLanguage: (_language: Language) => {},
});
export function LanguageProvider({ children }: { children: ReactNode }) {
    const [language, update] = useState<Language>(() => {
        const value = saved('sapargo.language', 'ru');
        return isLanguage(value) ? value : 'ru';
    });
    useEffect(() => {
        document.documentElement.lang = language;
    }, [language]);
    function setLanguage(next: Language) {
        update(next);
        save('sapargo.language', next);
    }
    return <LanguageContext value={{ language, setLanguage }}>{children}</LanguageContext>;
}
export function useLanguage() {
    const context = useContext(LanguageContext);
    return {
        ...context,
        t: (key: string, params?: Record<string, string | number>) =>
            translate(context.language, key, params),
    };
}
