export class ApiError extends Error {
    constructor(
        readonly status: number,
        readonly code: string,
        readonly fieldErrors: Record<string, string> = {},
        readonly restriction?: import('./types').Restriction,
    ) {
        super(code);
        this.name = 'ApiError';
    }
}

let csrfPromise: Promise<{ headerName: string; token: string }> | undefined;

export function resetCsrf() {
    csrfPromise = undefined;
}

async function send<T>(url: string, options: RequestInit): Promise<T> {
    let response: Response;
    try {
        response = await fetch(url, { ...options, credentials: 'same-origin', cache: 'no-store' });
    } catch (error) {
        if (error instanceof Error && error.name === 'AbortError') throw error;
        throw new ApiError(0, 'network_error');
    }
    if (response.status === 204) return null as T;
    let data;
    try {
        data = await response.json();
    } catch {
        throw new ApiError(response.status, 'invalid_response');
    }
    if (!response.ok) {
        if (data?.code === 'csrf_invalid') resetCsrf();
        if (response.status === 401) window.dispatchEvent(new Event('sapargo:unauthorized'));
        throw new ApiError(
            response.status,
            data?.code || 'request_failed',
            data?.fieldErrors || {},
            data?.restriction,
        );
    }
    return data as T;
}

function csrf() {
    csrfPromise ??= send<{ headerName: string; token: string }>('/api/csrf', {})
        .then((data) => {
            if (typeof data?.headerName !== 'string' || typeof data?.token !== 'string')
                throw new ApiError(200, 'invalid_response');
            return data;
        })
        .catch((error) => {
            resetCsrf();
            throw error;
        });
    return csrfPromise;
}

export async function request<T>(
    path: string,
    options: { method?: string; body?: unknown; signal?: AbortSignal } = {},
): Promise<T> {
    const url = new URL(path, window.location.origin);
    if (url.origin !== window.location.origin || !url.pathname.startsWith('/api/'))
        throw new TypeError('Expected a same-origin API URL');
    const method = (options.method || 'GET').toUpperCase();
    const headers = new Headers({ Accept: 'application/json' });
    if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
        const token = await csrf();
        headers.set(token.headerName, token.token);
    }
    let body: string | FormData | undefined;
    if (options.body !== undefined) {
        if (['GET', 'HEAD'].includes(method)) throw new TypeError('GET/HEAD cannot have a body');
        if (options.body instanceof FormData) {
            body = options.body;
        } else if (options.body instanceof URLSearchParams) {
            headers.set('Content-Type', 'application/x-www-form-urlencoded;charset=UTF-8');
            body = options.body.toString();
        } else {
            headers.set('Content-Type', 'application/json');
            body = JSON.stringify(options.body);
        }
    }
    const result = await send<T>(url.pathname + url.search, {
        method,
        headers,
        body,
        signal: options.signal,
    });
    if (
        method === 'POST' &&
        ['/api/auth/login', '/api/auth/logout', '/api/auth/register'].includes(url.pathname)
    )
        resetCsrf();
    return result;
}

export function query(
    path: string,
    params: Record<string, string | number | boolean | null | undefined> = {},
) {
    const search = new URLSearchParams();
    for (const [key, value] of Object.entries(params))
        if (value !== undefined && value !== null && value !== '') search.set(key, String(value));
    return search.size ? `${path}?${search}` : path;
}

export async function allPages<T>(
    path: string,
    params: Record<string, string> = {},
    signal?: AbortSignal,
): Promise<T[]> {
    const items: T[] = [];
    for (let page = 0; ; page++) {
        const result = await request<{ items: T[]; totalElements: number }>(
            query(path, { ...params, page, size: 50 }),
            { signal },
        );
        items.push(...result.items);
        if (!result.items.length || items.length >= result.totalElements) return items;
    }
}
