const STORAGE_PREFIX = 'sapargo.role.';
const choices = ['client', 'driver'];
const sessionRoles = new Map();

export function getRole(account) {
    if (!account?.vehicle || !account.id) return 'client';
    if (sessionRoles.has(account.id)) return sessionRoles.get(account.id);
    try {
        const saved = localStorage.getItem(STORAGE_PREFIX + account.id);
        return choices.includes(saved) ? saved : 'client';
    } catch {
        return 'client';
    }
}

export function setRole(role, account) {
    if (!choices.includes(role) || !account?.vehicle || !account.id) return false;
    try {
        localStorage.setItem(STORAGE_PREFIX + account.id, role);
        sessionRoles.delete(account.id);
    } catch {
        sessionRoles.set(account.id, role);
    }
    document.documentElement.dataset.role = role;
    document.dispatchEvent(new CustomEvent('sapargo:role', { detail: { role } }));
    return true;
}
