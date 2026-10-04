export class ApiError extends Error {
    constructor(status, code, fieldErrors = {}) {
        super(code);
        this.name = 'ApiError';
        this.status = status;
        this.code = code;
        this.fieldErrors = fieldErrors;
    }
}

let csrfPromise;

export function resetCsrfToken() {
    csrfPromise = undefined;
}

async function readResponse(response) {
    if (response.status === 204) return null;
    let data;
    try {
        data = await response.json();
    } catch {
        throw new ApiError(response.status, 'invalid_response');
    }
    if (!response.ok) {
        if (data?.code === 'csrf_invalid') resetCsrfToken();
        throw new ApiError(response.status, data?.code || 'request_failed', data?.fieldErrors || {});
    }
    return data;
}

async function send(path, options) {
    let response;
    try {
        response = await fetch(path, { ...options, credentials: 'same-origin', cache: 'no-store' });
    } catch (error) {
        if (error.name === 'AbortError') throw error;
        throw new ApiError(0, 'network_error');
    }
    return readResponse(response);
}

function csrfToken() {
    if (!csrfPromise) {
        csrfPromise = send('/api/csrf', { headers: { Accept: 'application/json' } })
            .then(data => {
                if (typeof data?.headerName !== 'string' || typeof data?.token !== 'string') {
                    throw new ApiError(200, 'invalid_response');
                }
                return data;
            })
            .catch(error => {
                resetCsrfToken();
                throw error;
            });
    }
    return csrfPromise;
}

export async function apiRequest(path, { method = 'GET', body, signal } = {}) {
    const url = new URL(path, window.location.origin);
    if (url.origin !== window.location.origin || !url.pathname.startsWith('/api/')) {
        throw new TypeError('apiRequest requires a same-origin /api/ URL');
    }
    method = method.toUpperCase();
    const headers = new Headers({ Accept: 'application/json' });
    if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
        const csrf = await csrfToken();
        headers.set(csrf.headerName, csrf.token);
    }
    let payload;
    if (body !== undefined) {
        if (['GET', 'HEAD'].includes(method)) throw new TypeError('GET/HEAD cannot have a body');
        if (body instanceof URLSearchParams) {
            headers.set('Content-Type', 'application/x-www-form-urlencoded;charset=UTF-8');
            payload = body.toString();
        } else {
            headers.set('Content-Type', 'application/json');
            payload = JSON.stringify(body);
        }
    }
    const result = await send(url.pathname + url.search, { method, headers, body: payload, signal });
    if (method === 'POST' && ['/api/auth/login', '/api/auth/logout', '/api/auth/register'].includes(url.pathname)) {
        resetCsrfToken();
    }
    return result;
}

// Do not repeat writes automatically: the first request may have reached the server.
export function login(email, password) {
    return apiRequest('/api/auth/login', {
        method: 'POST', body: new URLSearchParams({ email, password })
    });
}

export function logout() {
    return apiRequest('/api/auth/logout', { method: 'POST' });
}
