// Keep monetary arithmetic exact, including balances beyond Number.MAX_SAFE_INTEGER.
export function toCents(value: string): bigint | null {
    const normalized = value.trim().replace(',', '.');
    if (!/^\d{1,10}(\.\d{1,2})?$/.test(normalized)) return null;
    return amountCents(normalized);
}

export function amountCents(value: string): bigint {
    if (!/^-?\d+(\.\d{1,2})?$/.test(value)) throw new Error('Invalid balance amount');
    const negative = value.startsWith('-');
    const [whole, fraction = ''] = (negative ? value.slice(1) : value).split('.');
    const cents = BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0'));
    return negative ? -cents : cents;
}

export function fromCents(cents: bigint): string {
    const absolute = cents < 0n ? -cents : cents;
    return `${cents < 0n ? '-' : ''}${absolute / 100n}.${String(absolute % 100n).padStart(2, '0')}`;
}
