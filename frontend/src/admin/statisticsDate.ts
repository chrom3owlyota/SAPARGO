export function statisticsDate(value: string, full = false) {
    return new Intl.DateTimeFormat('ru-RU', {
        day: '2-digit',
        month: '2-digit',
        ...(full ? { year: 'numeric' } : {}),
        timeZone: 'Asia/Bishkek',
    }).format(new Date(value));
}
