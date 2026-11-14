import { ApiError } from '../api';

export function keepsRequest(error: unknown) {
    return !(error instanceof ApiError && error.status >= 400 && error.status < 500 && error.status !== 409);
}
