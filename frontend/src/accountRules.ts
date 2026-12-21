export interface AccountRules {
    nameMinLength: number;
    nameMaxLength: number;
    passwordMinLength: number;
    passwordMaxLength: number;
    passwordMaxUtf8Bytes: number;
}

const edgeSpace = /[\s\x00-\x20]/;

// Trims by walking the ends instead of /^\s+|\s+$/, which backtracks on long inner runs of spaces.
export function normalizeName(value: string) {
    let start = 0;
    let end = value.length;
    while (start < end && edgeSpace.test(value[start])) start++;
    while (end > start && edgeSpace.test(value[end - 1])) end--;
    return value.slice(start, end);
}

// Same rule as /^[^\s@]+@[^\s@]+\.[^\s@]+$/: one @, no spaces, a dot inside the domain.
export function looksLikeEmail(value: string) {
    if (/\s/.test(value)) return false;
    const at = value.indexOf('@');
    if (at < 1 || at !== value.lastIndexOf('@')) return false;
    return value.slice(at + 2, -1).includes('.');
}

const nameJoiners = "-'’\u2010\u2011";

export function validName(name: string) {
    let inWord = false;
    let inSpaces = false;
    for (const char of name) {
        if (/\p{L}/u.test(char)) {
            inWord = true;
            inSpaces = false;
        } else if (/\p{M}/u.test(char)) {
            if (!inWord) return false;
        } else if (/\p{Zs}/u.test(char)) {
            if (!inWord && !inSpaces) return false;
            inWord = false;
            inSpaces = true;
        } else if (nameJoiners.includes(char)) {
            if (!inWord) return false;
            inWord = false;
        } else {
            return false;
        }
    }
    return inWord;
}

export function nameError(value: string, rules: AccountRules) {
    const name = normalizeName(value);
    return !name
        ? 'required'
        : name.length < rules.nameMinLength || name.length > rules.nameMaxLength
          ? 'invalid_length'
          : validName(name)
            ? ''
            : 'invalid';
}

export function passwordErrors(password: string, confirmation: string, rules: AccountRules) {
    const errors: Record<string, string> = {};
    if (!normalizeName(password)) errors.password = 'required';
    else if (/[\s\u001c-\u001f]/u.test(password)) errors.password = 'password_whitespace';
    else if (
        password.length < rules.passwordMinLength ||
        password.length > rules.passwordMaxLength ||
        new TextEncoder().encode(password).length > rules.passwordMaxUtf8Bytes
    )
        errors.password = 'invalid_length';
    if (!normalizeName(confirmation)) errors.passwordConfirmation = 'required';
    else if (password !== confirmation) errors.passwordConfirmation = 'password_mismatch';
    return errors;
}
