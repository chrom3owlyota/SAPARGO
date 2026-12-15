export interface AccountRules {
    nameMinLength: number;
    nameMaxLength: number;
    passwordMinLength: number;
    passwordMaxLength: number;
    passwordMaxUtf8Bytes: number;
}

export function normalizeName(value: string) {
    return value.replace(/^[\s\x00-\x20]+|[\s\x00-\x20]+$/g, '');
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
