const STORAGE_PREFIX = 'sapargo.role.';
const choices = ['client', 'driver'];
const sessionRoles = new Map();

export function getRole(account) {
    if (!account?.vehicle || !account.id) return 'client';
    try {
        const saved = localStorage.getItem(STORAGE_PREFIX + account.id);
        return choices.includes(saved) ? saved : sessionRoles.get(account.id) || 'client';
    } catch {
        return sessionRoles.get(account.id) || 'client';
    }
}

export function setRole(role, account) {
    if (!choices.includes(role) || !account?.vehicle || !account.id) return false;
    try {
        localStorage.setItem(STORAGE_PREFIX + account.id, role);
    } catch {
        sessionRoles.set(account.id, role);
    }
    document.documentElement.dataset.role = role;
    document.dispatchEvent(new CustomEvent('sapargo:role', { detail: { role } }));
    return true;
}
