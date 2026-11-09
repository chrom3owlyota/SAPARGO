import { locales } from '../i18n';
import type { Language } from '../types';

export function statisticsDate(value: string, language: Language, full = false) {
    return new Intl.DateTimeFormat(locales[language], {
        day: '2-digit',
        month: full ? 'long' : '2-digit',
        ...(full ? { year: 'numeric' } : {}),
        timeZone: 'Asia/Bishkek',
    }).format(new Date(value));
}
