export const navigationBase = 'https://sapargo.invalid';

export function localReturnUrl(value: unknown): URL | null {
    if (
        typeof value !== 'string' ||
        !value.startsWith('/') ||
        value.startsWith('//') ||
        /[\\\u0000-\u0020]/.test(value)
    )
        return null;
    try {
        const url = new URL(value, navigationBase);
        return url.origin === navigationBase ? url : null;
    } catch {
        return null;
    }
}
