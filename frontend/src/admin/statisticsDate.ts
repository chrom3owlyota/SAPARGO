export function statisticsDate(value: string, full = false, locale = 'ru-RU') {
    return new Intl.DateTimeFormat(locale, {
        day: '2-digit',
        month: '2-digit',
        ...(full ? { year: 'numeric' } : {}),
        timeZone: 'Asia/Bishkek',
    }).format(new Date(value));
}
