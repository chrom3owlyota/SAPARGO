export const MAX_ANIMAL_COUNT = 10_000;

export function validAnimalCount(value: string) {
    return /^\d+$/.test(value) && Number(value) >= 1 && Number(value) <= MAX_ANIMAL_COUNT;
}

export function normalizeTelegram(value: string) {
    const raw = value.trim().replace(/^(?:https:\/\/)?t\.me\//, '');
    if (/^\+[1-9]\d{6,14}$/.test(raw)) return raw;
    const name = raw.startsWith('@') && raw === value.trim() ? raw.slice(1) : raw;
    return /^[a-zA-Z][a-zA-Z0-9_]{4,31}$/.test(name) ? '@' + name : '';
}
