export interface ApiErrorDetails {
    endpoint: string;
    status?: number;
    code?: string;
}

export class ApiRequestError extends Error {
    readonly details: ApiErrorDetails;

    constructor(details: ApiErrorDetails, message = 'API request failed.') {
        super(message);
        this.details = details;
        this.name = 'ApiRequestError';
    }
}

/** Logs request outcomes in local development without exposing request bodies or credentials. */
export function logApiResponse(endpoint: string, status: number, code?: string): void {
    if (!import.meta.env.DEV) return;
    const details: ApiErrorDetails = { endpoint, status, ...(code ? { code } : {}) };
    if (status >= 400 || code) console.warn('[Text Adventure API]', details);
    else console.info('[Text Adventure API]', details);
}

export function logApiFailure(endpoint: string, error: unknown): void {
    if (!import.meta.env.DEV) return;
    const name = error instanceof Error ? error.name : 'UnknownError';
    console.error('[Text Adventure API]', { endpoint, error: name });
}
