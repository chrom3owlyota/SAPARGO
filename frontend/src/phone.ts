export type PhoneCountry = {
    id: string;
    nameRu: string;
    nameKy: string;
    callingCode: string;
    nationalPattern: string;
    nationalLengths: number[];
    example: string;
};
export type PhoneValue = { country: string; national: string };
export const compactPhone = (value: string) => value.replace(/[ ()\-\t\r\n]/g, '');

const nationalDisplayGroups: Record<string, number[]> = {
    AM: [2, 3, 3],
    AZ: [2, 3, 2, 2],
    BY: [2, 3, 2, 2],
    KZ: [3, 3, 2, 2],
    MD: [2, 3, 3],
    RU: [3, 3, 2, 2],
    TM: [2, 3, 3],
    UZ: [2, 3, 2, 2],
};

export function formatNationalPhone(value: string, country?: string) {
    if (!country || !/^\d+$/.test(value)) return value;
    const parts: string[] = [];
    let offset = 0;
    for (const size of nationalDisplayGroups[country] || [3, 3, 3]) {
        parts.push(value.slice(offset, offset + size));
        offset += size;
    }
    parts.push(value.slice(offset));
    return parts.filter(Boolean).join(' ');
}

export function acceptsPhone(country: PhoneCountry, national: string) {
    return (
        /^[0-9]+$/.test(national) &&
        !/^0+$/.test(national) &&
        country.nationalLengths.includes(national.length) &&
        country.callingCode.length - 1 + national.length <= 15 &&
        new RegExp(`^(?:${country.nationalPattern})$`).test(national)
    );
}

export function splitPhone(value: string, countries: PhoneCountry[], preferred = 'KG'): PhoneValue {
    const compact = compactPhone(value).replace(/^00/, '+');
    if (!compact) return { country: preferred, national: '' };
    if (!compact.startsWith('+')) return { country: '', national: value };
    const candidates = countries.filter((country) => compact.startsWith(country.callingCode));
    const valid = candidates.filter((country) =>
        acceptsPhone(country, compact.slice(country.callingCode.length)),
    );
    const pool = valid.length ? valid : candidates;
    // +7 service ranges can be shared; keep an explicit choice. For old invalid data
    // use the geographic leading digit only to suggest a country, never to validate it.
    const selected =
        pool.find((country) => country.id === preferred) ||
        (pool.length > 1
            ? pool.find((country) => country.id === (compact.startsWith('+77') ? 'KZ' : 'RU'))
            : pool[0]);
    return selected
        ? { country: selected.id, national: compact.slice(selected.callingCode.length) }
        : { country: '', national: value };
}

export function phoneError(value: PhoneValue, countries: PhoneCountry[], optional = false) {
    if (!value.national) return optional ? '' : 'required';
    const country = countries.find((entry) => entry.id === value.country);
    if (!country) return 'unsupported_phone_country';
    return acceptsPhone(country, compactPhone(value.national)) ? '' : 'invalid_phone';
}
