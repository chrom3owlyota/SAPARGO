export const featureServices = {
    notifications: null,
    favorites: null,
    passwordReset: null,
    animals: null,
    admin: null
};

export function isFeatureAvailable(name) {
    return featureServices[name] !== null && featureServices[name] !== undefined;
}

export function hasAdminAccess(account) {
    return Array.isArray(account?.roles) && account.roles.includes('ADMIN');
}
