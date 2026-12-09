import { afterEach, describe, expect, it, vi } from 'vitest';
import { logApiFailure, logApiResponse } from '../src/api/diagnostics';

afterEach(() => vi.restoreAllMocks());

describe('development API diagnostics', () => {
    it('logs successful response status and endpoint without request data', () => {
        const info = vi.spyOn(console, 'info').mockImplementation(() => undefined);

        logApiResponse('POST /api/sessions', 201);

        expect(info).toHaveBeenCalledWith('[Text Adventure API]', {
            endpoint: 'POST /api/sessions', status: 201,
        });
    });

    it('logs an HTTP error code without logging response or credential contents', () => {
        const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);

        logApiResponse('GET /api/game/view', 409, 'PLAYER_NOT_READY');

        expect(warn).toHaveBeenCalledWith('[Text Adventure API]', {
            endpoint: 'GET /api/game/view', status: 409, code: 'PLAYER_NOT_READY',
        });
        expect(warn.mock.calls.flat().join(' ')).not.toContain('Bearer');
    });

    it('logs only the exception type for a network failure', () => {
        const error = vi.spyOn(console, 'error').mockImplementation(() => undefined);

        logApiFailure('GET /api/realtime', new TypeError('secret token should not be logged'));

        expect(error).toHaveBeenCalledWith('[Text Adventure API]', {
            endpoint: 'GET /api/realtime', error: 'TypeError',
        });
        expect(error.mock.calls.flat().join(' ')).not.toContain('secret token');
    });
});
